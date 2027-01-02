package app.pulse

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import app.pulse.ui.sleepDoubtText
import app.pulse.data.FeedbackRepository
import app.pulse.data.HealthWriter
import app.pulse.data.HevyRoutine
import app.pulse.data.SleepSummary
import app.pulse.data.MonthlyReport
import app.pulse.data.ReportPdf
import app.pulse.data.PulseDatabaseProvider
import app.pulse.data.PulseDatabaseProviderAccess
import app.pulse.data.Backup
import app.pulse.data.DayGoals
import app.pulse.data.GoalAdjust
import app.pulse.data.SleepPlanner
import app.pulse.data.WakeSchedule
import app.pulse.data.SleepPlan
import app.pulse.data.TodayAdvice
import app.pulse.data.LimitsImportResult
import app.pulse.data.LimitsImport
import app.pulse.data.ModelChecker
import app.pulse.data.ModelCheck
import app.pulse.data.Hevy
import app.pulse.data.HevyRepository
import app.pulse.data.HevyStats
import app.pulse.data.BodyReport
import app.pulse.data.MuscleLoad
import app.pulse.data.MuscleRecovery
import kotlin.math.roundToInt
import app.pulse.data.HevyTemplate
import app.pulse.data.HevyWorkout
import app.pulse.data.Attachment
import app.pulse.data.HealthIssueRepository
import app.pulse.data.WorkoutFormats
import app.pulse.data.LiveState
import app.pulse.data.LiveSession
import app.pulse.data.LiveProtocol
import app.pulse.data.LiveModel
import app.pulse.data.LiveEvent
import app.pulse.data.HistoryImport
import app.pulse.data.ImageUtil
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.data.BodyStore
import app.pulse.data.QuietHours
import app.pulse.data.RatingStore
import app.pulse.data.Calibration
import app.pulse.data.CalibrationState
import app.pulse.data.MorningRating
import app.pulse.data.SickDays
import app.pulse.data.MorningSample
import app.pulse.data.WorkoutItem
import app.pulse.data.WorkoutRating
import app.pulse.data.WorkoutSample
import app.pulse.data.CalendarEvent
import app.pulse.data.CalendarRepository
import app.pulse.data.ChatMessage
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.FoodEntry
import app.pulse.data.ApiKeyEntry
import app.pulse.data.ChatHistory
import app.pulse.data.ChatStore
import app.pulse.data.ChatThread
import app.pulse.data.CoachAction
import app.pulse.data.CoachEngine
import app.pulse.data.CoachStyle
import app.pulse.data.WhoCats
import app.pulse.data.WhoItem
import app.pulse.data.SetupInput
import app.pulse.data.SetupResult
import app.pulse.data.CoachOutcome
import app.pulse.data.GeminiClient
import app.pulse.data.ModelCatalog
import app.pulse.data.ModelEntry
import app.pulse.data.ModelLimits
import app.pulse.data.Tier
import app.pulse.data.Router
import app.pulse.data.UsageStore
import app.pulse.data.HealthRepository
import app.pulse.data.HealthHistoryStore
import app.pulse.data.NutritionStore
import androidx.glance.appwidget.updateAll
import app.pulse.data.DailyPoint
import app.pulse.widget.PulseWidget
import app.pulse.widget.WidgetLog
import app.pulse.data.HistoryImporter
import app.pulse.data.ImportProgress
import app.pulse.data.SleepHistoryStore
import app.pulse.data.Prefs
import app.pulse.data.Scores
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Passi, calorie e sforzo cambiano durante la giornata: oltre questa età si rilegge Health Connect. */
private const val HISTORY_DAYS = 36500
private const val LIVE_DATA_MAX_AGE_MS = 10 * 60 * 1000L

enum class HcStatus { CHECKING, UNAVAILABLE, NEEDS_PERMISSION, READY, DEMO }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val repo = HealthRepository(app)
    private val hevy by lazy { HevyRepository(app, prefs, repo) }
    private val writer = HealthWriter(app)
    private val appContext = app.applicationContext
    private val store = NutritionStore(app)
    private val bodyStore = BodyStore(app)
    private val diaryFlagDao = PulseDatabaseProvider.get(app).diaryFlagDao()
    private val ratingStore = RatingStore(app)
    private val feedbackRepo = FeedbackRepository(app)
    private val chatStore = ChatStore(app)
    val usageStore = UsageStore(app)
    private val engine = CoachEngine(prefs, usageStore)
    private val sleepHistoryStore = SleepHistoryStore(app)
    private val healthHistoryStore = HealthHistoryStore(app)
    private val calendarRepository = CalendarRepository(app)

    val permissions: Set<String> get() = repo.permissions
    val writePermissions: Set<String> get() = app.pulse.data.HealthWriter.writePermissions

    fun backgroundReadFeatureAvailable(): Boolean = repo.backgroundReadFeatureAvailable()

    var notifRev by mutableStateOf(0)
        private set

    /** Cambia le impostazioni delle notifiche (solo i campi non nulli) e riprogramma il controllo in background. */
    fun setNotifications(workout: Boolean? = null, morning: Boolean? = null, morningMin: Int? = null, quietStart: Int? = null, quietEnd: Int? = null, nudge: Boolean? = null, weekly: Boolean? = null, weeklyMin: Int? = null, advice: Boolean? = null, bedtime: Boolean? = null,
        healthDiary: Boolean? = null, diaryMin: Int? = null, healthVerify: Boolean? = null, verifyHours: Int? = null,
        recoveryAfter: Boolean? = null, recoveryEvening: Boolean? = null, recoveryEveningMin: Int? = null, illness: Boolean? = null,
        doms: Boolean? = null,
    ) {
        doms?.let { prefs.notifyDoms = it }
        illness?.let { prefs.notifyIllness = it }
        recoveryAfter?.let { prefs.notifyRecoveryAfter = it }
        recoveryEvening?.let { prefs.notifyRecoveryEvening = it }
        recoveryEveningMin?.let { prefs.recoveryEveningMinute = it }
        healthDiary?.let { prefs.notifyHealthDiary = it }
        diaryMin?.let { prefs.diaryMinute = it }
        healthVerify?.let { prefs.notifyHealthVerify = it }
        verifyHours?.let { prefs.verifyHours = it }
        bedtime?.let { prefs.notifyBedtime = it }
        advice?.let { prefs.notifyAdvice = it }
        weekly?.let { prefs.notifyWeekly = it }
        weeklyMin?.let { prefs.weeklyMinute = it }
        nudge?.let { prefs.notifyNudge = it }
        workout?.let { prefs.notifyWorkout = it }
        morning?.let { prefs.notifyMorning = it }
        morningMin?.let { prefs.morningMinute = it }
        quietStart?.let { prefs.quietStartMinute = it }
        quietEnd?.let { prefs.quietEndMinute = it }
        notifRev++
        ensureBackgroundSync()
    }

    fun setCoachIntensity(v: Int) {
        prefs.coachIntensity = v
        settingsRev++
    }

    fun ensureBackgroundSync() {
        viewModelScope.launch { HealthSyncScheduler.ensureScheduled(appContext) }
    }

    var status by mutableStateOf(HcStatus.CHECKING)
        private set
    var metrics by mutableStateOf<DayMetrics?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var food by mutableStateOf<List<FoodEntry>>(emptyList())
        private set
    var upcomingEvents by mutableStateOf<List<CalendarEvent>>(emptyList())
        private set
    var calendarStatus by mutableStateOf("")
        private set
    var settingsRev by mutableIntStateOf(0)
        private set
    var themeMode by mutableStateOf(prefs.themeMode)
        private set
    var amoled by mutableStateOf(prefs.amoled)
        private set
    var accentKey by mutableStateOf(prefs.accentKey)
        private set
    var onboardingDone by mutableStateOf(prefs.onboardingDone)
        private set
    var setupDone by mutableStateOf(prefs.setupDone)
        private set
    /** Giorno mostrato nelle schede; null = oggi. */
    var selectedDate by mutableStateOf<LocalDate?>(null)
        private set
    private var pastMetrics by mutableStateOf<DayMetrics?>(null)
    /** Il giorno appena scelto (intestazione e frecce); [selectedDate] lo segue quando i suoi dati sono pronti. */
    var requestedDate by mutableStateOf<LocalDate?>(null)
        private set
    /** Vero mentre le schede sono in dissolvenza verso un altro giorno. */
    var daySwitching by mutableStateOf(false)
        private set
    /** Vero dopo il primo cambio di giorno: da lì i numeri compaiono subito al valore giusto. */
    var dayChanged by mutableStateOf(false)
        private set
    private var daySwitch: kotlinx.coroutines.Job? = null
    var history by mutableStateOf<List<DailyPoint>>(emptyList())
        private set
    var importProgress by mutableStateOf<ImportProgress?>(null)
        private set
    var importRunning by mutableStateOf(false)
        private set
    var importError by mutableStateOf<String?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    var usageRev by mutableStateOf(0)
        private set
    val chat = mutableStateListOf<ChatMessage>()
    /** Conversazioni salvate, la più recente per prima. */
    var threads by mutableStateOf<List<ChatThread>>(emptyList())
        private set
    var currentThreadId by mutableStateOf<Long?>(null)
        private set
    var currentTitle by mutableStateOf("Nuova chat")
        private set
    /** Id delle conversazioni che contengono il testo cercato (null = nessuna ricerca). */
    var chatSearchHits by mutableStateOf<Set<Long>?>(null)
        private set
    /** Acqua e caffeina degli ultimi 30 giorni, e storico del peso. */
    var intake by mutableStateOf<List<app.pulse.data.IntakeEntry>>(emptyList())
        private set
    var weights by mutableStateOf<List<app.pulse.data.WeightEntry>>(emptyList())
        private set
    var workoutRatings by mutableStateOf<List<WorkoutRating>>(emptyList())
        private set
    var morningRatings by mutableStateOf<List<MorningRating>>(emptyList())
        private set

    /** Domande di feedback aperte e tempo già dedicato oggi. */
    var feedbackOpen by mutableStateOf<List<app.pulse.data.FeedbackItemEntity>>(emptyList())
        private set
    var feedbackBudget by mutableStateOf<app.pulse.data.FeedbackDailyBudgetEntity?>(null)
        private set
    var showFeedback by mutableStateOf(false)

    /** Le domande da mostrare adesso, nel rispetto del tetto giornaliero (10 domande, 5 minuti). */
    val feedbackVisible: List<app.pulse.data.FeedbackItemEntity>
        get() = app.pulse.data.FeedbackQueue.visible(feedbackOpen, feedbackBudget, System.currentTimeMillis())
    val feedbackBudgetView: app.pulse.data.FeedbackBudgetView
        get() = app.pulse.data.FeedbackQueue.budget(feedbackBudget)

    /** I giorni di malessere registrati: fuori da norme e calibrazione. */
    val sickDays: SickDays get() = SickDays(healthIssues)

    /** I voti di allenamenti e risvegli che possono insegnare qualcosa: quelli dei giorni di malessere restano salvati ma non contano. */
    private fun healthyWorkoutRatings(sick: SickDays): List<WorkoutRating> {
        val known = (metrics?.workouts.orEmpty() + pastMetrics?.workouts.orEmpty()).associateBy { it.id }
        val zone = ZoneId.systemDefault()
        return workoutRatings.filter { r -> !sick.contains(known[r.workoutId]?.end?.toEpochMilli() ?: r.time, zone) }
    }

    private fun healthyMorningRatings(sick: SickDays): List<MorningRating> {
        if (sick.signature.isEmpty()) return morningRatings
        val (hrvDays, rhrDays) = measuredDays()
        return morningRatings.filter { r ->
            val day = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: return@filter true
            // Senza una norma sana il Recupero accanto al voto non diceva niente: quel voto non insegna.
            day !in sick && app.pulse.data.HealthyNorm.waiting(day, hrvDays, rhrDays, sick) == null
        }
    }

    /** I giorni con HRV e con frequenza a riposo nello storico salvato. */
    private fun measuredDays(): Pair<Set<LocalDate>, Set<LocalDate>> =
        history.mapNotNullTo(HashSet()) { p -> p.date.takeIf { p.hrv != null } } to
            history.mapNotNullTo(HashSet()) { p -> p.date.takeIf { p.rhr != null } }

    /** Non nullo se il Recupero di [date] aspetta altre notti sane dopo un malessere. */
    fun healthyNormWaiting(date: LocalDate): app.pulse.data.HealthyNorm.Waiting? {
        val (hrvDays, rhrDays) = measuredDays()
        return app.pulse.data.HealthyNorm.waiting(date, hrvDays, rhrDays, sickDays)
    }

    /** Correzione personale di sforzo e recupero, calcolata dai voti dell'utente. */
    val calibration: CalibrationState
        get() {
            val sick = sickDays
            return Calibration.state(
                healthyWorkoutRatings(sick).map { WorkoutSample(it.strain, it.rating) },
                healthyMorningRatings(sick).mapNotNull { r -> r.recovery?.let { MorningSample(it, r.rating) } },
            )
        }

    /** Calibrazione v2 per categoria, calcolata sempre dai voti attivi. Si applica solo se [Prefs.calibrationV2Active]. */
    val calibrationV2: app.pulse.data.CalibrationV2State
        get() {
            @Suppress("UNUSED_VARIABLE") val rev = settingsRev
            val known = (metrics?.workouts.orEmpty() + pastMetrics?.workouts.orEmpty()).associateBy { it.id }
            val sick = sickDays
            val workouts = healthyWorkoutRatings(sick).map { r ->
                val w = known[r.workoutId]
                app.pulse.data.WorkoutCategory.of(w?.type ?: 0, r.title, w?.source.orEmpty()) to
                    app.pulse.data.CalVote(r.workoutId, r.time, r.strain, r.rating)
            }
            val mornings = healthyMorningRatings(sick).mapNotNull { r ->
                r.recovery?.let { app.pulse.data.CalibrationEngine.morningVote(r.date, r.rating, it) }
            }
            return app.pulse.data.CalibrationEngine.compute(workouts, mornings, System.currentTimeMillis(), prefs.calibrationResets)
        }

    /** Vero se i valori mostrati usano la calibrazione per categoria (v2) al posto della v1. */
    val usesCalibrationV2: Boolean get() = prefs.calibrationV2Active

    /** Sforzo di un allenamento con la calibrazione attiva (v1: un fattore unico; v2: fattore della sua categoria). */
    fun personalWorkoutStrain(w: WorkoutItem, v2: app.pulse.data.CalibrationV2State? = null): Double {
        if (!usesCalibrationV2) return w.standardStrain
        val f = (v2 ?: calibrationV2).strainFactor(app.pulse.data.WorkoutCategory.of(w.type, w.title, w.source))
        return app.pulse.data.StrainSpace.workout(w.standardStrain, f)
    }

    /** Sforzo del giorno: v1 un fattore unico; v2 somma dei carichi per categoria (vedi StrainSpace). */
    private fun personalDayStrain(standard: Double, workouts: List<WorkoutItem>, v2: app.pulse.data.CalibrationV2State? = null): Double {
        if (!usesCalibrationV2) return standard
        val state = v2 ?: calibrationV2
        fun pair(w: WorkoutItem) = w.standardStrain to state.strainFactor(app.pulse.data.WorkoutCategory.of(w.type, w.title, w.source))
        val (mechOnly, withHr) = workouts.partition { it.strainSource == app.pulse.data.MechanicalStrain.SOURCE_MECH_ONLY }
        return app.pulse.data.StrainSpace.day(standard, withHr.map(::pair), mechOnly.map(::pair))
    }

    private fun personalDayRecovery(standard: Int?): Int? =
        if (usesCalibrationV2) Calibration.personalRecovery(standard, calibrationV2.recoveryShift) else standard

    /** Mostra il chip «Valori ricalibrati»: calibrazione accesa e almeno una categoria con 5 voti effettivi. */
    val calibrationShown: Boolean
        get() = usesCalibrationV2 && calibrationV2.let { v -> v.strain.values.any { it.active } || v.recovery.active }

    /** Nei grafici dello storico: confronto con i valori grezzi (senza calibrazione). */
    var showRawHistory by mutableStateOf(false)

    private val calibrationIsDefault: Boolean
        get() = !usesCalibrationV2 || calibrationV2.let { v -> v.strain.values.all { it.applied == 1.0 } && v.recoveryShift == 0 }

    /** Azzera una categoria della calibrazione v2: i voti precedenti smettono di contare, ma restano salvati. */
    fun setCalibrationV2(on: Boolean) {
        prefs.calibrationV2Active = on
        settingsRev++
        loadWorkoutDays()
    }

    fun resetCalibrationCategory(category: String) {
        prefs.calibrationResets = prefs.calibrationResets + (category to System.currentTimeMillis())
        settingsRev++
    }

    init {
        viewModelScope.launch {
            healthHistoryStore.observeDay(LocalDate.now(ZoneId.systemDefault())).collect { cached ->
                if (cached != null) { metrics = cached; syncFeedback() }
            }
        }
        viewModelScope.launch {
            healthHistoryStore.observeDaily(HISTORY_DAYS).collect { history = it; loadWorkoutDays() }
        }
        viewModelScope.launch {
            sleepHistoryStore.observeRecent().collect { history ->
                metrics = metrics?.copy(sleepHistory = history)
            }
        }
        viewModelScope.launch {
            val from = System.currentTimeMillis() - 120L * 24 * 3600 * 1000
            bodyStore.observeIntakeFrom(from).collect { intake = it }
        }
        viewModelScope.launch {
            bodyStore.observeWeights().collect { weights = it }
        }
        viewModelScope.launch {
            diaryFlagDao.observeAll().collect { list -> diaryFlags = list.mapNotNull { f -> runCatching { LocalDate.parse(f.date) to f.status }.getOrNull() }.toMap() }
        }
        viewModelScope.launch { ratingStore.observeWorkout().collect { workoutRatings = it; syncFeedback() } }
        viewModelScope.launch { feedbackRepo.observeOpen().collect { feedbackOpen = it } }
        viewModelScope.launch { chatStore.observeThreads().collect { threads = it } }
        viewModelScope.launch {
            // Riapre l'ultima conversazione, così la chat non riparte da zero a ogni avvio.
            chatStore.latest()?.let { t ->
                if (chat.isEmpty() && currentThreadId == null) {
                    chat.addAll(chatStore.load(t.id))
                    currentThreadId = t.id
                    currentTitle = t.title
                }
            }
        }
        viewModelScope.launch { ratingStore.observeMorning().collect { morningRatings = it; syncFeedback() } }
        viewModelScope.launch {
            try {
                store.migrateLegacyDataIfNeeded()
                store.observeAll().collect { food = it }
            } catch (_: Exception) {
                error = "Impossibile caricare il diario alimentare."
            }
        }
    }

    fun showDemoData() {
        metrics = DemoData.metrics()
        status = HcStatus.DEMO
        error = null
    }

    fun hasCalendarPermission(): Boolean = calendarRepository.hasReadPermission()

    /** Calendari presenti sul telefono (vuoto senza permesso). */
    suspend fun deviceCalendars(): List<app.pulse.data.DeviceCalendar> = runCatching { calendarRepository.calendars() }.getOrDefault(emptyList())

    fun setCalendarRead(ids: Set<Long>?) {
        prefs.calendarReadIds = ids
        settingsRev++
        refresh()
    }

    /** Gli esercizi di Hevy più simili a un nome scritto dal Coach, per la card della routine. */
    fun hevyRanked(name: String): List<app.pulse.data.HevyRoutine.Scored> = app.pulse.data.HevyRoutine.ranked(name, hevyTemplates.values)

    /** I riquadri del Monitor della salute, visibili e in ordine. */
    fun monitorTiles(): List<app.pulse.data.MonitorTile> {
        @Suppress("UNUSED_VARIABLE") val rev = settingsRev
        return app.pulse.data.HealthMonitor.parse(prefs.monitorTiles)
    }

    fun setMonitorTiles(tiles: List<app.pulse.data.MonitorTile>) {
        prefs.monitorTiles = app.pulse.data.HealthMonitor.format(tiles)
        settingsRev++
    }

    /** Calendari mostrati nei widget; null o vuoto = nessuno. */
    fun setWidgetCalendars(ids: Set<Long>?) {
        prefs.widgetCalendarIds = ids
        settingsRev++
        viewModelScope.launch { app.pulse.widget.PulseWidgets.updateAll(getApplication<Application>()) }
    }

    /** Il widget ha chiesto di aprire subito la voce (Live) o la foto del piatto; l'interfaccia le esegue una volta sola. */
    var widgetLiveRequest by mutableStateOf(false)
    var widgetDishRequest by mutableStateOf(false)

    fun hasCalendarWritePermission(): Boolean = calendarRepository.hasWritePermission()

    fun setCalendarWrite(id: Long) {
        prefs.calendarWriteId = id
        settingsRev++
    }

    var workoutFormats by mutableStateOf(prefs.workoutFormats)
        private set

    var workoutKinds by mutableStateOf(prefs.workoutKinds)
        private set
    private var kindRules by mutableStateOf(prefs.kindRules)
    private var kindAssign by mutableStateOf(prefs.kindAssign)

    // ---- Salute: malanni e diario del dolore ----

    private val healthRepo = HealthIssueRepository(app)
    var healthIssues by mutableStateOf<List<app.pulse.data.HealthIssue>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            runCatching {
                var known: String? = null
                healthRepo.observeAll().collect {
                    healthIssues = it
                    val signature = SickDays(it).signature
                    // Cambiati i giorni di malessere: rifaccio le domande e ricalcolo i giorni recenti con la norma giusta.
                    if (signature != known) {
                        val first = known == null
                        known = signature
                        syncFeedback()
                        if (!first && status == HcStatus.READY) rereadNights()
                    }
                }
            }
        }
    }

    /** Sezione della scheda Salute da mostrare (0 Sonno, 1 Malanni, 2 Recupero), chiesta dal Coach. */
    var healthRequest by mutableStateOf<Int?>(null)

    /** Scheda aperta in Salute (0 Sonno, 1 Malanni, 2 Recupero): lo sfondo dell'app prende il suo colore. */
    var healthSection by mutableStateOf(0)

    fun painLogs(issueId: Long) = healthRepo.observeLogs(issueId)

    /** Un malanno dal numero o dal titolo (anche parziale). */
    fun issueByRef(ref: String?): app.pulse.data.HealthIssue? {
        val r = ref?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        r.toLongOrNull()?.let { id -> healthIssues.firstOrNull { it.id == id }?.let { return it } }
        return healthIssues.firstOrNull { it.title.lowercase() == r } ?: healthIssues.firstOrNull { it.title.lowercase().contains(r) }
    }

    fun addIssue(
        type: String, title: String, zones: List<String>, side: String, severity: Int,
        start: LocalDate, days: Int, notes: String,
    ): Boolean {
        if (title.isBlank() || days !in 1..365) { error = "Servono un nome e una durata da 1 a 365 giorni."; return false }
        if (!app.pulse.data.HealthRules.startAllowed(start, LocalDate.now())) { error = "Un malanno non può iniziare nel futuro: scegli oggi o un giorno passato."; return false }
        val now = System.currentTimeMillis()
        val t = if (type in app.pulse.data.IssueType.all) type else app.pulse.data.IssueType.OTHER
        val issue = app.pulse.data.HealthIssue(
            id = healthRepo.newId(), type = t, title = title.trim(), zones = zones.joinToString(","),
            side = app.pulse.data.HealthRules.normalizedSide(t, side), severity = app.pulse.data.HealthRules.clampScale(severity),
            startDate = start.toString(), plannedDays = days, notes = notes.trim(), createdAt = now, updatedAt = now,
        )
        viewModelScope.launch { healthRepo.save(issue) }
        return true
    }

    fun updateIssue(issue: app.pulse.data.HealthIssue): Boolean {
        if (issue.title.isBlank() || issue.plannedDays !in 1..365) { error = "Servono un nome e una durata da 1 a 365 giorni."; return false }
        val begin = runCatching { LocalDate.parse(issue.startDate) }.getOrNull()
        if (begin == null || !app.pulse.data.HealthRules.startAllowed(begin, LocalDate.now())) { error = "Un malanno non può iniziare nel futuro: scegli oggi o un giorno passato."; return false }
        val healed = issue.closedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (healed != null && begin.isAfter(healed)) { error = "L'inizio non può essere dopo il giorno della guarigione."; return false }
        val fixed = issue.copy(
            side = app.pulse.data.HealthRules.normalizedSide(issue.type, issue.side),
            severity = app.pulse.data.HealthRules.clampScale(issue.severity), updatedAt = System.currentTimeMillis(),
        )
        viewModelScope.launch { healthRepo.save(fixed) }
        return true
    }

    fun deleteIssue(id: Long) { viewModelScope.launch { healthRepo.delete(id) } }

    fun closeIssue(id: Long, healedOn: LocalDate = LocalDate.now()): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        val today = LocalDate.now()
        if (!app.pulse.data.HealthRules.healedAllowed(i, healedOn, today)) { error = "La guarigione deve essere tra l'inizio del malanno e oggi."; return false }
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.close(i, today, System.currentTimeMillis(), healedOn)) }
        return true
    }

    fun reopenIssue(id: Long, days: Int): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.reopen(i, days, LocalDate.now(), System.currentTimeMillis())) }
        return true
    }

    fun extendIssue(id: Long, days: Int): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.extend(i, days, System.currentTimeMillis())) }
        return true
    }

    fun logPain(issueId: Long, pain: Int, note: String, date: LocalDate = LocalDate.now()): Boolean {
        if (healthIssues.none { it.id == issueId }) return false
        val log = app.pulse.data.PainLog(healthRepo.newId(), issueId, date.toString(), app.pulse.data.HealthRules.clampScale(pain), note.trim(), System.currentTimeMillis())
        viewModelScope.launch { healthRepo.saveLog(log) }
        return true
    }

    fun editPain(log: app.pulse.data.PainLog, pain: Int, note: String) {
        viewModelScope.launch { healthRepo.saveLog(log.copy(pain = app.pulse.data.HealthRules.clampScale(pain), note = note.trim())) }
    }

    fun deletePain(id: Long) { viewModelScope.launch { healthRepo.deleteLog(id) } }

    /** La voce del diario di quel giorno (la più recente), per le azioni del Coach. */
    fun painLogOn(issueId: Long, date: LocalDate): app.pulse.data.PainLog? =
        kotlinx.coroutines.runBlocking { healthRepo.logsOf(issueId) }.firstOrNull { it.date == date.toString() }

    // ---- Salute: contesto per il Coach, stima su richiesta, privacy ----

    var coachSeesHealth by mutableStateOf(prefs.coachSeesHealth)
        private set

    fun changeCoachSeesHealth(on: Boolean) { prefs.coachSeesHealth = on; coachSeesHealth = on }

    /** Scheda Coach da aprire (la imposta la scheda Salute quando chiede una stima). */
    var openCoachTab by mutableStateOf(false)

    /** Infortuni in corso il giorno di un allenamento, per l'etichetta "durante". */
    fun injuriesDuring(w: WorkoutItem): List<app.pulse.data.HealthIssue> =
        app.pulse.data.HealthRules.injuriesOn(healthIssues, w.start.atZone(java.time.ZoneId.systemDefault()).toLocalDate())

    /** Nota per il punteggio Recupero: i malanni aperti oggi. */
    fun recoveryNote(): String? = app.pulse.data.HealthRules.recoveryNote(healthIssues, LocalDate.now())

    /** La stima parte solo da qui (o se l'utente la chiede in chat): scrive al Coach e apre la chat. */
    fun askCoachAboutIssue(i: app.pulse.data.HealthIssue) {
        openCoachTab = true
        send("Stimami quanto tempo servirà per il malanno \"" + i.title + "\" (gravità " + i.severity + "/5, al giorno " + app.pulse.data.HealthRules.dayNumber(i, LocalDate.now()) + "). Rispondi con la card MALANNO_STIMA, senza diagnosi.")
    }

    fun useEstimate(id: Long): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        if (i.coachEstimateDays == null) return false
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.useEstimate(i, System.currentTimeMillis())) }
        return true
    }

    fun discardEstimate(id: Long): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.discardEstimate(i, System.currentTimeMillis())) }
        return true
    }

    fun saveEstimate(id: Long, days: Int): Boolean {
        val i = healthIssues.firstOrNull { it.id == id } ?: return false
        if (days !in 1..365) { error = "La stima deve essere tra 1 e 365 giorni."; return false }
        viewModelScope.launch { healthRepo.save(app.pulse.data.HealthRules.withEstimate(i, days, System.currentTimeMillis())) }
        return true
    }

    // ---- Salute: sessioni di recupero ----

    private val recoveryRepo get() = healthRepo
    var recoverySessions by mutableStateOf<List<app.pulse.data.RecoverySession>>(emptyList())
        private set
    private var recoveryCustom by mutableStateOf(prefs.recoveryCustomTypes)
    private var recoveryFav by mutableStateOf(prefs.recoveryFavourites)

    init {
        viewModelScope.launch { runCatching { healthRepo.observeSessions().collect { recoverySessions = it } } }
    }

    fun recoveryTypes(): List<String> = app.pulse.data.RecoveryRules.allTypes(recoveryCustom)
    fun recoveryFavourites(): List<String> = app.pulse.data.RecoveryRules.cleanFavourites(recoveryFav, recoveryTypes())

    fun setRecoveryFavourites(list: List<String>) {
        val clean = app.pulse.data.RecoveryRules.cleanFavourites(list, recoveryTypes())
        recoveryFav = clean; prefs.recoveryFavourites = clean
    }

    fun toggleRecoveryFavourite(type: String) {
        val cur = recoveryFavourites()
        setRecoveryFavourites(if (cur.any { it.equals(type, true) }) cur.filterNot { it.equals(type, true) } else cur + type)
    }

    /** Aggiunge un tipo personalizzato (o riconosce uno già presente) e lo restituisce. */
    fun addRecoveryType(name: String): String? {
        val n = name.trim().take(40)
        if (n.isEmpty()) return null
        val all = app.pulse.data.RecoveryRules.allTypes(recoveryCustom + n)
        val found = all.firstOrNull { it.equals(n, true) } ?: return null
        if (found !in app.pulse.data.RecoveryRules.defaultTypes && recoveryCustom.none { it.equals(found, true) }) {
            recoveryCustom = recoveryCustom + found; prefs.recoveryCustomTypes = recoveryCustom
        }
        return found
    }

    fun addRecovery(type: String, startMs: Long, minutes: Int, zones: List<String>, notes: String, source: String = app.pulse.data.RecoverySource.MANUAL): Boolean {
        val t = addRecoveryType(type)
        if (t == null || !app.pulse.data.RecoveryRules.validDuration(minutes)) { error = "Servono un tipo e una durata da 1 a 600 minuti."; return false }
        val s = app.pulse.data.RecoverySession(healthRepo.newId(), t, startMs, minutes, zones.joinToString(","), notes.trim(), source)
        app.pulse.data.RecoveryRules.conflictWith(s, recoverySessions)?.let { error = "C'è già una sessione di recupero in quell'orario (" + it.type + ")."; return false }
        viewModelScope.launch { healthRepo.saveSession(s) }
        return true
    }

    fun updateRecovery(s: app.pulse.data.RecoverySession): Boolean {
        if (!app.pulse.data.RecoveryRules.validDuration(s.durationMin)) { error = "La durata deve essere da 1 a 600 minuti."; return false }
        app.pulse.data.RecoveryRules.conflictWith(s, recoverySessions)?.let { error = "C'è già una sessione di recupero in quell'orario (" + it.type + ")."; return false }
        val fixed = s.copy(type = addRecoveryType(s.type) ?: s.type)
        viewModelScope.launch { healthRepo.saveSession(fixed) }
        return true
    }

    // ---- Timer guidato ----

    var timerRun by mutableStateOf<app.pulse.data.TimerRun?>(null)
        private set

    fun startTimer(plan: app.pulse.data.TimerPlan): Boolean {
        if (plan.steps.isEmpty()) { error = "Il timer non ha nessun passo."; return false }
        val now = System.currentTimeMillis()
        val run = app.pulse.data.TimerRun(plan, runningSince = now)
        timerRun = run
        syncPhoneTimer(run, now)
        return true
    }

    /** Allinea il timer dell'Orologio del telefono al tempo che resta (se l'utente lo vuole). */
    private fun syncPhoneTimer(run: app.pulse.data.TimerRun?, now: Long) {
        if (!prefs.phoneTimer) return
        app.pulse.notif.PhoneTimer.dismiss(appContext)
        if (run != null && run.running && !run.finished(now)) app.pulse.notif.PhoneTimer.set(appContext, run.remainingSec(now), "Recupero: " + run.plan.type)
    }

    fun timerPause() { val now = System.currentTimeMillis(); timerRun = timerRun?.pause(now); syncPhoneTimer(timerRun, now) }
    fun timerResume() { val now = System.currentTimeMillis(); timerRun = timerRun?.resume(now); syncPhoneTimer(timerRun, now) }
    fun timerSkip() { val now = System.currentTimeMillis(); timerRun = timerRun?.skip(now); syncPhoneTimer(timerRun, now) }

    fun setPhoneTimer(on: Boolean) { prefs.phoneTimer = on; phoneTimerOn = on }
    var phoneTimerOn by mutableStateOf(prefs.phoneTimer)
        private set

    /** Fine naturale: registra la sessione una sola volta e lascia il timer fermo a mostrare il risultato. */
    fun timerComplete() {
        val r = timerRun ?: return
        if (r.registered) return
        val done = r.completed()
        timerRun = done
        saveTimerSession(done, System.currentTimeMillis())
    }

    /** Chiusura da parte dell'utente: se [save] registra i minuti davvero svolti. */
    fun timerClose(save: Boolean) {
        val r = timerRun ?: return
        val now = System.currentTimeMillis()
        if (save && !r.registered) saveTimerSession(r, now)
        timerRun = null
        if (!r.finished(now)) syncPhoneTimer(null, now)
    }

    private fun saveTimerSession(r: app.pulse.data.TimerRun, now: Long) {
        val min = r.sessionMinutes(now)
        if (min <= 0) return
        addRecovery(r.plan.type, now - r.active(now), min, r.doneZones(now), "", app.pulse.data.RecoverySource.GUIDED)
    }

    /** Timer semplice: un solo passo. */
    fun startSimpleTimer(type: String, minutes: Int, zones: List<String>): Boolean {
        val t = addRecoveryType(type) ?: run { error = "Scegli un tipo di recupero."; return false }
        if (minutes !in 1..60) { error = "La durata del timer va da 1 a 60 minuti."; return false }
        return startTimer(app.pulse.data.RecoveryPlans.simple(t, minutes, zones))
    }

    /** Parte dal consiglio del mattino: la durata si divide tra le zone in recupero. */
    fun startTip(tip: app.pulse.data.TodayAdvice.RecoveryTip): Boolean =
        startTimer(app.pulse.data.RecoveryPlans.split(tip.type, tip.minutes, tip.zones) { Hevy.muscleName(it) })

    fun askCoachGuidedSession() {
        openCoachTab = true
        send("Preparami una sessione di recupero guidata con i miei recuperi preferiti, pensando ai muscoli ancora in recupero. Rispondi con la card RECUPERO_GUIDATO.")
    }

    fun deleteRecovery(id: Long) { viewModelScope.launch { healthRepo.deleteSession(id) } }

    fun recoveryById(ref: String?): app.pulse.data.RecoverySession? = ref?.trim()?.toLongOrNull()?.let { id -> recoverySessions.firstOrNull { it.id == id } }

    /** Porta in Recupero le sessioni di stretching, yoga e pilates lette da Health Connect, senza doppioni. */
    private suspend fun importRecovery(workouts: List<WorkoutItem>) {
        val fresh = app.pulse.data.RecoveryRules.toImport(workouts, healthRepo.allSessions()) { healthRepo.newId() }
        if (fresh.isNotEmpty()) healthRepo.saveSessions(fresh)
    }

    fun saveWorkoutKinds(list: List<app.pulse.data.WorkoutKind>) {
        prefs.workoutKinds = list
        workoutKinds = list
    }

    /** Il tipo di un allenamento: quello scelto dall'utente, altrimenti dedotto da titolo e orari già confermati. */
    fun kindOf(w: WorkoutItem): app.pulse.data.WorkoutKind? = app.pulse.data.WorkoutKinds.infer(w, workoutKinds, kindRules, kindAssign)

    /** Allenamenti recenti di cui non so il tipo (e che l'utente non ha messo da parte). */
    fun kindQuestions(all: List<WorkoutItem>): List<WorkoutItem> {
        if (workoutKinds.isEmpty()) return emptyList()
        val cutoff = java.time.Instant.now().minus(30, java.time.temporal.ChronoUnit.DAYS)
        return all.filter { it.start >= cutoff && it.id !in kindAssign && kindOf(it) == null }.sortedByDescending { it.start }
    }

    /** Assegna un tipo (null = nessuno) e impara: l'orario sempre, il titolo se non è ambiguo. */
    fun assignKind(w: WorkoutItem, kindName: String?) {
        val k = kindName?.let { n -> workoutKinds.firstOrNull { it.name.equals(n, true) } }
        kindAssign = kindAssign + (w.id to (k?.name ?: app.pulse.data.WorkoutKinds.NONE))
        prefs.kindAssign = kindAssign
        if (k != null) {
            kindRules = app.pulse.data.WorkoutKinds.learnRule(kindRules, w, k)
            prefs.kindRules = kindRules
            app.pulse.data.WorkoutKinds.wordToLearn(w.title, k, workoutKinds)?.let { word ->
                saveWorkoutKinds(workoutKinds.map { if (it.name == k.name) it.copy(words = it.words + word) else it })
            }
        }
    }

    fun setKindNotify(on: Boolean) { prefs.notifyKinds = on; settingsRev++ }

    fun clearKind(w: WorkoutItem) {
        kindAssign = kindAssign - w.id
        prefs.kindAssign = kindAssign
    }

    init {
        WorkoutFormats.live = workoutFormats
    }

    fun saveWorkoutFormats(list: List<app.pulse.data.WorkoutFormat>) {
        prefs.workoutFormats = list
        workoutFormats = list
        app.pulse.data.WorkoutFormats.live = list
        settingsRev++
    }

    private var agendaText = ""
    private var calendarNames = ""

    /** Aggiorna ciò che il Coach sa del calendario: i prossimi 7 giorni e i nomi dei calendari. */
    private suspend fun refreshAgenda() {
        if (!prefs.calendarEnabled || !calendarRepository.hasReadPermission()) {
            agendaText = ""
            calendarNames = ""
            return
        }
        val now = System.currentTimeMillis()
        agendaText = runCatching {
            app.pulse.data.CalendarAgenda.format(calendarRepository.events(now, now + 7L * 24 * 3_600_000, prefs.calendarReadIds, 60), owned = prefs.pulseEventIds)
        }.getOrDefault("")
        val read = prefs.calendarReadIds
        calendarNames = deviceCalendars().joinToString(", ") { it.name + if (read != null && it.id !in read) " (non letto)" else "" }
    }

    /** Dati di salute di una fascia oraria, da dare al Coach quando li chiede. */
    private suspend fun slotResult(req: app.pulse.data.SlotRequest): String {
        val zone = java.time.ZoneId.systemDefault()
        val start = req.start.atZone(zone).toInstant()
        val end = req.end.atZone(zone).toInstant()
        val stats = runCatching { repo.slotStats(start, end, prefs.maxHr) }.getOrNull()
        val overlaps = (metrics?.workouts.orEmpty() + pastMetrics?.workouts.orEmpty()).distinctBy { it.id }
            .filter { it.id !in prefs.hiddenWorkouts && it.start.isBefore(end) && it.end.isAfter(start) }
            .map { "\"${it.title}\" ${it.start.atZone(zone).toLocalTime().toString().take(5)}-${it.end.atZone(zone).toLocalTime().toString().take(5)} (id ${it.id})" }
        return app.pulse.data.WorkoutSlot.format(req, stats, overlaps)
    }

    /** Testo del calendario per un periodo, da dare al Coach quando lo chiede. */
    private suspend fun calendarResult(from: java.time.LocalDate, to: java.time.LocalDate): String {
        if (!prefs.calendarEnabled || !calendarRepository.hasReadPermission()) {
            return "Il calendario non è attivo o manca il permesso: dillo all'utente (Impostazioni → Calendario)."
        }
        val zone = java.time.ZoneId.systemDefault()
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return runCatching {
            app.pulse.data.CalendarAgenda.format(calendarRepository.events(start, end, prefs.calendarReadIds, 80), owned = prefs.pulseEventIds)
                .ifBlank { "Nessun impegno in questo periodo." }
        }.getOrElse { "Non riesco a leggere il calendario." }
    }

    private suspend fun refreshCalendar() {
        if (!prefs.calendarEnabled) {
            upcomingEvents = emptyList()
            calendarStatus = ""
            return
        }
        if (!calendarRepository.hasReadPermission()) {
            upcomingEvents = emptyList()
            calendarStatus = "Concedi il permesso di leggere il calendario nelle Impostazioni di Pulse."
            return
        }
        try {
            upcomingEvents = calendarRepository.upcomingEvents(prefs.calendarReadIds)
            calendarStatus = if (upcomingEvents.isEmpty()) "Nessun evento nelle prossime 24 ore." else ""
        } catch (_: Exception) {
            upcomingEvents = emptyList()
            calendarStatus = "Impossibile leggere il calendario. Verifica il permesso e aggiorna."
        }
    }

    /**
     * Il Fitbit Air tiene 7 giorni di dati dettagliati: alla riapertura (una volta al giorno) si rileggono almeno gli ultimi 7 giorni,
     * così i buchi dovuti a una sincronizzazione in ritardo si riempiono.
     */
    private suspend fun retroSync(today: LocalDate) {
        // Il numero cambia quando cambia il modo di leggere: i giorni recenti si rileggono subito dopo l'aggiornamento.
        val mark = "$today/3/" + SickDays(runCatching { healthRepo.all() }.getOrDefault(emptyList())).signature
        if (prefs.retroSyncDay == mark) return
        runCatching {
            for ((date, m) in repo.loadBlock(prefs, today.minusDays(app.pulse.data.HrvNights.RETRO_SYNC_DAYS), today.minusDays(1))) {
                healthHistoryStore.saveSnapshot(date, m, pruneWorkouts = false)
                sleepHistoryStore.save(listOfNotNull(m.sleep?.let { date to it.asleepMin }), setOfNotNull(date.takeIf { m.sleep == null && m.napMin > 0 }))
            }
            prefs.retroSyncDay = mark
        }
    }

    /** Solo per le schermate di prova (ramo anteprima, non va unito). */
    private var previewData = false

    fun previewReady() {
        previewData = true
        status = HcStatus.READY
        error = null
        loading = false
    }

    fun refresh(force: Boolean = false) {
        if (previewData) return
        viewModelScope.launch {
            loading = true
            error = null
            val today = LocalDate.now(ZoneId.systemDefault())
            try {
                val cachedSleep = sleepHistoryStore.recent()
                val cached = healthHistoryStore.loadDay(today, cachedSleep)
                if (cached != null) metrics = cached

                if (!repo.isAvailable()) {
                    status = HcStatus.UNAVAILABLE
                } else if (!repo.hasAnyPermission()) {
                    status = HcStatus.NEEDS_PERMISSION
                } else {
                    status = HcStatus.READY
                    val fresh = healthHistoryStore.isFresh(today, LIVE_DATA_MAX_AGE_MS)
                    if (force || cached == null || !fresh) {
                        val loaded = repo.load(prefs)
                        sleepHistoryStore.save(loaded.sleepHistory, loaded.napOnlyDays)
                        healthHistoryStore.saveSnapshot(today, loaded)
                        metrics = loaded.copy(sleepHistory = sleepHistoryStore.recent())
                        retroSync(today)
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Errore nella lettura dei dati"
            }
            refreshCalendar()
            loading = false
            syncGoogleHealth()
            if (status == HcStatus.READY) {
                app.pulse.widget.PulseWidgets.updateAll(getApplication<Application>())
                startHistoryImport()
            }
        }
    }

    fun selectDate(date: LocalDate?) {
        val zone = ZoneId.systemDefault()
        val day = date?.takeIf { it.isBefore(LocalDate.now(zone)) }
        requestedDate = day
        daySwitch?.cancel()
        daySwitching = day != selectedDate
        daySwitch = viewModelScope.launch {
            // Il giorno nuovo si legge prima di toccare la pagina: niente schermata vuota di mezzo.
            val loaded = day?.let { d ->
                val start = d.atStartOfDay(zone).toInstant()
                val end = d.plusDays(1).atStartOfDay(zone).toInstant()
                runCatching {
                    healthHistoryStore.loadDay(d, sleepHistoryStore.recent())?.let { m ->
                        m.copy(workouts = m.workouts.filter { !it.start.isBefore(start) && it.start.isBefore(end) })
                    }
                }.getOrNull()
            }
            if (daySwitching) {
                kotlinx.coroutines.delay(app.pulse.ui.DAY_FADE_OUT_MS.toLong())
                dayChanged = true
            }
            pastMetrics = loaded
            selectedDate = day
            daySwitching = false
        }
    }

    /** Dati del giorno mostrato: oggi oppure un giorno passato letto dal database. */
    fun shownMetrics(): DayMetrics? = (if (selectedDate == null) metrics else pastMetrics)?.let { personalize(it) }

    /** Applica la calibrazione personale ai valori standard del giorno. */
    fun personalize(m: DayMetrics): DayMetrics {
        val hidden = prefs.hiddenWorkouts
        val v2Snapshot = if (usesCalibrationV2) calibrationV2 else null
        // Stretching, yoga e pilates sono recupero: non compaiono tra gli allenamenti.
        if (calibrationIsDefault) return m.copy(workouts = m.workouts.filter { it.id !in hidden && !app.pulse.data.RecoveryRules.isRecoveryExercise(it.type) })
        return m.copy(
            strain = personalDayStrain(m.standardStrain, m.workouts.filter { it.id !in hidden && !app.pulse.data.RecoveryRules.isRecoveryExercise(it.type) }, v2Snapshot),
            recovery = personalDayRecovery(m.standardRecovery),
            workouts = m.workouts.filter { it.id !in hidden && !app.pulse.data.RecoveryRules.isRecoveryExercise(it.type) }.map { it.copy(strain = personalWorkoutStrain(it, v2Snapshot)) },
        )
    }

    /** Allenamenti del giorno mostrato che sembrano doppioni e sui quali non hai ancora deciso. */
    fun duplicateCandidates(): List<Pair<WorkoutItem, WorkoutItem>> {
        @Suppress("UNUSED_VARIABLE") val rev = settingsRev
        val all = (if (selectedDate == null) metrics else pastMetrics)?.workouts.orEmpty().filter { it.id !in prefs.hiddenWorkouts }
        return app.pulse.data.WorkoutDuplicates.find(all, prefs.decidedPairs)
    }

    /** Tiene [keep] e nasconde [drop] (non lo cancella: Pulse non scrive su Health Connect). */
    fun keepWorkout(keep: String, drop: String) {
        prefs.hiddenWorkouts = prefs.hiddenWorkouts + drop
        prefs.decidedPairs = prefs.decidedPairs + app.pulse.data.WorkoutDuplicates.pairKey(keep, drop)
        settingsRev++
    }

    /** Sono due allenamenti diversi: non lo chiedere più. */
    fun keepBothWorkouts(a: String, b: String) {
        prefs.decidedPairs = prefs.decidedPairs + app.pulse.data.WorkoutDuplicates.pairKey(a, b)
        settingsRev++
    }

    fun hiddenWorkoutCount(): Int = prefs.hiddenWorkouts.size

    /** Muscoli scelti dall'utente per allenamenti senza pesi. */
    var muscleOverrides by mutableStateOf(MuscleRecovery.overridesFromJson(prefs.muscleOverrides))
        private set

    fun setWorkoutMuscles(id: String, groups: List<String>) {
        val known = groups.filter { it in MuscleRecovery.groups.keys }
        if (known.isEmpty()) return
        val g = if ("Nessuno" in known) emptyList() else known
        muscleOverrides = muscleOverrides + (id to g)
        prefs.muscleOverrides = MuscleRecovery.overridesToJson(muscleOverrides)
    }

    /** Recupero dei muscoli e allenamenti senza muscoli noti (a cui chiedere). */
    fun bodyData(live: List<WorkoutItem>, now: Long = System.currentTimeMillis(), withHealth: Boolean = true): Pair<BodyReport, List<WorkoutItem>> =
        MuscleRecovery.build(
            hevyWorkouts, hevyTemplates, allWorkouts(live), muscleOverrides, prefs.hiddenWorkouts, now,
            if (withHealth) MuscleRecovery.blockedFrom(healthIssues, LocalDate.now()) else emptyMap(), if (withHealth) recoverySessions else emptyList(),
            workoutVotes(), muscleFactors(now),
        )

    private fun workoutVotes(): Map<String, Int> = workoutRatings.associate { it.workoutId to it.rating }

    /** Correzione dei tempi per muscolo dal dolore segnalato; spenta insieme alla calibrazione per categoria. */
    fun muscleFactors(now: Long = System.currentTimeMillis()): Map<String, Double> =
        if (prefs.calibrationV2Active) app.pulse.data.DomsInfo.factors(sickDays.healthyDoms(domsAnswers), now) else emptyMap()

    /** Primo evento di domani (minuti dalla mezzanotte), letto dal calendario se è collegato. */
    var tomorrowFirstEventMin by mutableStateOf<Int?>(null)
        private set

    /** Misure della notte mostrata, con la chiave dell'inizio del sonno per non rileggerle ad ogni ridisegno. */
    /** Battiti degli allenamenti mostrati in Oggi, per id. */
    var workoutHr by mutableStateOf<Map<String, List<Pair<java.time.Instant, Int>>>>(emptyMap())
        private set

    fun loadWorkoutHr(w: WorkoutItem) {
        viewModelScope.launch {
            val samples = repo.workoutHr(w)
            workoutHr = workoutHr + (w.id to samples)
        }
    }

    var nightSeries by mutableStateOf<Pair<java.time.Instant, app.pulse.data.NightSeries>?>(null)
        private set

    fun loadNightSeries(sleep: SleepSummary) {
        if (nightSeries?.first == sleep.start) return
        viewModelScope.launch {
            val s = runCatching { repo.nightSeries(sleep) }.getOrDefault(app.pulse.data.NightSeries.EMPTY)
            nightSeries = sleep.start to s
        }
    }

    /** VO2 max e calo della FC dopo l'ultimo allenamento adatto; null finché non letti. */
    data class CardioExtras(val vo2: Pair<java.time.Instant, Double>?, val recoveryBpm: Int?, val recoveryTitle: String?)

    var cardioExtras by mutableStateOf<CardioExtras?>(null)
        private set

    fun loadCardioExtras(workouts: List<app.pulse.data.WorkoutItem>) {
        viewModelScope.launch {
            val cutoff = java.time.Instant.now().minus(java.time.Duration.ofDays(30))
            val candidates = workouts
                .filter { !it.id.startsWith("hevy-") && it.start >= cutoff && java.time.Duration.between(it.start, it.end).toMinutes() >= 10 }
                .sortedByDescending { it.end }
                .take(3)
            var bpm: Int? = null
            var title: String? = null
            for (w in candidates) {
                val r = repo.heartRecovery(w)
                if (r != null) { bpm = r; title = w.title; break }
            }
            cardioExtras = CardioExtras(repo.latestVo2Max(), bpm, title)
        }
    }

    fun loadSleepPlan() {
        viewModelScope.launch {
            tomorrowFirstEventMin = runCatching {
                if (!prefs.calendarEnabled || !calendarRepository.hasReadPermission()) null
                else {
                    val from = nextWakeDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    SleepPlanner.firstEventMinute(calendarRepository.events(from, from + 14L * 3_600_000, prefs.calendarReadIds, 20))
                }
            }.getOrNull()
        }
    }

    /** Debito di sonno e ora consigliata per andare a letto stanotte; null senza dati. */
    fun sleepPlan(): SleepPlan? {
        val target = (prefs.sleepTargetH * 60).toInt()
        val (debt, nights) = SleepPlanner.debt(sleepMinutes(), LocalDate.now(), target)
        val wake = metrics?.sleep?.end?.atZone(java.time.ZoneId.systemDefault())?.toLocalTime()?.let { it.hour * 60 + it.minute }
        val date = nextWakeDate()
        val schedule = wakeSchedule
        val reason = if (!schedule.isOverridden(date)) "programmata" else if (date == LocalDate.now()) "solo oggi" else "solo domani"
        return SleepPlanner.plan(debt, nights, target, wake, tomorrowFirstEventMin, schedule.wakeFor(date), reason)
    }

    /** La mattina a cui si riferisce "stanotte" (dopo mezzanotte è ancora quella di oggi). */
    fun nextWakeDate(): LocalDate = WakeSchedule.nextWakeDate(java.time.LocalDateTime.now())

    private var wakeRev by mutableStateOf(0)
    val wakeSchedule: WakeSchedule
        get() { wakeRev; return prefs.wakeSchedule }

    fun changeWakeSchedule(schedule: WakeSchedule) { prefs.wakeSchedule = schedule; wakeRev++ }

    /** Richiesta di aprire una pagina delle Impostazioni (la consuma l'attività). */
    var settingsRequest by mutableStateOf<String?>(null)

    /** Giorni di diario completi, tendenza del peso e fabbisogno osservato (solo in prova). */
    fun tdeeEstimate(): app.pulse.data.TdeeEstimate =
        app.pulse.data.NutritionTrend.estimate(
            food, weights.mapNotNull { runCatching { LocalDate.parse(it.date) to it.kg }.getOrNull() }, LocalDate.now(),
            flags = diaryFlags, bmr = profileBmr(), sick = sickDays,
        )

    /** Segni «completo / incompleto» dell'utente sui giorni di diario. */
    var diaryFlags by mutableStateOf<Map<LocalDate, String>>(emptyMap())
        private set

    fun diaryFlag(date: LocalDate): String? = diaryFlags[date]

    /** Imposta o toglie (null) il segno di un giorno di diario. */
    fun setDiaryFlag(date: LocalDate, status: String?) {
        viewModelScope.launch {
            runCatching {
                if (status == null) diaryFlagDao.delete(date.toString()) else diaryFlagDao.upsert(app.pulse.data.DiaryDayFlag(date.toString(), status))
            }.onFailure { error = "Impossibile salvare il segno sul diario." }
        }
    }

    private fun profileBmr(): Int? =
        app.pulse.data.NutritionTrend.bmr(prefs.sex, prefs.age, prefs.heightCm, (latestWeight()?.kg ?: prefs.weightKg.toDouble()))

    /** Proposta sul fabbisogno: [step] kcal da aggiungere (o togliere) all'obiettivo e al fabbisogno di riferimento. */
    data class TdeeProposal(val step: Int, val observed: Int, val reference: Int)

    /** Fabbisogno di riferimento: quello già aggiornato, oppure il calcolo del profilo (metabolismo × attività + media degli allenamenti). */
    private fun tdeeReference(): Int? {
        if (prefs.tdeeReference > 0) return prefs.tdeeReference
        val bmr = profileBmr() ?: return null
        return (bmr * app.pulse.data.GoalCalc.activityFactor(prefs.activityLevel) + prefs.baseSessionKcal).roundToInt()
    }

    /** Registra il giorno se la confidenza è alta e restituisce la proposta di oggi, se c'è. */
    fun tdeeProposal(): TdeeProposal? {
        val t = tdeeEstimate()
        val today = LocalDate.now()
        val high = prefs.tdeeHighDays.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.filter { !it.isBefore(today.minusDays(40)) }.toMutableSet()
        if (t.confidence == app.pulse.data.TdeeConfidence.HIGH) high += today else high -= today
        val newSet = high.map { it.toString() }.toSet()
        if (newSet != prefs.tdeeHighDays) prefs.tdeeHighDays = newSet
        val observed = t.observedKcal ?: return null
        val ref = tdeeReference() ?: return null
        val applied = prefs.tdeeApplied.mapNotNull { s -> s.split(":").takeIf { it.size == 2 }?.let { p -> runCatching { LocalDate.parse(p[0]) to p[1].toInt() }.getOrNull() } }
            .filter { it.first.isAfter(today.minusDays(28)) }.sumOf { it.second }
        val step = app.pulse.data.TdeeUpdate.step(ref, observed, app.pulse.data.TdeeUpdate.consecutiveHigh(high, today), applied) ?: return null
        return TdeeProposal(step, observed, ref)
    }

    /** Applica la proposta di oggi (dopo la conferma): cambia l'obiettivo e il riferimento dello stesso passo. */
    fun applyTdeeProposal(): Boolean {
        val p = tdeeProposal() ?: return false
        prefs.kcalGoal = (prefs.kcalGoal + p.step).coerceAtLeast(800)
        prefs.tdeeReference = p.reference + p.step
        prefs.tdeeApplied = prefs.tdeeApplied + "${LocalDate.now()}:${p.step}"
        settingsRev++
        return true
    }

    /** Obiettivi di cibo di oggi: quelli di base, più un extra se ti sei allenato (se l'opzione è attiva). */
    fun dayGoals(): DayGoals {
        @Suppress("UNUSED_VARIABLE") val rev = settingsRev
        val zone = java.time.ZoneId.systemDefault(); val today = LocalDate.now()
        val ws = allWorkouts(metrics?.workouts.orEmpty()).filter { it.start.atZone(zone).toLocalDate() == today && it.standardStrain >= 1.0 }
        val strength = ws.any {
            it.id.startsWith(HevyRepository.PREFIX) || it.type == androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING ||
                it.type == androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        }
        return GoalAdjust.compute(prefs.kcalGoal, prefs.proteinGoal, prefs.carbsGoal, prefs.fatGoal, ws.sumOf { it.kcal ?: 0 }, strength, prefs.adaptiveGoals, prefs.baseSessionKcal)
    }

    /** Consiglio per oggi: cosa conviene fare in base a recupero, sonno e muscoli riposati. */
    fun todayAdvice(): TodayAdvice.Advice? {
        val m = metrics ?: return null
        val live = m.workouts
        val (report, _) = bodyData(live)
        val zone = java.time.ZoneId.systemDefault(); val today = LocalDate.now()
        val trained = allWorkouts(live).any { it.standardStrain >= 1.0 && it.start.atZone(zone).toLocalDate() == today }
        // Stesso Recupero che si vede a schermo, con la calibrazione personale.
        return TodayAdvice.compute(personalize(m).recovery, m.sleep?.asleepMin, report, trained, recoveryFavourites(), today.dayOfYear, sickDays.phase(today))
    }

    fun restoreHiddenWorkouts() {
        prefs.hiddenWorkouts = emptySet()
        prefs.decidedPairs = emptySet()
        settingsRev++
    }

    /** Storico con sforzo e recupero calibrati. */
    /** Carico degli ultimi 28 giorni con sforzi personalizzati. */
    fun trainingLoad(): app.pulse.data.LoadSummary? {
        @Suppress("UNUSED_VARIABLE") val rev = settingsRev
        if (metrics == null) return null
        // Non bastano gli allenamenti appena letti (sono al massimo 15): servono tutti quelli delle 4 settimane.
        return app.pulse.data.TrainingLoad.summarize(calendarWorkouts(), LocalDate.now(), prefs.loadWarnPct)
    }

    fun setLoadWarn(pct: Int) {
        prefs.loadWarnPct = pct
        settingsRev++
    }

    fun personalHistory(): List<DailyPoint> {
        if (calibrationIsDefault || showRawHistory) return history
        val zone = java.time.ZoneId.systemDefault()
        val v2Snapshot = if (usesCalibrationV2) calibrationV2 else null
        val byDate = if (usesCalibrationV2) workoutArchive.filter { it.id !in prefs.hiddenWorkouts && !app.pulse.data.RecoveryRules.isRecoveryExercise(it.type) }.groupBy { it.start.atZone(zone).toLocalDate() } else emptyMap()
        return history.map {
            it.copy(
                strain = personalDayStrain(it.strain, byDate[it.date].orEmpty(), v2Snapshot),
                recovery = personalDayRecovery(it.recovery),
            )
        }
    }

    fun workoutRating(id: String): WorkoutRating? = workoutRatings.firstOrNull { it.workoutId == id }
    fun morningRatingToday(): MorningRating? = morningRatings.firstOrNull { it.date == LocalDate.now().toString() }

    fun rateWorkout(w: WorkoutItem, rating: Int, note: String = "") {
        if (rating !in 1..5) return
        viewModelScope.launch {
            runCatching {
                ratingStore.rateWorkout(WorkoutRating(w.id, rating, note.trim(), w.standardStrain, w.title, System.currentTimeMillis()))
            }.onFailure { error = "Impossibile salvare la valutazione." }
        }
    }

    /** Aggiorna la coda del feedback: scade le vecchie, chiude quelle già risposte altrove, aggiunge le nuove. */
    /** Risposte sul dolore muscolare date finora (per «Cosa ho imparato» e per i tempi di recupero per muscolo). */
    var domsAnswers by mutableStateOf<List<app.pulse.data.DomsAnswer>>(emptyList())
        private set

    private var sleepVotes: Map<LocalDate, Int> = emptyMap()
    private var sleepNotes: Map<LocalDate, String> = emptyMap()

    /** Allenamenti delle ultime 24 ore di cui chiedere il tipo nella pagina Feedback. */
    fun feedbackKindWorkouts(): List<WorkoutItem> {
        val since = java.time.Instant.now().minusSeconds(24L * 3600)
        return kindQuestions(calendarWorkouts().filter { it.end >= since }).take(3)
    }

    /** La notte finita oggi ancora senza il punteggio di Google: si chiede nella pagina Feedback. */
    fun scoreToNote(): app.pulse.data.SleepSummary? {
        if (!googleHealthConnected || !googleScoreField) return null
        val sleep = metrics?.sleep ?: return null
        val date = sleep.end.atZone(ZoneId.systemDefault()).toLocalDate()
        return sleep.takeIf { date == LocalDate.now() && scoreNotes.none { it.date == date } }
    }

    /** Domande della pagina Feedback che non stanno nella coda dei voti. */
    fun feedbackExtras(): Int = feedbackKindWorkouts().size + sleepDoubts().size +
        (if (scoreToNote() != null) 1 else 0) + (if (illnessQuestion() != null) 1 else 0)

    fun syncFeedback() {
        viewModelScope.launch {
            runCatching {
                feedbackRepo.sync(
                    metrics?.workouts.orEmpty(), workoutRatings.map { it.workoutId }.toSet(), morningRatings.map { it.date }.toSet(),
                    sleepEnd = metrics?.sleep?.end, sleepAsleepMin = metrics?.sleep?.asleepMin, sleepScore = metrics?.sleep?.score,
                    domsLoads = MuscleRecovery.loadsFor(hevyWorkouts, hevyTemplates, allWorkouts(metrics?.workouts.orEmpty()), muscleOverrides, prefs.hiddenWorkouts, System.currentTimeMillis(), workoutVotes()).first,
                    blockedMuscles = MuscleRecovery.blockedFrom(healthIssues, LocalDate.now()).keys,
                    morningMin = prefs.morningMinute, eveningMin = prefs.diaryMinute,
                )
                domsAnswers = feedbackRepo.domsAnswers()
                sleepVotes = feedbackRepo.sleepVotes()
                sleepNotes = feedbackRepo.sleepNotes()
                feedbackBudget = feedbackRepo.budgetToday()
            }
        }
    }

    /** Risposta a una domanda della coda: segna la domanda e salva il voto dove già vive (calibrazione invariata). */
    fun answerFeedback(id: String, rating: Int, note: String = ""): Boolean {
        val item = feedbackOpen.firstOrNull { it.id == id } ?: return false
        if (rating !in (if (item.kind == app.pulse.data.FeedbackKind.DOMS) 0..5 else 1..5)) return false
        val workout = if (item.kind == app.pulse.data.FeedbackKind.WORKOUT) {
            (metrics?.workouts.orEmpty() + pastMetrics?.workouts.orEmpty()).firstOrNull { it.id == item.sourceId }
                ?: run { error = "Non trovo l'allenamento di questa domanda."; return false }
        } else null
        if ((item.kind == app.pulse.data.FeedbackKind.MORNING || item.kind == app.pulse.data.FeedbackKind.SLEEP) && item.sourceId != LocalDate.now().toString()) return false
        viewModelScope.launch {
            runCatching {
                feedbackRepo.answered(id, app.pulse.data.FeedbackQueue.answerJson(rating, note))
                if (item.kind == app.pulse.data.FeedbackKind.SLEEP || item.kind == app.pulse.data.FeedbackKind.DOMS) Unit
                else if (workout != null) rateWorkout(workout, rating, note) else rateMorning(rating, note)
                feedbackBudget = feedbackRepo.budgetToday()
                domsAnswers = feedbackRepo.domsAnswers()
                sleepVotes = feedbackRepo.sleepVotes()
                sleepNotes = feedbackRepo.sleepNotes()
            }.onFailure { error = "Impossibile salvare la risposta." }
        }
        return true
    }

    fun skipFeedback(id: String, reason: String): Boolean {
        if (feedbackOpen.none { it.id == id }) return false
        viewModelScope.launch { runCatching { feedbackRepo.skipped(id, reason) } }
        return true
    }

    fun snoozeFeedback(id: String) {
        viewModelScope.launch { runCatching { feedbackRepo.snooze(id, System.currentTimeMillis() + 3L * 3600 * 1000) } }
    }

    fun removeWorkoutRating(id: String) {
        viewModelScope.launch { runCatching { ratingStore.removeWorkout(id) } }
    }

    fun rateMorning(rating: Int, note: String = "") {
        if (rating !in 1..5) return
        val today = LocalDate.now().toString()
        val standard = metrics?.standardRecovery
        val keepNote = if (note.isBlank()) morningRatingToday()?.note.orEmpty() else note.trim()
        viewModelScope.launch {
            runCatching { ratingStore.rateMorning(MorningRating(today, rating, keepNote, standard)) }
                .onFailure { error = "Impossibile salvare la valutazione." }
        }
    }

    fun resetCalibration() {
        viewModelScope.launch { runCatching { ratingStore.clearAll() } }
    }

    /** Riepilogo tecnico da incollare in chat per capire cosa non va. Contiene solo conteggi e stati. */
    suspend fun diagnosticsText(): String {
        val app = getApplication<Application>()
        val info = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        val sync = app.getSharedPreferences("pulse_sync", android.content.Context.MODE_PRIVATE)
        val lines = mutableListOf(
            "Pulse ${info?.versionName ?: "?"} (${info?.longVersionCode ?: 0})",
            "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MODEL}",
            "Stato Health Connect: $status",
            "Google Health: ${if (prefs.googleHealthOn) "collegato" else "non collegato"} ${prefs.googleHealthStatus}",
            "Google Health, ossigeno: ${if (prefs.googleSpo2On) "attivo" else "non attivo"} ${prefs.googleSpo2Status}",
            "Tema: $themeMode, AMOLED $amoled, colore $accentKey",
            "Storico: giorni scelti ${if (prefs.historyImportDays < 0) "tutto" else prefs.historyImportDays.toString()}, più vecchio importato ${prefs.historyOldestDone ?: "nessuno"}",
            "Importazione: ${importProgress?.let { "${it.doneDays}/${it.totalDays}" } ?: "non avviata"}, in corso $importRunning, completata ${prefs.historyImportDone}, errore ${importError ?: "nessuno"}",
            "Ultima sincronizzazione: ${sync.getLong("last_success_ms", 0L).takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it) } ?: "mai"}",
            "Modifiche rilevate: ${sync.getInt("last_change_count", 0)}, ultimo errore: ${sync.getString("last_error", null) ?: "nessuno"}",
            "Giorni nel database: ${history.size}, con recupero ${history.count { it.recovery != null }}, con HRV ${history.count { it.hrv != null }}, con sonno ${history.count { it.sleepScore != null }}",
        )
        if (status == HcStatus.READY || status == HcStatus.NEEDS_PERMISSION) {
            lines += "--- Health Connect ---"
            lines += runCatching { repo.diagnostics() }.getOrElse { "errore ${it.javaClass.simpleName}" }
        }
        lines += "--- Widget (ultimi passaggi) ---"
        lines += WidgetLog.read(app).takeLast(40).ifEmpty { listOf("nessuno") }
        lines += "--- Coach (Gemini) ---"
        lines += "Chiave inserita: ${prefs.geminiKey.isNotBlank()}, modello scelto: ${prefs.geminiModel}"
        GeminiClient.listModels(prefs.geminiKey)
            .onSuccess { names ->
                lines += "Modelli disponibili: ${names.size}; il modello scelto è presente: ${names.any { it == prefs.geminiModel.removePrefix("models/") }}"
                lines += names.take(40).joinToString(", ")
            }
            .onFailure { lines += "Elenco modelli: ${it.message}" }
        return lines.joinToString("\n")
    }

    fun historyReadFeatureAvailable(): Boolean = repo.historyReadFeatureAvailable()

    private var historyJob: kotlinx.coroutines.Job? = null

    /** Con il permesso sullo storico si legge più indietro: l'importazione riparte da capo, anche se era in corso. */
    fun onHistoryPermissionGranted() {
        viewModelScope.launch {
            historyJob?.cancelAndJoin()
            restartHistoryImport(prefs.historyImportDays)
        }
    }

    /** Importa lo storico a blocchi; se è già completo o in corso non fa nulla. */
    fun startHistoryImport() {
        if (importRunning) return
        historyJob = viewModelScope.launch {
            importRunning = true
            importError = null
            try {
                HistoryImporter(getApplication(), repo, prefs).run { importProgress = it }
            } catch (e: Exception) {
                importError = e.message ?: "Importazione interrotta"
            } finally {
                importRunning = false
            }
        }
    }

    /** Primo giorno per cui l'app ha dati (storico importato o sincronizzato), null se non ce ne sono. */
    fun oldestDataDate(): LocalDate? = (history.map { it.date } + (metrics?.sleepHistory?.filter { it.second > 0 }?.map { it.first } ?: emptyList())).minOrNull()

    /** Insight calcolati con regole sui dati: riepilogo settimanale, avvisi, correlazioni e tendenze. */
    fun insights(): app.pulse.data.InsightResult {
        val zone = java.time.ZoneId.systemDefault()
        val caffeine = intake.filter { it.kind == "caffeina" }
            .groupBy { java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
            .mapValues { (_, l) -> l.sumOf { it.amount } }
        return app.pulse.data.Insights.compute(
            app.pulse.data.InsightInput(
                today = LocalDate.now(), points = personalHistory(), workouts = workoutDays,
                weights = weights.mapNotNull { runCatching { LocalDate.parse(it.date) to it.kg }.getOrNull() },
                caffeineMg = caffeine, sleepTargetH = prefs.sleepTargetH.toDouble(),
                weightGoalKg = prefs.weightGoalKg.toDouble().takeIf { it > 0 }, caffeineLimitMg = prefs.caffeineLimitMg,
                loadWarnPct = prefs.loadWarnPct, hevy = hevyWorkouts, templates = hevyTemplates,
                extraSignals = mapOf(
                    app.pulse.data.BaselineSignal.RESP to history.mapNotNull { p -> p.respiratoryRate?.let { p.date to it } }.toMap(),
                    app.pulse.data.BaselineSignal.SKIN_TEMP to history.mapNotNull { p -> p.skinTempDelta?.let { p.date to it } }.toMap(),
                    app.pulse.data.BaselineSignal.SPO2 to history.mapNotNull { p -> p.spo2?.let { p.date to it } }.toMap(),
                ),
                zLimit = illnessZLimit(),
                sick = sickDays,
            ),
        )
    }

    // ---- Avviso di possibile malattia ----

    /** Cambia a ogni risposta o nuovo avviso, per ridisegnare le schede. */
    var illnessRev by mutableStateOf(0)
        private set

    /** Soglia dell'avviso, tarata sulle tue risposte e sui malessere registrati. */
    fun illnessZLimit(): Double = app.pulse.data.IllnessAlert.zLimit(
        app.pulse.data.IllnessAlert.parseDates(prefs.illnessAlertDates), app.pulse.data.IllnessAlert.parseDates(prefs.illnessNoDates), healthIssues,
    )

    /** L'avviso di oggi, se c'è; il giorno si ricorda per tarare la soglia. */
    fun illnessAlertToday(): app.pulse.data.IllnessAlertResult? {
        val today = LocalDate.now()
        val sick = sickDays
        // Con un malessere già registrato non chiedo se ne stai covando uno.
        if (today in sick) return null
        val series = app.pulse.data.Insights.baselineSeries(
            personalHistory(),
            mapOf(
                app.pulse.data.BaselineSignal.RESP to history.mapNotNull { p -> p.respiratoryRate?.let { p.date to it } }.toMap(),
                app.pulse.data.BaselineSignal.SKIN_TEMP to history.mapNotNull { p -> p.skinTempDelta?.let { p.date to it } }.toMap(),
                app.pulse.data.BaselineSignal.SPO2 to history.mapNotNull { p -> p.spo2?.let { p.date to it } }.toMap(),
            ),
        )
        val r = app.pulse.data.IllnessAlert.evaluate(series, today, illnessZLimit(), sick)
        if (!r.active) return null
        val known = app.pulse.data.IllnessAlert.parseDates(prefs.illnessAlertDates)
        if (today !in known) prefs.illnessAlertDates = app.pulse.data.IllnessAlert.formatDates(known + today)
        return r
    }

    /** La domanda «stai covando qualcosa?» è aperta se c'è un avviso oggi e non hai ancora risposto. */
    fun illnessQuestion(): app.pulse.data.IllnessAlertResult? {
        illnessRev
        if (prefs.illnessAnsweredDate == LocalDate.now().toString()) return null
        return illnessAlertToday()
    }

    /** «Sì» registra un malessere (tipo Malessere) dal primo giorno fuori norma; «no» segna l'avviso come falso allarme. */
    fun answerIllness(ill: Boolean) {
        val today = LocalDate.now()
        val r = illnessAlertToday()
        prefs.illnessAnsweredDate = today.toString()
        if (ill) {
            addIssue(app.pulse.data.IssueType.ILLNESS, "Malessere", emptyList(), app.pulse.data.BodySide.BOTH, 3, r?.since ?: today, 3, "Registrato dopo l'avviso dei segnali fuori norma.")
        } else {
            prefs.illnessNoDates = app.pulse.data.IllnessAlert.formatDates(app.pulse.data.IllnessAlert.parseDates(prefs.illnessNoDates) + today)
        }
        illnessRev++
        settingsRev++
    }

    var insightComment by mutableStateOf(prefs.insightComment.takeIf { it.isNotBlank() })
        private set
    /** La notifica del riepilogo settimanale chiede di aprire la pagina Insight. */
    var openInsights by mutableStateOf(false)

    var insightCommentBusy by mutableStateOf(false)
        private set
    private var insightTried = ""

    /**
     * Commento breve agli insight, scritto in automatico dal modello più veloce (livello 0). Si rigenera solo quando i dati
     * cambiano o passa un giorno, così non consuma quote inutilmente; [force] lo riscrive su richiesta.
     */
    fun refreshInsightComment(force: Boolean = false) {
        if (insightCommentBusy) return
        val r = insights()
        if (r.insights.isEmpty()) return
        val digest = app.pulse.data.Insights.digest(r)
        val key = LocalDate.now().toString() + ":" + digest.hashCode()
        if (!force && key == prefs.insightCommentKey && prefs.insightComment.isNotBlank()) { insightComment = prefs.insightComment; return }
        if (!force && key == insightTried) return
        insightTried = key
        insightCommentBusy = true
        viewModelScope.launch {
            val system = "Sei il Coach di Pulse, un'app di salute. Commenta in italiano, in 2 o 3 frasi brevi, gli insight che ricevi: " +
                "cosa conta di più oggi e un consiglio pratico. Usa solo i dati dati, non inventare numeri, niente elenchi, niente marcatori tra parentesi quadre.\n" +
                CoachStyle.nowBlock(java.time.LocalDateTime.now()) + CoachStyle.promptBlock(prefs.coachIntensity)
            val outcome = runCatching { engine.ask(system, listOf(ChatMessage("user", digest)), 0) { usageRev++ } }.getOrNull()
            if (outcome is CoachOutcome.Success) {
                val text = app.pulse.data.Insights.cleanComment(outcome.text)
                if (text.isNotBlank()) {
                    prefs.insightComment = text; prefs.insightCommentKey = key; insightComment = text
                }
            }
            insightCommentBusy = false
        }
    }

    /** Tutti gli allenamenti salvati (per lo storico esteso), esclusi quelli nascosti come doppioni. */
    /** Allenamenti da mostrare: quelli letti ora da Health Connect più i salvati (incluso Hevy), dal più recente. */
    fun allWorkouts(live: List<WorkoutItem>): List<WorkoutItem> {
        if (selectedDate != null) return live
        val ids = live.map { it.id }.toSet()
        return (live + workoutArchive.filter { it.id !in ids && it.id !in prefs.hiddenWorkouts }).sortedByDescending { it.start }
    }

    /** Tutti gli allenamenti (live + archivio) per la pagina Calendario, indipendentemente dal giorno scelto altrove. */
    fun calendarWorkouts(): List<WorkoutItem> {
        // Come nello Sport: personalize() toglie le sedute nascoste (le copie Fitbit di quelle di Hevy).
        val live = metrics?.let { personalize(it) }?.workouts.orEmpty()
        val ids = live.map { it.id }.toSet()
        return (live + workoutArchive.filter { it.id !in ids && it.id !in prefs.hiddenWorkouts }).sortedByDescending { it.start }
    }

    /** Eventi del calendario del telefono in un periodo che sembrano allenamenti (stesse parole della registrazione automatica). */
    suspend fun plannedWorkouts(from: LocalDate, to: LocalDate): List<app.pulse.data.CalendarEvent> {
        if (!prefs.calendarEnabled || !calendarRepository.hasReadPermission()) return emptyList()
        val zone = java.time.ZoneId.systemDefault()
        val words = app.pulse.data.CalendarWorkouts.parseKeywords(prefs.calendarKeywords)
        return runCatching {
            calendarRepository.events(from.atStartOfDay(zone).toInstant().toEpochMilli(), to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), prefs.calendarReadIds, 400)
        }.getOrDefault(emptyList()).filter { !it.allDay && app.pulse.data.CalendarWorkouts.match(it.title, words) != null }
    }

    /** Il Coach chiede di aprire la pagina Calendario (mese "AAAA-MM" o giorno "AAAA-MM-GG"). */
    var calendarRequest by mutableStateOf<String?>(null)

    /** Il Coach chiede di aprire lo Storico degli allenamenti nello Sport. */
    var historyRequest by mutableStateOf<app.pulse.data.HistoryRequest?>(null)

    var workoutDays by mutableStateOf<List<app.pulse.data.WorkoutDay>>(emptyList())
        private set

    /** Allenamenti salvati più vecchi di quelli che Health Connect mostra ora, per l'elenco completo. */
    var workoutArchive by mutableStateOf<List<WorkoutItem>>(emptyList())
        private set

    /** Allenamenti di Hevy con il dettaglio, e il catalogo degli esercizi (muscoli lavorati). */
    var hevyWorkouts by mutableStateOf<List<HevyWorkout>>(emptyList())
        private set
    var hevyTemplates by mutableStateOf<Map<String, HevyTemplate>>(emptyMap())
        private set
    var hevyBusy by mutableStateOf(false)
        private set
    var hevyMessage by mutableStateOf<String?>(null)
        private set

    val hevyConnected: Boolean get() { @Suppress("UNUSED_VARIABLE") val rev = settingsRev; return prefs.hevyKey.isNotBlank() }
    val hevyLastSync: Long get() { @Suppress("UNUSED_VARIABLE") val rev = settingsRev; return prefs.hevyLastSyncMs }

    private fun loadHevy() {
        viewModelScope.launch {
            hevyWorkouts = runCatching { hevy.workouts() }.getOrDefault(emptyList())
            hevyTemplates = runCatching { hevy.templates() }.getOrDefault(emptyMap())
            // Il Coach deve vedere tutti gli esercizi di Hevy, non solo quelli già usati, per scrivere i nomi esatti.
            if (hevyConnected && runCatching { hevy.ensureFullCatalog() }.getOrDefault(false)) {
                hevyTemplates = runCatching { hevy.templates() }.getOrDefault(hevyTemplates)
            }
        }
    }

    /** Controlla la chiave e, se va bene, la salva e importa tutto lo storico. */
    fun connectHevy(key: String) {
        if (key.isBlank() || hevyBusy) return
        hevyBusy = true; hevyMessage = "Controllo la chiave…"
        viewModelScope.launch {
            val err = hevy.testKey(key.trim())
            if (err != null) { hevyMessage = err; hevyBusy = false; return@launch }
            prefs.hevyKey = key.trim()
            settingsRev++
            hevyBusy = false
            syncHevy(full = true)
        }
    }

    fun syncHevy(full: Boolean = false, manual: Boolean = false) {
        if (hevyBusy || prefs.hevyKey.isBlank()) return
        // All'apertura dell'app non serve ricontrollare più di una volta ogni pochi minuti.
        if (!full && !manual && System.currentTimeMillis() - prefs.hevyLastSyncMs < 3 * 60_000L) return
        hevyBusy = true
        hevyMessage = if (full) "Importo gli allenamenti di Hevy…" else "Aggiorno Hevy…"
        viewModelScope.launch {
            val r = hevy.sync(full)
            hevyMessage = r.error ?: if (r.added > 0) "Hevy aggiornato: ${r.added} nuovi allenamenti." else "Hevy è già aggiornato."
            settingsRev++
            hevyBusy = false
            loadHevy()
            loadWorkoutDays()
        }
    }

    fun disconnectHevy() {
        viewModelScope.launch {
            hevy.wipe()
            prefs.hevyKey = ""
            hevyWorkouts = emptyList(); hevyTemplates = emptyMap()
            hevyMessage = "Hevy scollegato: gli allenamenti importati sono stati tolti da Pulse (su Hevy non cambia nulla)."
            settingsRev++
            loadWorkoutDays()
        }
    }

    fun hevyDetail(entryId: String): HevyWorkout? =
        if (entryId.startsWith(HevyRepository.PREFIX)) hevyWorkouts.firstOrNull { it.id == entryId.removePrefix(HevyRepository.PREFIX) } else null

    fun loadWorkoutDays() {
        if (hevyWorkouts.isEmpty() && prefs.hevyKey.isNotBlank()) loadHevy()
        viewModelScope.launch {
            val hidden = prefs.hiddenWorkouts
            workoutDays = runCatching { healthHistoryStore.allWorkoutDays() }.getOrDefault(emptyList()).filter { it.id !in hidden }
            val stored = runCatching { healthHistoryStore.allWorkoutItems() }.getOrDefault(emptyList())
            val live = metrics?.workouts.orEmpty().filter { it.id !in hidden }
            runCatching { importRecovery(stored.filter { it.id !in hidden } + live) }
            val v2Snapshot = if (usesCalibrationV2) calibrationV2 else null
            workoutArchive = stored
                .filter { it.id !in hidden && !app.pulse.data.RecoveryRules.isRecoveryExercise(it.type) }
                .map { w -> if (calibrationIsDefault) w else w.copy(strain = personalWorkoutStrain(w, v2Snapshot)) }
        }
    }

    /** Minuti di sonno per giorno: lo storico completo, più gli ultimi giorni appena letti. */
    fun sleepMinutes(): Map<LocalDate, Int> {
        val out = HashMap<LocalDate, Int>()
        history.forEach { p -> p.asleepMin?.takeIf { it > 0 }?.let { out[p.date] = it } }
        metrics?.sleepHistory?.forEach { (d, m) -> if (m > 0) out[d] = m }
        return out
    }

    /** Le notti per lo storico del sonno: quelle salvate, con in più gli ultimi giorni appena letti. */
    fun sleepNights(): Map<LocalDate, app.pulse.data.SleepNight> {
        val out = HashMap<LocalDate, app.pulse.data.SleepNight>()
        history.forEach { p ->
            p.asleepMin?.takeIf { it > 0 }?.let { out[p.date] = app.pulse.data.SleepNight(p.date, it, p.napMin, p.sleepScore, p.sleepStartMs, p.sleepEndMs) }
        }
        val naps = napMinutes()
        metrics?.sleepHistory?.forEach { (d, m) ->
            if (m > 0) out[d] = out[d]?.copy(minutes = m) ?: app.pulse.data.SleepNight(d, m, naps[d] ?: 0)
        }
        metrics?.sleep?.takeIf { it.asleepMin > 0 }?.let { s ->
            val d = s.end.atZone(ZoneId.systemDefault()).toLocalDate()
            out[d] = app.pulse.data.SleepNight(d, s.asleepMin, naps[d] ?: 0, s.score, s.start.toEpochMilli(), s.end.toEpochMilli())
        }
        return out
    }

    /** Il periodo con cui aprire lo storico del sonno (richiesta del Coach). */
    var sleepHistoryRequest by mutableStateOf<app.pulse.data.Period?>(null)

    /** Vero quando dallo storico si apre una notte: la pagina Sonno torna in cima. */
    var sleepNightRequest by mutableStateOf(false)

    fun openSleepNight(date: LocalDate) {
        selectDate(date)
        sleepNightRequest = true
        healthRequest = 0
    }

    /** Minuti di pisolino per giorno (solo per i totali descrittivi: mai per debito o punteggi). */
    fun napMinutes(): Map<LocalDate, Int> = history.filter { it.napMin > 0 }.associate { it.date to it.napMin }

    private var googleRev by mutableStateOf(0)
    var googleHealthBusy by mutableStateOf(false)
        private set
    var googleHealthMessage by mutableStateOf<String?>(null)
        private set

    val googleHealthConnected: Boolean get() { @Suppress("UNUSED_VARIABLE") val rev = googleRev; return prefs.googleHealthOn }
    val googleSleep: List<app.pulse.data.GoogleSleep>
        get() { @Suppress("UNUSED_VARIABLE") val rev = googleRev; return app.pulse.data.GoogleSleep.decode(prefs.googleSleep) }

    /** Primo collegamento: se Google chiede il consenso, [askConsent] apre la sua finestra. */
    fun connectGoogleHealth(askConsent: (android.app.PendingIntent) -> Unit) {
        if (googleHealthBusy) return
        googleHealthBusy = true
        googleHealthMessage = null
        viewModelScope.launch {
            try {
                val result = app.pulse.data.GoogleHealth.authorize(getApplication<Application>())
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) askConsent(pending) else readGoogleSleep(result.accessToken)
            } catch (e: Exception) {
                googleFailed(e)
            }
            googleHealthBusy = false
        }
    }

    fun googleHealthConsentResult(data: android.content.Intent?, ok: Boolean) {
        viewModelScope.launch {
            googleHealthBusy = true
            try {
                // Anche con un esito negativo Play services dice il perché (ad esempio errore 10).
                val result = app.pulse.data.GoogleHealth.resultFromIntent(getApplication<Application>(), data)
                if (ok) readGoogleSleep(result.accessToken) else googleHealthMessage = "Accesso non concesso."
            } catch (e: Exception) {
                googleFailed(e)
            }
            googleHealthBusy = false
        }
    }

    /** Rilegge senza mostrare finestre: se serve di nuovo il consenso lo dice e basta. */
    fun syncGoogleHealth() {
        if (!prefs.googleHealthOn || googleHealthBusy) return
        googleHealthBusy = true
        viewModelScope.launch {
            try {
                val result = app.pulse.data.GoogleHealth.authorize(getApplication<Application>())
                if (result.hasResolution()) {
                    prefs.googleHealthOn = false
                    googleRev++
                    googleHealthMessage = "Google chiede di nuovo il consenso: premi Collega Google Health."
                    prefs.googleHealthStatus = "consenso scaduto"
                } else {
                    readGoogleSleep(result.accessToken)
                    if (prefs.googleSpo2On) syncGoogleSpo2()
                }
            } catch (e: Exception) {
                googleFailed(e)
            }
            googleHealthBusy = false
        }
    }

    val googleSpo2On: Boolean get() { @Suppress("UNUSED_VARIABLE") val rev = googleRev; return prefs.googleSpo2On }

    /** Attiva l'ossigeno: è un permesso a parte, così un rifiuto non tocca il collegamento del sonno. */
    fun enableGoogleSpo2(askConsent: (android.app.PendingIntent) -> Unit) {
        if (googleHealthBusy) return
        googleHealthBusy = true
        googleHealthMessage = null
        viewModelScope.launch {
            try {
                val result = app.pulse.data.GoogleHealth.authorize(getApplication<Application>(), app.pulse.data.GoogleHealth.SCOPE_SPO2)
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) askConsent(pending) else readGoogleSpo2(result.accessToken)
            } catch (e: Exception) {
                googleSpo2Failed(e)
            }
            googleHealthBusy = false
        }
    }

    fun googleSpo2ConsentResult(data: android.content.Intent?, ok: Boolean) {
        viewModelScope.launch {
            googleHealthBusy = true
            try {
                val result = app.pulse.data.GoogleHealth.resultFromIntent(getApplication<Application>(), data)
                if (ok) readGoogleSpo2(result.accessToken) else googleHealthMessage = "Accesso all'ossigeno non concesso."
            } catch (e: Exception) {
                googleSpo2Failed(e)
            }
            googleHealthBusy = false
        }
    }

    fun disableGoogleSpo2() {
        clearGoogleSpo2()
        viewModelScope.launch { rereadNights() }
    }

    private fun clearGoogleSpo2() {
        prefs.googleSpo2On = false
        prefs.googleSpo2Status = ""
        app.pulse.data.GoogleSpo2.clear(getApplication<Application>())
        googleRev++
    }

    private suspend fun syncGoogleSpo2() {
        try {
            val result = app.pulse.data.GoogleHealth.authorize(getApplication<Application>(), app.pulse.data.GoogleHealth.SCOPE_SPO2)
            if (result.hasResolution()) {
                prefs.googleSpo2On = false
                prefs.googleSpo2Status = "consenso scaduto"
                googleHealthMessage = "Google chiede di nuovo il consenso per l'ossigeno: riattivalo."
                googleRev++
            } else {
                readGoogleSpo2(result.accessToken)
            }
        } catch (e: Exception) {
            googleSpo2Failed(e)
        }
    }

    private suspend fun readGoogleSpo2(token: String?) {
        if (token == null) throw app.pulse.data.GoogleHealthException("Google non ha dato il permesso di lettura.")
        val now = java.time.Instant.now()
        val result = app.pulse.data.GoogleHealth.spo2(token, now.minus(java.time.Duration.ofDays(14)), now)
        val changed = app.pulse.data.GoogleSpo2.save(getApplication<Application>(), result.points)
        prefs.googleSpo2On = true
        prefs.googleSpo2Status = "${result.points.size} misure; campi: ${result.fields}"
        googleRev++
        if (changed) rereadNights()
    }

    private fun googleSpo2Failed(e: Exception) {
        val text = app.pulse.data.GoogleHealth.errorText(e)
        googleHealthMessage = "Ossigeno: $text"
        prefs.googleSpo2Status = text.take(300)
    }

    /** Ricalcola i valori degli ultimi giorni quando cambiano le misure di ossigeno. */
    private suspend fun rereadNights() {
        runCatching {
            val today = LocalDate.now(ZoneId.systemDefault())
            prefs.retroSyncDay = ""
            retroSync(today)
            val loaded = repo.load(prefs)
            sleepHistoryStore.save(loaded.sleepHistory, loaded.napOnlyDays)
            healthHistoryStore.saveSnapshot(today, loaded)
            metrics = loaded.copy(sleepHistory = sleepHistoryStore.recent())
        }
        nightSeries = null
        metrics?.sleep?.let { loadNightSeries(it) }
    }

    private suspend fun readGoogleSleep(token: String?) {
        if (token == null) throw app.pulse.data.GoogleHealthException("Google non ha dato il permesso di lettura.")
        val now = java.time.Instant.now()
        val result = app.pulse.data.GoogleHealth.sleep(token, now.minus(java.time.Duration.ofDays(14)), now)
        prefs.googleHealthOn = true
        prefs.googleSleep = app.pulse.data.GoogleSleep.encode(result.nights)
        prefs.googleHealthStatus = "${result.nights.size} sessioni, ${result.nights.count { it.shortAwakenings != null }} con brevi risvegli; campi: ${result.fields}"
        googleHealthMessage = null
        googleRev++
    }

    private fun googleFailed(e: Exception) {
        val text = app.pulse.data.GoogleHealth.errorText(e)
        googleHealthMessage = text
        prefs.googleHealthStatus = text.take(300)
    }

    fun disconnectGoogleHealth() {
        clearGoogleSpo2()
        prefs.googleHealthOn = false
        prefs.googleSleep = ""
        prefs.googleHealthStatus = ""
        googleHealthMessage = "Scollegato. Per togliere anche il permesso: Account Google, Connessioni di terze parti."
        googleRev++
    }

    private var scoreRev by mutableStateOf(0)

    var googleScoreField: Boolean
        get() { @Suppress("UNUSED_VARIABLE") val rev = scoreRev; return prefs.googleScoreField }
        set(v) { prefs.googleScoreField = v; scoreRev++ }

    val scoreNotes: List<app.pulse.data.ScoreNote>
        get() { @Suppress("UNUSED_VARIABLE") val rev = scoreRev; return app.pulse.data.ScoreNote.decode(prefs.googleScores) }

    /** Annota il punteggio che Google ha dato a questa notte; non cambia nessun calcolo. */
    fun saveGoogleScore(score: Int, sleep: app.pulse.data.SleepSummary) {
        val night = app.pulse.data.GoogleSleep.forNight(googleSleep, sleep.start, sleep.end)
        val note = app.pulse.data.ScoreNote.of(score, sleep, night, ZoneId.systemDefault())
        prefs.googleScores = app.pulse.data.ScoreNote.encode(app.pulse.data.ScoreNote.put(scoreNotes, note))
        scoreRev++
    }

    fun removeGoogleScore(date: LocalDate) {
        prefs.googleScores = app.pulse.data.ScoreNote.encode(scoreNotes.filter { it.date != date })
        scoreRev++
    }

    /** Il confronto da copiare, completato con i dati di Google Health arrivati nel frattempo. */
    fun scoreComparisonText(): String = app.pulse.data.ScoreNote.table(
        scoreNotes.map {
            it.withGoogle(app.pulse.data.GoogleSleep.forNight(googleSleep, java.time.Instant.ofEpochMilli(it.startMs), java.time.Instant.ofEpochMilli(it.endMs)))
        },
        sleepVotes,
        sickDays,
        sleepNotes,
    )

    /** Pause di sonno su cui Pulse ha un dubbio. */
    fun sleepDoubts(): List<app.pulse.data.SleepDoubt> {
        @Suppress("UNUSED_VARIABLE") val rev = settingsRev
        @Suppress("UNUSED_VARIABLE") val data = metrics
        return prefs.sleepDoubts
    }

    /** Risposta dell'utente: si ricordano la scelta e si ricalcolano i giorni toccati dalla pausa. */
    fun answerSleepDoubt(key: String, separate: Boolean): Boolean {
        val doubt = prefs.sleepDoubts.firstOrNull { it.key == key } ?: return false
        prefs.sleepGapAnswers = prefs.sleepGapAnswers + (key to if (separate) app.pulse.data.SleepDoubt.SEPARATE else app.pulse.data.SleepDoubt.AWAKE)
        prefs.sleepDoubts = prefs.sleepDoubts.filter { it.key != key }
        settingsRev++
        if (separate) viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val yesterday = LocalDate.now(zone).minusDays(1)
            val first = doubt.firstEnd.atZone(zone).toLocalDate()
            val last = minOf(doubt.date(zone), yesterday)
            if (!first.isAfter(last)) runCatching {
                for ((date, m) in repo.loadBlock(prefs, first, last)) {
                    healthHistoryStore.saveSnapshot(date, m, pruneWorkouts = false)
                    sleepHistoryStore.save(listOfNotNull(m.sleep?.let { date to it.asleepMin }), setOfNotNull(date.takeIf { m.sleep == null && m.napMin > 0 }))
                }
            }
            refresh(force = true)
        }
        return true
    }

    /** Percorso di un allenamento letto da Health Connect dopo il consenso. */
    fun saveWorkoutRoute(id: String, route: List<Pair<Double, Double>>) {
        if (route.isEmpty()) return
        savedRoutes[id] = route
        viewModelScope.launch { healthHistoryStore.saveRoute(id, route) }
    }

    /**
     * Percorsi salvati dopo il consenso. L'allenamento letto dal vivo da Health Connect arriva senza percorso
     * (chiede ancora il consenso), quindi il tracciato salvato va sovrapposto a quello letto.
     */
    val savedRoutes = androidx.compose.runtime.mutableStateMapOf<String, List<Pair<Double, Double>>>()

    suspend fun loadSavedRoute(id: String) {
        if (savedRoutes.containsKey(id)) return
        val r = runCatching { healthHistoryStore.savedRoute(id) }.getOrDefault(emptyList())
        if (r.isNotEmpty()) savedRoutes[id] = r
    }

    /** Ricomincia l'importazione da capo con un numero di giorni diverso. */
    fun restartHistoryImport(days: Int) {
        if (importRunning) return
        prefs.historyImportDays = days
        prefs.historyOldestDone = null
        prefs.historyImportDone = false
        importProgress = null
        startHistoryImport()
    }

    // ---------- Nutrizione ----------

    fun foodToday(): List<FoodEntry> {
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return food.filter { it.time >= start }.sortedByDescending { it.time }
    }

    // ---------- Acqua, caffeina, peso ----------

    private fun dayStartMs() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun intakeToday(kind: String): List<app.pulse.data.IntakeEntry> =
        intake.filter { it.kind == kind && it.time >= dayStartMs() }.sortedByDescending { it.time }

    fun waterToday(): Int = intakeToday("acqua").sumOf { it.amount }
    fun caffeineToday(): Int = intakeToday("caffeina").sumOf { it.amount }
    fun latestWeight(): app.pulse.data.WeightEntry? = weights.lastOrNull()

    // ---------- Scrittura su Health Connect ----------

    /** Scrive su Health Connect se l'utente l'ha attivato e il permesso c'è; un errore non blocca mai il salvataggio in Pulse. */
    private suspend fun hcWrite(kind: app.pulse.data.HcKind, enabled: Boolean, block: suspend app.pulse.data.HealthWriter.() -> Unit) {
        if (!enabled) return
        try {
            if (writer.hasPermission(kind)) writer.block() else error = "Manca il permesso di scrittura su Health Connect (Impostazioni → Dati)."
        } catch (_: Exception) {
            error = "Salvato in Pulse, ma non riesco a scrivere su Health Connect."
        }
    }

    /** Toglie da Health Connect ciò che Pulse aveva scritto; silenzioso se non c'è nulla o manca il permesso. */
    private suspend fun hcDelete(kind: app.pulse.data.HcKind, block: suspend app.pulse.data.HealthWriter.() -> Unit) {
        runCatching { if (writer.hasPermission(kind)) writer.block() }
    }

    fun setHcWrite(weight: Boolean? = null, water: Boolean? = null, food: Boolean? = null) {
        weight?.let { prefs.hcWriteWeight = it }
        water?.let { prefs.hcWriteWater = it }
        food?.let { prefs.hcWriteFood = it }
        settingsRev++
    }

    fun hcWriteState(): Triple<Boolean, Boolean, Boolean> = Triple(prefs.hcWriteWeight, prefs.hcWriteWater, prefs.hcWriteFood)

    /** Cancella da Health Connect tutto ciò che ha scritto Pulse (allenamenti, peso, acqua, pasti). */
    fun deleteEverythingFromHc() {
        viewModelScope.launch {
            try {
                writer.deleteEverything()
                refresh(true)
            } catch (_: Exception) {
                error = "Non riesco a cancellare da Health Connect: controlla il permesso di scrittura."
            }
        }
    }

    fun reportError(msg: String) { error = msg }

    fun dismissError() { error = null }

    var hcCopyState by mutableStateOf<String?>(null)
        private set

    /**
     * Copia su Health Connect peso, acqua e pasti già salvati in Pulse (solo i tipi con l'interruttore acceso). Si può ripetere:
     * ogni voce ha un identificatore fisso, quindi si aggiorna invece di duplicarsi.
     */
    fun copyHistoryToHc() {
        if (hcCopyState?.startsWith("Copio") == true) return
        val wantWeight = prefs.hcWriteWeight; val wantWater = prefs.hcWriteWater; val wantFood = prefs.hcWriteFood
        if (!wantWeight && !wantWater && !wantFood) { hcCopyState = "Accendi prima almeno un interruttore (peso, acqua o pasti)."; return }
        hcCopyState = "Copio i dati su Health Connect…"
        viewModelScope.launch {
            hcCopyState = try {
                var n = 0
                val missing = mutableListOf<String>()
                if (wantWeight) if (writer.hasPermission(app.pulse.data.HcKind.WEIGHT)) {
                    bodyStore.observeWeights().first().forEach { writer.writeWeight(it.date, it.kg); n++ }
                } else missing += "peso"
                if (wantWater) if (writer.hasPermission(app.pulse.data.HcKind.WATER)) {
                    bodyStore.observeIntakeFrom(0).first().filter { it.kind == "acqua" }.forEach { writer.writeWater(it.id, it.amount, it.time); n++ }
                } else missing += "acqua"
                if (wantFood) if (writer.hasPermission(app.pulse.data.HcKind.FOOD)) {
                    food.forEach { writer.writeFood(it); n++ }
                } else missing += "pasti"
                "Copiate $n voci." + if (missing.isNotEmpty()) " Manca il permesso di scrittura per: ${missing.joinToString(", ")}." else ""
            } catch (_: Exception) {
                "Non sono riuscito a copiare tutto: controlla il permesso di scrittura e riprova."
            }
        }
    }

    fun isOwnWorkout(w: WorkoutItem): Boolean = w.source == appContext.packageName

    /** Registra un allenamento a mano su Health Connect; torna true se i dati sono validi e la scrittura è partita. */
    /**
     * Registra un allenamento. [onDone] riceve null se è andata bene, altrimenti il motivo: la scheda lo mostra al suo interno
     * e resta aperta, invece di chiudersi senza spiegazioni.
     */
    fun registerWorkout(title: String, sport: String?, start: java.time.Instant, minutes: Int, notes: String? = null, onDone: (String?) -> Unit = {}): Boolean {
        if (minutes !in 5..720 || start.isAfter(java.time.Instant.now().plusSeconds(60))) {
            val msg = "Controlla ora e durata: l'allenamento deve essere già iniziato e durare da 5 minuti a 12 ore."
            error = msg; onDone(msg)
            return false
        }
        viewModelScope.launch {
            val failure: String? = try {
                if (!writer.hasPermission(app.pulse.data.HcKind.WORKOUT)) {
                    "Manca il permesso di scrittura su Health Connect: toccane il pulsante qui sotto o concedilo in Impostazioni → Dati."
                } else {
                    val name = title.ifBlank { sport?.replaceFirstChar { it.uppercase() } ?: "Allenamento" }
                    writer.writeWorkout(name, app.pulse.data.HealthWriter.typeFor(sport), start, start.plusSeconds(minutes * 60L), notes)
                    refresh(true)
                    null
                }
            } catch (_: Exception) {
                "Non riesco a scrivere l'allenamento su Health Connect."
            }
            if (failure != null) error = failure
            onDone(failure)
        }
        return true
    }

    private fun findWorkout(id: String): WorkoutItem? = (metrics?.workouts.orEmpty() + pastMetrics?.workouts.orEmpty() + workoutArchive).firstOrNull { it.id == id }

    fun renameWorkout(id: String, title: String): Boolean {
        val w = findWorkout(id)
        if (w == null || !isOwnWorkout(w) || title.isBlank()) { error = "Posso rinominare solo gli allenamenti scritti da Pulse."; return false }
        viewModelScope.launch {
            try {
                if (writer.renameWorkout(id, title.trim())) refresh(true) else error = "Allenamento non trovato su Health Connect."
            } catch (_: Exception) {
                error = "Non riesco a rinominare l'allenamento."
            }
        }
        return true
    }

    fun deleteOwnWorkout(id: String): Boolean {
        val w = findWorkout(id)
        if (w == null || !isOwnWorkout(w)) { error = "Posso eliminare solo gli allenamenti scritti da Pulse."; return false }
        viewModelScope.launch {
            try {
                if (writer.deleteWorkout(id)) {
                    runCatching { healthHistoryStore.deleteWorkout(id) }
                    refresh(true)
                } else error = "Allenamento non trovato su Health Connect."
            } catch (_: Exception) {
                error = "Non riesco a eliminare l'allenamento."
            }
        }
        return true
    }

    fun addIntake(kind: String, amount: Int, label: String) {
        if (amount <= 0) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                bodyStore.addIntake(app.pulse.data.IntakeEntry(now, kind, amount, label, now))
            } catch (_: Exception) {
                error = "Impossibile salvare la registrazione."
                return@launch
            }
            if (kind == "acqua") hcWrite(app.pulse.data.HcKind.WATER, prefs.hcWriteWater) { writeWater(now, amount, now) }
        }
    }

    fun removeIntake(id: Long) {
        viewModelScope.launch {
            runCatching { bodyStore.removeIntake(id) }
            hcDelete(app.pulse.data.HcKind.WATER) { deleteWater(id) }
        }
    }

    fun setWeight(kg: Double, date: LocalDate = LocalDate.now()) {
        if (kg !in 20.0..400.0) return
        viewModelScope.launch {
            try {
                bodyStore.setWeight(app.pulse.data.WeightEntry(date.toString(), Math.round(kg * 10) / 10.0))
            } catch (_: Exception) {
                error = "Impossibile salvare il peso."
                return@launch
            }
            hcWrite(app.pulse.data.HcKind.WEIGHT, prefs.hcWriteWeight) { writeWeight(date.toString(), Math.round(kg * 10) / 10.0) }
        }
    }

    fun removeWeight(date: String) {
        viewModelScope.launch {
            runCatching { bodyStore.removeWeight(date) }
            hcDelete(app.pulse.data.HcKind.WEIGHT) { deleteWeight(date) }
        }
    }

    fun setWaterGoal(ml: Int) {
        prefs.waterGoalMl = ml.coerceIn(500, 10000)
        settingsRev++
    }

    fun setWeightGoal(kg: Float) {
        prefs.weightGoalKg = if (kg in 20f..400f) kg else 0f
        settingsRev++
    }

    fun addFood(name: String, kcal: Int, protein: Int, carbs: Int, fat: Int) {
        putFood(FoodEntry(System.currentTimeMillis(), name, kcal, protein, carbs, fat, System.currentTimeMillis()))
    }

    private fun putFood(e: FoodEntry) {
        viewModelScope.launch {
            try {
                food = store.add(e)
            } catch (_: Exception) {
                error = "Impossibile salvare il pasto."
                return@launch
            }
            app.pulse.widget.PulseWidgets.updateAll(getApplication<Application>())
            hcWrite(app.pulse.data.HcKind.FOOD, prefs.hcWriteFood) { writeFood(e) }
        }
    }

    fun removeFood(id: Long) {
        viewModelScope.launch {
            try {
                food = store.remove(id)
                app.pulse.widget.PulseWidgets.updateAll(getApplication<Application>())
            } catch (_: Exception) {
                error = "Impossibile eliminare il pasto."
            }
            hcDelete(app.pulse.data.HcKind.FOOD) { deleteFood(id) }
        }
    }

    // ---------- Impostazioni ----------

    fun settingsChanged() {
        settingsRev++
    }

    fun setCalendarAuto(auto: Boolean? = null, keywords: String? = null, exclude: String? = null) {
        auto?.let { prefs.calendarAuto = it }
        keywords?.let { prefs.calendarKeywords = it }
        exclude?.let { prefs.calendarExclude = it }
        settingsRev++
        viewModelScope.launch { runCatching { HealthSyncScheduler.ensureScheduled(appContext) } }
    }

    fun setCalendar(enabled: Boolean) {
        prefs.calendarEnabled = enabled
        settingsRev++
        refresh()
    }

    // ---- Modelli, chiavi e limiti del Coach ----

    /** Sposta un modello su o giù tra quelli dello stesso livello. */
    fun moveModel(id: String, delta: Int) {
        val l = prefs.models.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i < 0) return
        val sameTier = l.indices.filter { l[it].tier == l[i].tier }
        val pos = sameTier.indexOf(i)
        val j = sameTier.getOrNull(pos + delta) ?: return
        val m = l[i]; l[i] = l[j]; l[j] = m
        prefs.models = l
        settingsRev++
    }

    /** Porta un modello in un altro livello, in fondo alla sua lista. */
    fun setModelTier(id: String, tier: Int) {
        val l = prefs.models
        val m = l.firstOrNull { it.id == id } ?: return
        if (m.tier == tier) return
        prefs.models = l.filter { it.id != id } + m.copy(tier = tier)
        settingsRev++
    }

    fun removeModel(id: String) {
        val l = prefs.models.filter { it.id != id }
        if (l.isEmpty()) return
        prefs.models = l
        settingsRev++
    }

    /** Report del mese: si costruisce il PDF e la finestra principale apre la condivisione. */
    var reportBusy by mutableStateOf(false)
        private set
    var reportMessage by mutableStateOf<String?>(null)
    var shareFile by mutableStateOf<android.net.Uri?>(null)

    fun makeMonthlyReport(month: java.time.YearMonth) {
        if (reportBusy) return
        reportBusy = true; reportMessage = "Preparo il report…"
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            reportMessage = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val points = healthHistoryStore.observeDaily(HISTORY_DAYS).first()
                    val food = PulseDatabaseProviderAccess.foods(ctx)
                    val r = MonthlyReport.compute(points, weights, food, healthHistoryStore.allWorkoutItems(), hevy.workouts(), month)
                    if (r.daysWithData == 0 && r.workouts == 0 && r.hevy == null) return@withContext "Non ho dati per ${month.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN)} ${month.year}."
                    val file = ReportPdf.render(ctx, r)
                    shareFile = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
                    null
                }
            }.getOrElse { "Report non riuscito: ${it.message}" }
            reportBusy = false
        }
    }

    /** Backup: i selettori di file stanno nella finestra principale, qui si chiede di aprirli. */
    var backupRequest by mutableStateOf(false)
    var restoreRequest by mutableStateOf(false)
    var pendingRestore by mutableStateOf<android.net.Uri?>(null)

    /** Avviso una tantum: obiettivi già salvati prima della media degli allenamenti e interruttore mai toccato. */
    var adaptiveNotice by mutableStateOf(prefs.setupDone && prefs.baseSessionKcal == 0 && !prefs.adaptiveGoalsTouched && !prefs.adaptiveNoticeSeen)
        private set

    fun dismissAdaptiveNotice() {
        prefs.adaptiveNoticeSeen = true
        adaptiveNotice = false
    }
    var backupBusy by mutableStateOf(false)
        private set
    var backupMessage by mutableStateOf<String?>(null)

    fun exportBackup(uri: android.net.Uri) {
        if (backupBusy) return
        backupBusy = true; backupMessage = "Creo il backup…"
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            backupMessage = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { Backup.export(ctx, it) } ?: error("file non scrivibile")
                }
                "Backup salvato. Contiene tutti i tuoi dati di salute: conservalo in un posto sicuro. Le chiavi API non ci sono."
            }.getOrElse { "Backup non riuscito: ${it.message}" }
            backupBusy = false
        }
    }

    fun restoreBackup(uri: android.net.Uri) {
        if (backupBusy) return
        backupBusy = true; backupMessage = "Ripristino…"
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val problem = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { Backup.import(ctx, it) } ?: "file non leggibile"
                }
            }.getOrElse { "Ripristino non riuscito: ${it.message}" }
            backupBusy = false
            if (problem != null) backupMessage = problem
            else { backupMessage = "Ripristinato. Riapro Pulse…"; kotlinx.coroutines.delay(600); Backup.restart(ctx) }
        }
    }

    /** Dalle impostazioni si apre il cassetto della cronologia nella scheda Coach. */
    var goToChatHistory by mutableStateOf(false)

    var modelCheck by mutableStateOf<List<ModelCheck>?>(null)
        private set
    var modelCheckMessage by mutableStateOf<String?>(null)
        private set
    var modelCheckBusy by mutableStateOf(false)
        private set

    /** Chiede a Google quali modelli la chiave può usare e li confronta con l'elenco del Coach (non consuma richieste). */
    fun checkModels() {
        if (modelCheckBusy) return
        val key = prefs.geminiKey
        if (key.isBlank()) { modelCheckMessage = "Inserisci prima una chiave API."; return }
        modelCheckBusy = true; modelCheckMessage = "Controllo…"
        viewModelScope.launch {
            GeminiClient.listModels(key)
                .onSuccess { offered ->
                    modelCheck = ModelChecker.compare(prefs.models, offered)
                    val bad = modelCheck.orEmpty().count { !it.available }
                    modelCheckMessage = if (bad == 0) "Tutti i modelli dell'elenco sono disponibili." else "$bad modell${if (bad == 1) "o non è" else "i non sono"} più disponibil${if (bad == 1) "e" else "i"} con la tua chiave."
                }
                .onFailure { modelCheckMessage = "Controllo non riuscito: ${it.message}" }
            modelCheckBusy = false
        }
    }

    var limitsImport by mutableStateOf<LimitsImportResult?>(null)
        private set
    var limitsImportMessage by mutableStateOf<String?>(null)
        private set
    var limitsImportBusy by mutableStateOf(false)
        private set

    /** Legge i limiti da uno screenshot della pagina di AI Studio (con un modello che legge le foto) e li propone per la conferma. */
    fun importLimits(uri: android.net.Uri) {
        if (limitsImportBusy) return
        limitsImportBusy = true; limitsImport = null; limitsImportMessage = "Leggo lo screenshot…"
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val b64 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ImageUtil.prepareLarge(ctx, uri) }
            if (b64 == null) { limitsImportMessage = "Non riesco a leggere quell'immagine."; limitsImportBusy = false; return@launch }
            val out = engine.ask("Leggi con precisione le tabelle negli screenshot.", listOf(ChatMessage("user", LimitsImport.PROMPT, images = listOf(b64))), Tier.FAST) { usageRev++ }
            when (out) {
                is CoachOutcome.Failure -> limitsImportMessage = out.message
                is CoachOutcome.Success -> {
                    val r = LimitsImport.parse(out.text, prefs.models)
                    limitsImport = r
                    limitsImportMessage = when {
                        r.changes.isNotEmpty() -> null
                        r.unknown.isNotEmpty() -> "Ho letto dei modelli, ma nessuno è nel tuo elenco: ${r.unknown.take(3).joinToString(", ")}."
                        else -> "Non ho trovato cambiamenti da applicare (limiti già uguali o screenshot non leggibile)."
                    }
                }
            }
            limitsImportBusy = false
        }
    }

    fun applyLimitsImport() {
        limitsImport?.changes?.forEach { setModelLimits(it.modelId, it.new) }
        limitsImport = null
        limitsImportMessage = "Limiti aggiornati."
    }

    fun dismissLimitsImport() { limitsImport = null; limitsImportMessage = null }

    fun addModel(entry: ModelEntry) {
        val l = prefs.models
        if (l.any { it.id == entry.id }) return
        prefs.models = l + entry
        settingsRev++
    }

    fun setModelLimits(id: String, limits: ModelLimits) {
        prefs.models = prefs.models.map { if (it.id == id) it.copy(limits = limits) else it }
        settingsRev++
        usageRev++
    }

    fun resetModelLimits() {
        prefs.models = prefs.models.map { m -> ModelCatalog.byId(m.id)?.let { m.copy(limits = it.limits) } ?: m }
        settingsRev++
        usageRev++
    }

    /** Livello scelto con lo slider: resta quello finché non lo cambi tu. */
    var level by mutableStateOf(prefs.coachLevel)
        private set

    fun chooseLevel(t: Int) {
        level = t.coerceIn(Tier.FAST, Tier.PRO)
        prefs.coachLevel = level
    }

    fun setLevelSuggestion(on: Boolean) {
        prefs.levelSuggestion = on
        settingsRev++
    }

    /** Aggiunge o aggiorna una chiave. Falso se non si riesce a cifrarla su questo dispositivo. */
    fun saveKey(id: String?, name: String, value: String?): Boolean {
        val saved = prefs.saveKey(id, name, value) != null
        if (saved) settingsRev++
        return saved
    }

    fun removeKey(id: String) {
        prefs.removeKey(id)
        usageStore.forgetKey(id)
        settingsRev++
        usageRev++
    }

    fun clearUsage() {
        usageStore.clear()
        usageRev++
    }

    /** Il livello a cui appartiene il modello che ha risposto; null se non è più nell'elenco. */
    fun tierOfModel(id: String?): Int? = prefs.models.firstOrNull { it.id == id }?.tier

    fun changeTheme(mode: String) {
        prefs.themeMode = mode
        themeMode = mode
    }

    fun changeAmoled(on: Boolean) {
        prefs.amoled = on
        amoled = on
    }

    fun changeAccent(key: String) {
        prefs.accentKey = key
        accentKey = key
    }

    fun completeOnboarding(age: Int?, sex: String, heightCm: Int?, weightKg: Float?, goal: String) {
        if (age != null) prefs.age = age
        prefs.sex = sex
        if (heightCm != null) prefs.heightCm = heightCm
        if (weightKg != null) prefs.weightKg = weightKg
        prefs.goal = goal
        prefs.onboardingDone = true
        onboardingDone = true
        settingsRev++
        refresh(force = true)
    }

    // ---------- Chi sei ----------

    fun addWho(cat: String, text: String): Long? {
        val t = text.trim()
        if (t.isEmpty() || !WhoCats.valid(cat)) return null
        val cur = prefs.who
        if (cur.any { it.cat == cat && it.text.equals(t, ignoreCase = true) }) return null
        val id = (cur.maxOfOrNull { it.id } ?: 0L) + 1
        prefs.who = cur + WhoItem(id, cat, t)
        settingsRev++
        return id
    }

    fun updateWho(id: Long, cat: String?, text: String?): WhoItem? {
        val cur = prefs.who
        val old = cur.firstOrNull { it.id == id } ?: return null
        val new = old.copy(cat = cat?.takeIf { WhoCats.valid(it) } ?: old.cat, text = text?.trim()?.takeIf { it.isNotEmpty() } ?: old.text)
        prefs.who = cur.map { if (it.id == id) new else it }
        settingsRev++
        return old
    }

    fun removeWho(id: Long): WhoItem? {
        val cur = prefs.who
        val old = cur.firstOrNull { it.id == id } ?: return null
        prefs.who = cur.filter { it.id != id }
        settingsRev++
        return old
    }

    private fun restoreWho(item: WhoItem) {
        val cur = prefs.who
        prefs.who = if (cur.any { it.id == item.id }) cur.map { if (it.id == item.id) item else it } else (cur + item).sortedBy { it.id }
        settingsRev++
    }

    /** Applica da solo un'azione "auto" del Coach e restituisce l'azione aggiornata (con i dati per annullare), o null se non c'è nulla da fare. */
    private fun applyAuto(raw: CoachAction): CoachAction? {
        val a = raw.copy(fields = raw.fields - "annulla" - "stato")
        if (a.tag != "CHI_SEI") return null
        val cat = WhoCats.resolve(a.fields["categoria"])
        val text = a.fields["testo"]?.trim().orEmpty()
        val id = a.fields["id"]?.toDoubleOrNull()?.toLong()
        fun undo(op: String, item: WhoItem?, newId: Long? = null) = org.json.JSONObject().put("op", op)
            .also { o -> item?.let { o.put("id", it.id).put("cat", it.cat).put("text", it.text) }; newId?.let { o.put("id", it) } }.toString()
        return when (a.fields["azione"]?.lowercase()) {
            "rimuovi" -> {
                val target = id ?: prefs.who.firstOrNull { it.text.equals(text, true) && (cat == null || it.cat == cat) }?.id
                val old = target?.let { removeWho(it) } ?: return null
                a.copy(saved = true, fields = a.fields + mapOf("testo" to old.text, "annulla" to undo("restore", old)))
            }
            "modifica" -> {
                val target = id ?: return null
                val old = updateWho(target, cat, text) ?: return null
                a.copy(saved = true, fields = a.fields + mapOf("annulla" to undo("restore", old)))
            }
            else -> {
                val newId = cat?.let { addWho(it, text) } ?: return null
                a.copy(saved = true, fields = a.fields + mapOf("categoria" to cat, "annulla" to undo("remove", null, newId)))
            }
        }
    }

    fun undoAuto(messageIndex: Int, actionIndex: Int) {
        val msg = chat.getOrNull(messageIndex) ?: return
        val a = msg.actions.getOrNull(actionIndex) ?: return
        undoAutoAction(a)
        val list = msg.actions.toMutableList()
        list[actionIndex] = a.copy(fields = a.fields + mapOf("annulla" to "", "stato" to "annullato"))
        chat[messageIndex] = msg.copy(actions = list)
        persistChat()
    }

    private fun undoAutoAction(a: CoachAction) {
        val json = a.fields["annulla"]?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            val o = org.json.JSONObject(json)
            when (o.getString("op")) {
                "remove" -> removeWho(o.getLong("id"))
                else -> restoreWho(WhoItem(o.getLong("id"), o.getString("cat"), o.getString("text")))
            }
        }
    }

    /** Salva le risposte alle domande iniziali e gli obiettivi (anche corretti a mano). */
    fun applySetup(input: SetupInput, result: SetupResult, bedMin: Int, wakeMin: Int, whoTexts: Map<String, String>, askCoach: Boolean) {
        prefs.age = input.age
        prefs.sex = input.sex
        prefs.heightCm = input.heightCm
        prefs.weightKg = input.weightKg
        prefs.goalDirection = input.direction
        prefs.goal = when (input.direction) { "lose" -> "lose"; "gain" -> "gain"; else -> prefs.goal.takeIf { it == "performance" } ?: "health" }
        prefs.goalPace = input.pace
        prefs.activityLevel = input.activity
        prefs.sessionsPerWeek = input.sessionsPerWeek
        prefs.bedtimeMinute = bedMin
        prefs.changeUsualWake(wakeMin)
        wakeRev++
        prefs.kcalGoal = result.kcal
        prefs.baseSessionKcal = if (result.includesSessions) app.pulse.data.GoalCalc.sessionKcal(input).roundToInt() else 0
        prefs.proteinGoal = result.protein
        prefs.carbsGoal = result.carbs
        prefs.fatGoal = result.fat
        prefs.sleepTargetH = result.sleepH
        prefs.waterGoalMl = result.waterMl
        prefs.weightGoalKg = result.targetKg
        prefs.tdeeReference = result.tdee
        whoTexts.forEach { (cat, text) -> app.pulse.data.WhoCats.split(text).forEach { addWho(cat, it) } }
        setWeight(input.weightKg.toDouble())
        prefs.setupDone = true
        prefs.onboardingDone = true
        setupDone = true
        onboardingDone = true
        settingsRev++
        refresh(force = true)
        if (askCoach && prefs.keyEntries.isNotEmpty()) {
            send(
                "Ho appena impostato i miei obiettivi: ${result.kcal} kcal, proteine ${result.protein} g, carboidrati ${result.carbs} g, grassi ${result.fat} g, " +
                    "sonno ${"%.1f".format(result.sleepH)} h, acqua ${result.waterMl} ml, peso obiettivo ${"%.1f".format(result.targetKg)} kg. Commentali in breve e dimmi se ritoccheresti qualcosa.",
            )
        }
    }

    /** Riapre la guida iniziale (e il profilo) senza cancellare nulla. */
    fun restartOnboarding() {
        onboardingDone = false
    }

    // ---------- Coach AI ----------

    private fun systemPrompt(): String {
        val m = metrics
        val today = foodToday()
        return buildString {
            appendLine("Sei Pulse Coach, un coach di salute e performance. Parla in italiano come una persona che conosce bene l'utente: tono naturale, diretto, mai da modulo.")
            append(CoachStyle.nowBlock(java.time.LocalDateTime.now(), prefs.bedtimeMinute))
            append(CoachStyle.promptBlock(prefs.coachIntensity))
            appendLine("REGOLE DI STILE:")
            appendLine("- Messaggi brevi: una o due frasi, salvo quando l'utente chiede dati, un'analisi o un piano.")
            appendLine("- Non riepilogare i dati dell'utente in ogni risposta e non ripetere numeri che già conosce. Citane uno solo se serve davvero a spiegare un consiglio.")
            appendLine("- Se l'utente saluta o fa una domanda semplice, rispondi in modo semplice. Niente elenchi, titoli o intestazioni; usa il **grassetto** solo per qualche parola chiave.")
            appendLine("- Usa i dati sotto come contesto per ragionare. Non fare diagnosi mediche: per sintomi o dubbi clinici consiglia di sentire un medico.")
            appendLine()
            append(WhoCats.promptBlock(prefs.who))
            appendLine("L'utente può allegare foto o screenshot. Se è un pasto, stima kcal e macro e proponi la card PASTO; se è un'etichetta nutrizionale o un menù, leggi i valori e usa quelli; se è uno screenshot di dati (allenamento, sonno, peso), commentalo. Se la foto è poco chiara o non riesci a leggere qualcosa, dillo invece di inventare. Le foto vecchie non le vedi più: restano solo come nota.")
            appendLine("Quando l'utente dice qualcosa di stabile su di sé (uno sport e quanti allenamenti fa, attrezzatura o luoghi che ha, quando può allenarsi, cosa vuole migliorare, impegni fissi come lavoro o università) salvalo da solo, senza chiedere: aggiungi alla fine del messaggio [[CHI_SEI {\"azione\":\"aggiungi\",\"categoria\":\"sport\",\"testo\":\"Basket, 3 allenamenti a settimana (lun, mer, ven sera)\"}]] (categorie: sport, mezzi, quando, lavoro, impegni; per cambiare o togliere usa \"modifica\" o \"rimuovi\" con l'id della lista). Non salvare cose dette una volta sola o temporanee, né duplicati. L'app avvisa l'utente e gli lascia annullare.")
            appendLine("Obiettivi di partenza: ${prefs.goalDirection.let { when (it) { "lose" -> "perdere peso"; "gain" -> "mettere massa"; else -> "mantenere il peso" } }}, ${prefs.sessionsPerWeek} allenamenti a settimana dichiarati, a letto di solito alle ${QuietHours.format(prefs.bedtimeMinute)} e sveglia: ${prefs.wakeSchedule.summary()}. Gli allenamenti indicati qui e in Chi sei serviranno a organizzare la settimana.")
            appendLine()
            appendLine("AZIONI NELL'APP:")
            appendLine("Puoi fare, inserire e modificare qualunque dato o impostazione che l'utente può toccare nell'app. Per farlo aggiungi alla fine del messaggio, su righe separate, un blocco per ogni azione nel formato [[TAG {json}]]. Ogni blocco diventa una card che l'utente conferma (o corregge) con un tocco: non chiedere conferme a parole e non ripetere i numeri nel testo, di' solo in breve cosa hai fatto o stimato. Valori numerici senza unità. Usa un blocco solo se l'utente ha parlato di quel dato o te lo chiede.")
            appendLine("Formati:")
            appendLine("""- Nuovo pasto o bevanda con calorie: [[PASTO {"nome":"Pasta al pomodoro (120 g)","kcal":420,"proteine":14,"carboidrati":86,"grassi":5}]] (stima tu porzione e macro, scegli la porzione più comune se è incerta e dillo)""")
            appendLine("""- Correggere un pasto di oggi: [[PASTO_MODIFICA {"id":123,"kcal":500}]] (solo i campi da cambiare; l'id è nell'elenco qui sotto)""")
            appendLine("""- Eliminare un pasto di oggi: [[PASTO_ELIMINA {"id":123,"nome":"Pasta al pomodoro"}]]""")
            appendLine("""- Orario di sveglia (non suona nulla: serve a calcolare quando andare a letto, e vale anche se il calendario ha impegni prima): [[SVEGLIA {"quando":"domani","ora":"06:30"}]]. "quando": "domani" (solo la prossima mattina), giorni separati da virgola ("lun,mar"), "feriali", "weekend" o "tutti". "ora": "HH:MM", "salta" (con domani: quella mattina nessun orario; con i giorni: li toglie) oppure "normale" (con domani: torna la programmazione). Programmazione attuale: ${wakeSchedule.summary()}""" + wakeSchedule.overrideDate?.takeIf { it == nextWakeDate() }?.let { "; il $it: ${wakeSchedule.overrideMin?.let { m -> SleepPlanner.fmt(m) } ?: "saltata"}" }.orEmpty() + ".")
            appendLine("""- Acqua: [[ACQUA {"ml":500}]]""")
            appendLine("""- Caffeina: [[CAFFEINA {"nome":"Espresso","mg":80}]] (circa 80 mg un espresso, 40 un tè, 80 un energy drink)""")
            appendLine("""- Peso di oggi: [[PESO {"kg":72.4}]]""")
            appendLine("""- Giornata di diario: [[DIARIO_GIORNATA {"data":"2026-12-14","stato":"completa"}]] (stato: completa, incompleta oppure automatica). Un giorno incompleto non conta per il fabbisogno osservato; non contare mai zero calorie per un giorno non scritto.""")
            appendLine("""- Obiettivi (solo quelli da cambiare): [[OBIETTIVI {"kcal":2200,"proteine":150,"carboidrati":250,"grassi":70,"sonno_ore":8,"acqua_ml":2500,"caffeina_max_mg":400,"peso_kg":70,"carico_max_aumento_pct":50}]]""")
            appendLine("""- Profilo: [[PROFILO {"eta":30,"fc_max":190}]]""")
            appendLine("""Monitor della salute in Oggi (riquadri e ordine): [[MONITOR_RIQUADRI {"riquadri":"HRV, FC a riposo, Sonno"}]] (nomi tra Respirazione, FC a riposo, HRV, SpO2, Temperatura, Sonno nell'ordine voluto; "tutti" o "nessuno"). Respirazione, SpO2 e temperatura mostrano «Nessun dato» finché il dispositivo non li dà. HRV e FC a riposo restano comunque visibili in Oggi, anche se tolti dai riquadri.""")
            appendLine("""- Notifiche di voto (solo i campi da cambiare): [[NOTIFICHE {"riepilogo":"si","allenamenti":"si","mattina":"si","ora_mattina":"08:00","dolore_muscolare":"si","diario":"si","ora_diario":"20:00","verifica":"si","ore_verifica":2,"silenzio_da":"23:00","silenzio_a":"07:00","sprono":"si"}]]""")
            appendLine("""- Modelli del Coach, divisi in tre livelli (Veloce, Normale, Pro): lo slider vicino alla chat sceglie il livello, il livello resta quello scelto finché non lo cambi. Cambiare livello dello slider, suggerimento prima dell'invio e ordine di priorità (id): [[MODELLI {"selettore":"normale","suggerimento":"si","ordine":"id1,id2,id3"}]]; limiti di un modello, o spostarlo di livello: [[LIMITI_MODELLO {"modello":"id","livello":"veloce","minuto":5,"token":250000,"giorno":20}]]. Modelli attuali: ${prefs.models.joinToString(", ") { "${it.id} [${Tier.name(it.tier)}] (${it.limits.rpm}/min, ${it.limits.rpd}/giorno)" }}. Storico da Health Connect: importa gli ultimi N giorni (30, 60, 90, 180, 365, 730, 1825) o tutto: [[STORICO {"giorni":"365"}]] oppure [[STORICO {"giorni":"tutto"}]]. Conversazione: nuova chat [[CHAT {"azione":"nuova"}]] o rinomina quella attuale [[CHAT {"azione":"rinomina","titolo":"..."}]]. Le chiavi API non si possono cambiare dal coach.""")
            appendLine("""- Aspetto: [[TEMA {"modo":"scuro","amoled":"si","colore":"indigo"}]] (modo: auto, chiaro o scuro; colori: blue, indigo, violet, pink, orange, amber, emerald, teal)""")
            appendLine("""- Allenamenti doppi (stessa uscita registrata da due app): [[ALLENAMENTO_DOPPIONE {"tieni":"id","scarta":"id"}]] (l'altro viene solo nascosto e si ripristina dalla scheda Sport)""")
            appendLine("""- Se l'utente dice di essersi allenato in una fascia oraria (o la vedi nel calendario) scrivi alla fine del messaggio [[LEGGI_FASCIA {"data":"2026-12-05","da":"18:30","a":"20:00"}]] (massimo ${app.pulse.data.WorkoutSlot.MAX_HOURS} ore): l'app legge battito e calorie di quella fascia e ti richiama; poi racconta com'è andato e proponi REGISTRA_ALLENAMENTO con quegli orari, senza parlare di questo passaggio.""")
            appendLine("""- Registrare un allenamento fatto (lo scrive su Health Connect, l'utente conferma): [[REGISTRA_ALLENAMENTO {"titolo":"Basket","tipo":"basket","data":"2026-12-05","ora":"18:30","minuti":90}]] (tipo: basket, corsa, camminata, ciclismo, pesi, calcio, tennis, pallavolo, nuoto, yoga, hiit). Rinominare o eliminare SOLO gli allenamenti scritti da Pulse (nell'elenco hanno l'origine ${appContext.packageName}): [[ALLENAMENTO_RINOMINA {"id":"id","titolo":"Nuovo nome"}]], [[ALLENAMENTO_ELIMINA {"id":"id","titolo":"nome"}]]. Peso, acqua e pasti si scrivono su Health Connect se l'utente ha attivato l'interruttore in Impostazioni → Dati; per copiare anche quelli già salvati usa [[COPIA_STORICO_HC {}]] (card di conferma).""")
            appendLine("""- Voto 1-5 a un allenamento (1 molto facile, 5 sforzo massimo): [[VALUTAZIONE_ALLENAMENTO {"id":"2026-12-05T10:00:00Z","voto":4,"nota":"gambe pesanti"}]] (l'id è nell'elenco degli allenamenti)""")
            appendLine("""- Voto 1-5 su come si sente stamattina: [[VALUTAZIONE_MATTINA {"voto":3,"nota":"dormito male"}]]""")
            appendLine(
                if (prefs.googleHealthOn) """- Google Health collegato (brevi risvegli e tempo per addormentarsi, non ancora nel punteggio): [[GOOGLE_HEALTH {"azione":"aggiorna"}]] oppure "scollega"."""
                else "- Google Health non collegato: si collega solo dall'utente in Impostazioni → Collegamenti.",
            )
            metrics?.sleep?.let { s -> app.pulse.data.GoogleSleep.forNight(googleSleep, s.start, s.end) }?.let { g ->
                appendLine("- Google Health, stanotte: brevi risvegli ${g.shortAwakenings?.let { "$it (${g.shortAwakeningMin} min)" } ?: "n/d"}, per addormentarsi ${g.minutesToFallAsleep?.let { "$it min" } ?: "n/d"}")
            }
            metrics?.sleep?.takeIf { prefs.googleScoreField }?.let { s ->
                val date = s.end.atZone(ZoneId.systemDefault()).toLocalDate()
                val noted = scoreNotes.firstOrNull { it.date == date }?.google
                appendLine("- Punteggio di Google Health per la notte del $date: ${noted ?: "non annotato"}. Solo se l'utente ti dice il numero, proponi [[PUNTEGGIO_GOOGLE {\"punti\":\"<numero>\"}]] (serve al confronto, non cambia i punteggi).")
            }
            sleepDoubts().takeIf { it.isNotEmpty() }?.let { list ->
                appendLine("""- Pause di sonno in dubbio (solo se l'utente ti dice cos'era, e lui conferma): ${list.joinToString("; ") { "id=${it.key} (${sleepDoubtText(it)})" }}. Risposta: [[SONNO_PAUSA {"id":"${list.first().key}","risposta":"veglia"}]] oppure "separati".""")
            }
            feedbackVisible.takeIf { it.isNotEmpty() }?.let { list ->
                appendLine("""- Pagina Feedback, domande aperte adesso (rispondere con i voti qui sopra le chiude): ${list.joinToString("; ") { "${it.id} (${it.kind.lowercase()})" }}. Per saltarne una: [[FEEDBACK_SALTA {"id":"${list.first().id}"}]]; per rispondere a nome dell'utente (solo se te l'ha detto lui, e lui conferma): [[FEEDBACK_RISPOSTA {"id":"${list.first().id}","voto":3}]] (voto 1-5; per le domande sul dolore muscolare 0-5)""")
            }
            appendLine("""- Calibrazione: «Usa la calibrazione per categoria» (pesi, cardio, altri sport, recupero; correzioni piccole, solo da 5 voti effettivi) si accende o spegne con [[CALIBRAZIONE_CATEGORIE {"attiva":"si"}]]; per far smettere di contare i voti di una categoria: [[CALIBRAZIONE_AZZERA {"categoria":"PESI"}]] (PESI, CARDIO, ALTRO, RECUPERO). Ogni modifica passa dalla conferma dell'utente.""")
            appendLine("I voti servono a calibrare sforzo e recupero sulla persona: se l'utente racconta come si sente o com'è andato un allenamento, puoi proporre il voto.")
            appendLine("Non puoi toccare la chiave API di Gemini né altre cose che l'utente non può modificare.")
            appendLine()
            insights().let { r ->
                appendLine("INSIGHT (calcolati dall'app sui dati dell'utente; puoi commentarli, non inventarne altri):")
                r.week.forEach { appendLine("- Settimana, ${it.label}: ${it.value}" + (it.delta?.let { d -> " ($d rispetto alla precedente)" } ?: "")) }
                r.insights.forEach { appendLine("- ${it.title}: ${it.text}") }
                appendLine()
            }
            if (hevyWorkouts.isNotEmpty()) {
                appendLine("ALLENAMENTI CON I PESI (da Hevy, ultimi ${minOf(6, hevyWorkouts.size)}):")
                val zone = ZoneId.systemDefault()
                hevyWorkouts.take(6).forEach { w ->
                    val ex = w.exercises.joinToString("; ") { e ->
                        e.title + " " + e.sets.filter { it.counts }.joinToString(",") { s -> Hevy.describe(s) }
                    }
                    appendLine("- ${java.time.Instant.ofEpochMilli(w.startMs).atZone(zone).toLocalDate()} ${w.title}: volume ${Hevy.fmtKg(w.volumeKg)} kg, ${w.workingSets} serie. $ex")
                }
                val today = java.time.LocalDate.now()
                val wk = HevyStats.muscleSets(hevyWorkouts, hevyTemplates, today.minusDays(6), today)
                if (wk.isNotEmpty()) appendLine("Serie per muscolo negli ultimi 7 giorni (secondari a metà): " + wk.entries.sortedByDescending { it.value }.joinToString(", ") { Hevy.muscleName(it.key) + " " + Hevy.fmtKg(it.value) })
                val top = HevyStats.histories(hevyWorkouts).take(8).mapNotNull { h -> h.bestE1rm?.let { h.title + " " + Hevy.fmtKg(Math.round(it.value * 2) / 2.0) + " kg" } }
                if (top.isNotEmpty()) appendLine("1RM stimati migliori degli esercizi usati di recente: " + top.joinToString("; "))
                appendLine("Per sincronizzare subito Hevy usa [[HEVY_SINCRONIZZA {}]] (card di conferma).")
                val names = HevyStats.histories(hevyWorkouts).take(30).joinToString("; ") { it.title }
                val catalog = HevyRoutine.catalog(hevyTemplates.values) { Hevy.muscleName(it) }
                if (catalog.isNotBlank()) appendLine("ESERCIZI DI HEVY (nomi esatti, per muscolo principale; per una routine copia il nome identico da questo elenco, senza tradurlo):\n$catalog")
                appendLine("Scheda del giorno: puoi creare una routine in Hevy con [[ROUTINE_HEVY {\"titolo\":\"Gambe e glutei\",\"esercizi\":\"Squat 4x8 @ 60 kg; Stacco rumeno 3x10 @ 50 kg; Leg press 3x12\"}]] (formato \"Nome serie×ripetizioni @ kg\", separati da punto e virgola; le serie e i pesi sono facoltativi: se non sei sicuro scrivi solo il nome e l'utente decide in Hevy; usa i nomi esatti di Hevy, ad esempio questi usati di recente: $names). Scegli i muscoli pronti dalla sezione CORPO e proponi 4-6 esercizi con pesi ragionevoli dai massimali.")
                appendLine()
            }
            run {
                val (br, pend) = bodyData(metrics?.workouts.orEmpty(), withHealth = coachSeesHealth)
                appendLine("CORPO (recupero muscolare stimato dall'app):")
                if (br.ready.isNotEmpty()) appendLine("- Pronti e sotto le 10 serie settimanali: " + br.ready.take(6).joinToString(", ") { Hevy.muscleName(it.muscle) + " (" + Hevy.fmtKg(it.weeklySets) + " serie)" })
                if (coachSeesHealth && br.blocked.isNotEmpty()) appendLine("- Zone bloccate da un infortunio (non proporre di allenarle): " + br.blocked.joinToString(", ") { Hevy.muscleName(it.muscle) + " (" + it.injuries.joinToString("/") + ")" })
                if (br.resting.isNotEmpty()) appendLine("- Ancora in recupero: " + br.resting.take(6).joinToString(", ") { Hevy.muscleName(it.muscle) })
                pend.forEach { appendLine("- Allenamento senza muscoli noti: \"${it.title}\" (id ${it.id}): chiedi all'utente quali muscoli ha affaticato e proponi [[MUSCOLI_ALLENAMENTO {\"id\":\"${it.id}\",\"gruppi\":\"Gambe, Spalle\"}]] (gruppi: ${MuscleRecovery.groups.keys.joinToString(", ")}).") }
                appendLine()
            }
            sleepPlan()?.let { p -> appendLine("SONNO: " + (if (p.standardOnly) "nessuna notte registrata negli ultimi 7 giorni, piano standard senza compensazione; " else "debito ${SleepPlanner.debtText(p.debtMin)} negli ultimi ${p.nights} giorni con dati; ") + "stanotte a letto entro le ${SleepPlanner.fmt(p.bedtimeMin)} (sveglia ${SleepPlanner.fmt(p.wakeMin)}, ${p.wakeReason})."); appendLine() }
            appendLine("ALLENAMENTI DAL CALENDARIO: Pulse registra da solo gli eventi del calendario con una parola chiave nel titolo (palestra, basket, corsa…) quando finiscono e avvisa con Annulla. Per accendere/spegnere o cambiare le parole: [[CALENDARIO_ALLENAMENTI {\"auto\":\"si\",\"parole\":\"palestra, basket, corsa\"}]]. Gli eventi con una parola da non registrare nel titolo (oggi: \"${prefs.calendarExclude}\") non si registrano mai: per cambiarle usa \"escludi\" (vuoto = nessuna). La pagina Calendario si apre dall'icona in alto a sinistra.")
            if (!coachSeesHealth) {
                appendLine("MALANNI: l'utente ha scelto di non condividere con te i dati di salute. Non chiederli e non farne ipotesi.")
            } else {
                illnessAlertToday()?.let { appendLine("SEGNALI FUORI NORMA: " + app.pulse.data.IllnessAlert.text(it) + " Non è una diagnosi e non dare percentuali. Se l'utente ti dice che sta male, proponi di registrarlo con MALANNO_AGGIUNGI (tipo malessere), mai senza la sua conferma.") }
                if (LocalDate.now() in sickDays) appendLine("GIORNI DI MALESSERE: non chiedere come si sente né voti di sforzo o sonno; quelli dati adesso restano salvati ma non entrano nella calibrazione né nella norma personale (fino a ${SickDays.AFTER_HEALED} giorni dopo la chiusura del malanno).")
                val openIssues = healthIssues.filter { it.status != app.pulse.data.IssueStatus.CLOSED }
                val today = LocalDate.now()
                when (sickDays.phase(today)) {
                    app.pulse.data.SickPhase.ILL -> appendLine("MALESSERE IN CORSO: Recupero, sonno e gli altri numeri non dicono che l'utente sta bene, anche se sono alti. A qualsiasi livello di durezza non proporre allenamenti, obiettivi di sforzo né aumenti di carico: consiglia riposo e, se peggiora, un medico.")
                    app.pulse.data.SickPhase.RECOVERING -> appendLine("GUARITO DA POCO da un malessere: a qualsiasi livello di durezza proponi solo sessioni leggere e una ripresa graduale, anche se il Recupero è alto.")
                    null -> {}
                }
                app.pulse.data.HealthRules.recentIllness(healthIssues, today).takeIf { it.isNotEmpty() }?.let { old ->
                    appendLine("MALESSERI CHIUSI negli ultimi 14 giorni (tienine conto quando proponi allenamenti e quando leggi i numeri di quei giorni): " + old.joinToString("; ") { it.title + " dal " + it.startDate + " al " + it.closedDate } + ".")
                }
                if (openIssues.isEmpty()) appendLine("MALANNI dell'utente (scheda Salute → Malanni): nessuno attivo.")
                else {
                    appendLine("MALANNI dell'utente (scheda Salute → Malanni), attivi:")
                    openIssues.forEach { h ->
                        val day = app.pulse.data.HealthRules.dayNumber(h, today)
                        val left = app.pulse.data.HealthRules.daysLeft(h, today)
                        val logs = kotlinx.coroutines.runBlocking { healthRepo.logsOf(h.id) }.sortedByDescending { it.date }.take(3)
                        appendLine(
                            "  * " + h.title + " (" + h.type + ", gravità " + h.severity + "/5, giorno " + day + " di " + h.plannedDays +
                                (if (left <= 0) ", periodo finito" else ", restano " + left + " giorni") +
                                (if (h.zones.isNotBlank()) ", zone " + h.zoneList().joinToString("/") { z -> app.pulse.data.Hevy.muscleName(z) } else "") +
                                (if (h.type == app.pulse.data.IssueType.INJURY && h.side != app.pulse.data.BodySide.BOTH) ", lato " + h.side else "") +
                                (h.coachEstimateDays?.let { ", stima del coach " + it + " giorni" } ?: "") +
                                (if (h.notes.isNotBlank()) ", note: " + h.notes else "") +
                                (if (logs.isNotEmpty()) ", diario dolore: " + logs.joinToString("; ") { l -> l.date + " " + l.pain + "/5" + (if (l.note.isNotBlank()) " " + l.note else "") } else "") + ")",
                        )
                    }
                    appendLine("Regole: rispetta gli infortuni quando consigli allenamenti (evita di caricare le zone coinvolte). Niente diagnosi; per sintomi seri o che peggiorano suggerisci il medico. La stima della durata e le proposte di allungare il periodo solo se l'utente le chiede. Non chiudere mai un malanno senza la sua conferma.")
                }
            }
            if (coachSeesHealth) {
                app.pulse.data.DomsInfo.recent(domsAnswers, System.currentTimeMillis()).takeIf { it.isNotEmpty() }?.let { r ->
                    appendLine("DOLORE MUSCOLARE segnalato dall'utente negli ultimi 7 giorni (0-5; dopo 5 episodi su un muscolo corregge di poco i suoi tempi di recupero stimati): " + r.joinToString(", ") { Hevy.muscleName(it.muscle) + " " + it.soreness + "/5" } + ". Tienine conto prima di consigliare una seduta, senza diagnosi.")
                }
                val favs = recoveryFavourites()
                appendLine("RECUPERO: tipi disponibili: " + recoveryTypes().joinToString(", ") + ". Preferiti dell'utente: " + (if (favs.isEmpty()) "nessuno" else favs.joinToString(", ")) + ". Consiglia solo i preferiti; se non ce ne sono, chiedi quali preferisce prima di proporne.")
                val zoneFmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                recoverySessions.take(5).takeIf { it.isNotEmpty() }?.let { rs ->
                    appendLine("Ultime sessioni di recupero (con id):")
                    rs.forEach { r -> appendLine("  * id=" + r.id + ": " + r.type + ", " + r.durationMin + " min, " + java.time.Instant.ofEpochMilli(r.startMs).atZone(java.time.ZoneId.systemDefault()).format(zoneFmt) + (if (r.zones.isNotBlank()) ", zone " + r.zones.split(',').joinToString("/") { z -> app.pulse.data.Hevy.muscleName(z) } else "") + ", fonte " + r.source) }
                }
            }
            appendLine("""Recupero: registra una sessione con [[RECUPERO_AGGIUNGI {"tipo":"Stretching","minuti":15,"data":"2026-12-12","ora":"20:30","zone":"quadricipiti, polpacci","note":""}]] (data e ora facoltative; zone facoltative, vuote = tutto il corpo). RECUPERO_MODIFICA {"id":123,"minuti":20} (solo i campi da cambiare), RECUPERO_ELIMINA {"id":123}. Sessione guidata con timer: [[RECUPERO_GUIDATO {"tipo":"Foam roller","passi":"Polpaccio sinistro 60; Polpaccio destro 60; Quadricipiti 2 min"}]] (passi separati da ';', durata in secondi o "2 min", da 10 s a 30 min, al massimo 20; in alternativa "minuti" per un solo passo). Usa solo i preferiti e le zone che non sono bloccate; non promettere effetti sul recupero muscolare. Preferiti: [[RECUPERI_PREFERITI {"tipi":"Stretching, Yoga / Mobilità"}]] (sostituisce l'elenco). Stretching, yoga e pilates letti da Health Connect finiscono qui e non tra gli allenamenti.""")
            appendLine("""Malanni: aggiungi [[MALANNO_AGGIUNGI {"tipo":"infortunio","titolo":"Ginocchio dx","zone":"quadricipiti, polpacci","lato":"destro","gravita":3,"giorni":10,"inizio":"2026-12-10","note":""}]] (tipo: infortunio, malessere, altro; lato solo per infortuni; la durata la decide l'utente: chiedigliela, non stimarla se non te lo chiede). Altre azioni, con "malanno" = titolo: MALANNO_MODIFICA (solo i campi da cambiare), MALANNO_ELIMINA, MALANNO_CHIUDI {"malanno":"Influenza","data":"2026-12-20"} (solo se l'utente dice che è guarito; "data" è il giorno in cui è guarito, anche passato: omettila per oggi; su un malanno già concluso corregge la data), MALANNO_RIAPRI {"malanno":"Ginocchio dx","giorni":7}, MALANNO_ESTENDI {"malanno":"Ginocchio dx","giorni":3}. Diario del dolore: [[DOLORE_AGGIUNGI {"malanno":"Ginocchio dx","dolore":2,"nota":"meglio","data":"2026-12-12"}]], DOLORE_MODIFICA e DOLORE_ELIMINA (malanno + data). Zone ammesse: ${app.pulse.ui.BodyShapes.zoneIds.joinToString(", ") { app.pulse.data.Hevy.muscleName(it).lowercase() }}. Per aprire la scheda: [[APRI_SALUTE {"sezione":"malanni"}]] (sonno, malanni, recupero). Stima su richiesta: [[MALANNO_STIMA {"malanno":"Ginocchio dx","giorni":10}]] (salva solo la tua stima accanto alla durata dell'utente), poi l'utente sceglie con MALANNO_DURATA {"malanno":"Ginocchio dx","scelta":"stima"} oppure "scarta". Privacy: se l'utente vuole che tu non veda i dati di salute usa [[PRIVACY_SALUTE {"condividi":"no"}]] (o "si"). Un malanno non si chiude mai senza la conferma dell'utente.""")
            appendLine("""PAGINA CALENDARIO: dall'icona in alto a sinistra l'utente vede il mese con gli allenamenti (pallini per tipo, colore per sforzo, elenco del giorno, allenamenti pianificati) e quanti ne ha fatto per tipo in un periodo. Per aprirla tu: [[APRI_CALENDARIO {"mese":"2026-12"}]] oppure {"giorno":"2026-12-08"}.""")
            appendLine("""STORICO ALLENAMENTI: nella pagina Sport, «Apri lo storico»: per settimana, mese o anno, con filtro palestra o altri sport. Per aprirlo tu: [[APRI_STORICO {"periodo":"mese","data":"2026-11","filtro":"palestra"}]] (tutti i campi sono facoltativi).""")
            appendLine("""STORICO DEL SONNO: in Salute, Sonno, «Tutto lo storico»: per settimana, mese o anno, con le notti buone (punteggio da 80), discrete e scarse (sotto 65) e il confronto col periodo prima. Per aprirlo tu: [[APRI_STORICO_SONNO {"periodo":"mese","data":"2026-11"}]] (tutti i campi sono facoltativi).""")
            appendLine("TIPI DI ALLENAMENTO dell'utente (per statistiche e calendario): " + (if (workoutKinds.isEmpty()) "nessuno ancora" else workoutKinds.joinToString("; ") { it.label }) + ". Crea o togli un tipo: [[TIPO_ALLENAMENTO {\"nome\":\"Dr2\",\"sport\":\"Basket\",\"parole\":\"dr2, serie d\",\"colore\":\"blu\"}]] (azione \"elimina\" per toglierlo). Assegna un tipo agli allenamenti di un giorno: [[ASSEGNA_TIPO {\"tipo\":\"Dr2\",\"data\":\"2026-12-08\",\"titolo\":\"basket\"}]] (titolo facoltativo).")
            appendLine("REPORT MENSILE: crea un PDF da condividere con trend, record e confronti col mese prima: [[REPORT_MESE {\"mese\":\"scorso\"}]] oppure \"corrente\".")
            appendLine("BACKUP: puoi esportare tutti i dati in un file o ripristinarli da uno con [[BACKUP {\"azione\":\"esporta\"}]] o [[BACKUP {\"azione\":\"ripristina\"}]] (la scelta del file e la conferma finale le fa l'utente; le chiavi API non sono incluse).")
            modelCheck?.let { c -> appendLine("ULTIMA VERIFICA DEI MODELLI: " + c.joinToString(", ") { it.label + if (it.available) " ok" else " NON disponibile" }); appendLine() }
            appendLine("DATI DI OGGI:")
            if (m == null) {
                appendLine("- Dati di salute non disponibili.")
            } else {
                val waiting = if (m.recovery == null) healthyNormWaiting(LocalDate.now())?.let { "non calcolato. ${it.text}: non stimarlo" } else null
                appendLine("- Recupero: ${m.recovery?.let { "$it/100 (${Scores.recoveryLabel(it)})" } ?: waiting ?: "n/d"}")
                appendLine("- Sforzo: ${"%.1f".format(m.strain)}/21")
                m.sleep?.let {
                    appendLine("- Sonno: ${it.asleepMin / 60}h ${it.asleepMin % 60}m, punteggio ${it.score}/100, profondo ${it.deepMin} min, REM ${it.remMin} min")
                } ?: appendLine("- Sonno: n/d")
                appendLine("- HRV: ${m.hrv?.let { "%.0f ms".format(it) } ?: "n/d"} (media 14 giorni: ${m.hrvBase?.let { "%.0f ms".format(it) } ?: "n/d"})")
                appendLine("- FC a riposo: ${m.rhr?.let { "%.0f bpm".format(it) } ?: "n/d"} (media 14 giorni: ${m.rhrBase?.let { "%.0f bpm".format(it) } ?: "n/d"})")
                appendLine("- Passi: ${m.steps}, calorie attive: ${m.activeKcal} kcal")
                trainingLoad()?.let { l ->
                    appendLine("- Carico di allenamento (somma sforzi, finestre di 7 giorni, dalla più vecchia): ${l.weeks.joinToString(" → ") { "%.0f".format(it.load) }}; ultima settimana ${l.current.sessions} sessioni, ${l.current.minutes} min" +
                        (l.ratio?.let { ", ${"%.0f".format((it - 1) * 100)}% rispetto alla media delle 3 precedenti" } ?: "") +
                        (if (l.warning) " — SOPRA la soglia di avviso (${prefs.loadWarnPct}%)" else "") + ". Soglia avviso: ${if (prefs.loadWarnPct == 0) "disattivata" else "${prefs.loadWarnPct}%"}.")
                }
                if (m.workouts.isNotEmpty()) {
                    appendLine("- Ultimi allenamenti:")
                    m.workouts.take(5).forEach {
                        appendLine("  * ${it.title}, sforzo ${"%.1f".format(it.strain)}, FC media ${it.avgHr ?: "n/d"}")
                    }
                }
            }
            if (today.isNotEmpty()) {
                appendLine("- Pasti di oggi (con id per modificarli):")
                today.forEach { appendLine("  * id=${it.id}: ${it.name}, ${it.kcal} kcal, P ${it.protein} C ${it.carbs} G ${it.fat}") }
            }
            appendLine("- Acqua oggi: ${waterToday()} ml (obiettivo ${prefs.waterGoalMl}); caffeina: ${caffeineToday()} mg (massimo ${prefs.caffeineLimitMg})")
            latestWeight()?.let { appendLine("- Ultimo peso: ${it.kg} kg (${it.date})" + if (prefs.weightGoalKg > 0f) ", obiettivo ${prefs.weightGoalKg} kg" else "") }
            duplicateCandidates().takeIf { it.isNotEmpty() }?.let { pairs ->
                appendLine("- Possibili allenamenti doppi (stessa uscita da due fonti), da proporre con una card: " + pairs.joinToString("; ") { (a, b) ->
                    "id=${a.id} (${a.title}, ${app.pulse.data.WorkoutDuplicates.sourceName(a.source)}) e id=${b.id} (${b.title}, ${app.pulse.data.WorkoutDuplicates.sourceName(b.source)})"
                })
            }
            metrics?.workouts?.filter { it.id !in prefs.hiddenWorkouts }?.take(5)?.takeIf { it.isNotEmpty() }?.let { ws ->
                appendLine("- Allenamenti recenti (con id per valutarli):")
                ws.forEach { w ->
                    appendLine("  * id=${w.id}: ${w.title}, sforzo ${"%.1f".format(w.strain)}" + (workoutRating(w.id)?.let { ", voto ${it.rating}/5" } ?: ", senza voto") +
                        (if (coachSeesHealth) injuriesDuring(w).takeIf { it.isNotEmpty() }?.let { ", durante: " + it.joinToString("/") { h -> h.title } } ?: "" else ""))
                }
            }
            if (!usesCalibrationV2) appendLine("- Calibrazione personale spenta: sforzo e recupero sono mostrati con la scala standard (grezzi).")
            if (usesCalibrationV2) calibrationV2.let { v ->
                appendLine("- Calibrazione per categoria attiva: " + v.strain.values.joinToString("; ") { e -> app.pulse.data.CalibrationCategory.label(e.category) + " " + (if (e.active) "×${"%.2f".format(e.applied)}" else "standard (${e.sampleCount} voti)") } + "; recupero ${v.recoveryShift}.")
            }
            tdeeProposal()?.let { p ->
                appendLine("- Proposta sul fabbisogno: osservato ${p.observed} kcal, riferimento ${p.reference}; puoi proporre una card [[TDEE_AGGIORNA {}]] che cambia obiettivo e riferimento di ${"%+d".format(p.step)} kcal (solo con la conferma dell'utente).")
            }
            tdeeEstimate().let { t ->
                appendLine("- Peso e diario (ultimi 28 giorni): " + (t.weightTrend.kgPerWeek?.let { "tendenza ${"%.2f".format(java.util.Locale.ITALY, it)} kg a settimana su ${t.weightTrend.weighIns} pesate" } ?: "pesate non ancora sufficienti (${t.weightTrend.weighIns}/${app.pulse.data.NutritionTrend.MIN_WEIGH_INS})") + "; " + t.message(prefs.kcalGoal))
            }
            val dg = dayGoals()
            appendLine("- Obiettivi: sonno ${prefs.sleepTargetH} h, proteine ${prefs.proteinGoal} g, carboidrati ${prefs.carbsGoal} g, grassi ${prefs.fatGoal} g (di base; gli obiettivi di cibo salgono nei giorni di allenamento, opzione ${if (prefs.adaptiveGoals) "attiva" else "spenta"})")
            if (dg.note != null) appendLine("- Obiettivi di oggi: ${dg.kcal} kcal, proteine ${dg.protein} g, carboidrati ${dg.carbs} g, grassi ${dg.fat} g. ${dg.note}")
            appendLine("- Alimentazione oggi: ${today.sumOf { it.kcal }} kcal (obiettivo ${dg.kcal}), proteine ${today.sumOf { it.protein }} g, carboidrati ${today.sumOf { it.carbs }} g, grassi ${today.sumOf { it.fat }} g")
            if (prefs.calendarEnabled && calendarNames.isNotEmpty()) {
                appendLine()
                appendLine("CALENDARIO (impegni dei prossimi 7 giorni nei calendari letti; calendari sul telefono: $calendarNames):")
                appendLine(agendaText.ifBlank { "- nessun impegno" })
                appendLine("""Per vedere altri giorni scrivi alla fine del messaggio [[LEGGI_CALENDARIO {"da":"2026-12-20","a":"2026-12-31"}]] (date AAAA-MM-GG, al massimo ${app.pulse.data.CalendarAgenda.MAX_DAYS} giorni): l'app legge il periodo e ti richiama, poi rispondi all'utente senza parlare di questo passaggio.""")
                val writeCal = kotlinx.coroutines.runBlocking { deviceCalendars() }.firstOrNull { it.id == prefs.calendarWriteId }
                appendLine("Calendario dove puoi scrivere: ${writeCal?.name ?: "non scelto (se l'utente vuole eventi nel calendario, proponi la scelta con CALENDARIO_SCRITTURA e non proporre eventi)"}.")
                appendLine("FORMATI DI ALLENAMENTO dell'utente (se nel discorso compare una delle parole, usa quel formato):")
                appendLine(app.pulse.data.WorkoutFormats.promptBlock(workoutFormats))
                appendLine("""Un allenamento nel calendario si propone SEMPRE con una card, una sola per settimana: [[PIANO_SETTIMANA {"eventi":"2026-12-10 18:00 90 Basket | 2026-12-12 07:30 60 Corsa"}]] (AAAA-MM-GG HH:MM durata-in-minuti nome del formato o titolo; separati da |). Organizza la settimana con gli allenamenti fissi e gli obiettivi di "Chi sei", evita le sovrapposizioni con l'agenda, rispetta recupero e sforzo, non duplicare ciò che c'è già.""")
                appendLine("""Gli eventi con "[evento di Pulse, id N]" li puoi spostare o eliminare, sempre con una card: [[EVENTO_MODIFICA {"id":N,"data":"2026-12-11","ora":"19:00","minuti":60,"titolo":"Basket"}]] (solo i campi da cambiare), [[EVENTO_ELIMINA {"id":N,"titolo":"Basket"}]]. Gli altri eventi non li tocchi.""")
                appendLine("""Formati: [[FORMATO_ALLENAMENTO {"nome":"Basket","parole":"basket, partita","minuti":90,"promemoria":30,"colore":"arancione"}]] (azione "elimina" per toglierlo; colori: ${app.pulse.data.WorkoutFormats.palette.joinToString(", ") { it.first }}, oppure "nessuno"). Scelta del calendario: [[CALENDARIO_SCRITTURA {"scrivi":"Personale"}]].""")
                appendLine("""Per cambiare quali calendari leggi: [[CALENDARI {"leggi":"Personale, Lavoro"}]] (nomi, oppure "tutti").""")
                appendLine("""Per scegliere i calendari mostrati nei widget della schermata Home: [[CALENDARI_WIDGET {"mostra":"Personale"}]] (nomi, "tutti" oppure "nessuno"); sono indipendenti da quelli che leggi tu.""")
            }
        }
    }

    fun send(text: String) {
        val t = text.trim()
        if ((t.isEmpty() && pending.isEmpty()) || sending) return
        editingIndex?.let { truncateFrom(it) }
        editingIndex = null
        val photos = pending.toList()
        pending.clear()
        chat.add(ChatMessage("user", t, images = photos.map { it.data }, thumbs = photos.map { it.thumb }))
        persistChat()
        answer(level)
    }

    private fun answer(level: Int) {
        sending = true
        viewModelScope.launch {
            refreshAgenda()
            var history = chat.toList()
            var outcome = engine.ask(systemPrompt(), history, level) { usageRev++ }
            var loops = 0
            while (loops < 2) {
                val ok = outcome as? CoachOutcome.Success ?: break
                val slot = app.pulse.data.WorkoutSlot.findRequest(ok.text, java.time.LocalDate.now())
                if (slot != null) {
                    loops++
                    val result = slotResult(slot)
                    history = history + ChatMessage("model", slot.cleaned.ifBlank { "Controllo i dati di quella fascia oraria." }) +
                        ChatMessage("user", "[Dati di salute della fascia]\n$result\n(Risposta automatica dell'app: ora rispondi all'utente senza chiedere di nuovo la fascia. Se i dati ci sono e non esiste già l'allenamento, racconta com'è andata e proponi la scheda REGISTRA_ALLENAMENTO con questi orari: l'utente conferma.)")
                    outcome = engine.ask(systemPrompt(), history, level) { usageRev++ }
                    continue
                }
                val req = app.pulse.data.CalendarAgenda.findRequest(ok.text, java.time.LocalDate.now()) ?: break
                loops++
                val result = calendarResult(req.from, req.to)
                history = history + ChatMessage("model", req.cleaned.ifBlank { "Controllo il calendario." }) +
                    ChatMessage("user", "[Calendario dal ${req.from} al ${req.to}]\n$result\n(Risposta automatica dell'app: ora rispondi all'utente, senza chiedere di nuovo il calendario.)")
                outcome = engine.ask(systemPrompt(), history, level) { usageRev++ }
            }
            when (outcome) {
                is CoachOutcome.Success -> addModelReply(outcome.text, outcome.modelLabel, outcome.modelId)
                is CoachOutcome.Failure -> chat.add(ChatMessage("model", outcome.message, error = true))
            }
            sending = false
            persistChat()
        }
    }

    /** Aggiunge una risposta del coach: legge i marcatori [[...]], applica da sole le azioni automatiche e lascia le altre come card. */
    private fun addModelReply(raw: String, label: String?, modelId: String?) {
        val (text, parsed) = app.pulse.data.CoachActions.parse(raw)
        val actions = parsed.mapNotNull { a ->
            if (app.pulse.data.CoachActions.specs[a.tag]?.auto == true) applyAuto(a) else a
        }
        chat.add(
            ChatMessage(
                "model", text.ifBlank {
                    when {
                        actions.isNotEmpty() && actions.all { app.pulse.data.CoachActions.specs[it.tag]?.auto == true } -> "Segnato."
                        actions.isNotEmpty() -> "Controlla e conferma."
                        parsed.isNotEmpty() -> "Già segnato."
                        else -> raw
                    }
                },
                actions = actions, modelLabel = label, modelId = modelId,
            ),
        )
    }

    /** Salva la conversazione attuale (la crea al primo messaggio, con il titolo preso dalla prima domanda). */
    private fun persistChat() {
        val snapshot = chat.toList()
        val existing = currentThreadId
        if (snapshot.isEmpty()) {
            if (existing != null) viewModelScope.launch { chatStore.delete(existing) }
            currentThreadId = null
            currentTitle = "Nuova chat"
            return
        }
        val now = System.currentTimeMillis()
        val id = existing ?: now
        val title = if (existing != null) currentTitle else ChatHistory.titleFrom(snapshot.firstOrNull { it.role == "user" }?.let { it.text.ifBlank { if (it.thumbs.isNotEmpty()) "Foto" else "" } } ?: "")
        val created = threads.firstOrNull { it.id == id }?.createdAt ?: now
        currentThreadId = id
        currentTitle = title
        viewModelScope.launch { chatStore.save(ChatThread(id, title, created, now), snapshot) }
    }

    fun newChat() {
        if (sending) return
        editingIndex = null
        pending.clear()
        chat.clear()
        currentThreadId = null
        currentTitle = "Nuova chat"
    }

    fun openThread(id: Long) {
        if (sending || id == currentThreadId) return
        editingIndex = null
        pending.clear()
        viewModelScope.launch {
            val msgs = chatStore.load(id)
            chat.clear()
            chat.addAll(msgs)
            currentThreadId = id
            currentTitle = threads.firstOrNull { it.id == id }?.title ?: "Chat"
        }
    }

    fun renameThread(id: Long, title: String) {
        val t = title.trim().take(80)
        if (t.isEmpty()) return
        if (id == currentThreadId) currentTitle = t
        viewModelScope.launch { chatStore.rename(id, t) }
    }

    fun deleteThread(id: Long) {
        if (sending && id == currentThreadId) return
        if (id == currentThreadId) {
            chat.clear()
            currentThreadId = null
            currentTitle = "Nuova chat"
        }
        viewModelScope.launch { chatStore.delete(id) }
    }

    fun searchChats(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            chatSearchHits = null
            return
        }
        viewModelScope.launch {
            val byText = chatStore.search(q)
            val byTitle = threads.filter { it.title.contains(q, ignoreCase = true) }.map { it.id }
            chatSearchHits = byText + byTitle
        }
    }

    private fun dropTrailingAnswer() {
        while (chat.isNotEmpty() && chat.last().role == "model") {
            chat.last().actions.forEach { if (app.pulse.data.CoachActions.specs[it.tag]?.auto == true) undoAutoAction(it) }
            chat.removeAt(chat.lastIndex)
        }
    }

    /** Riscrive l'ultima risposta; con [tier] la rifà a quel livello, altrimenti usa quello scelto con lo slider. */
    fun regenerate(tier: Int? = null) {
        if (sending) return
        editingIndex = null
        dropTrailingAnswer()
        if (chat.lastOrNull() == null) return
        answer(tier ?: prefs.coachLevel)
    }

    /** Indice (in [chat]) della domanda che si sta modificando; null se non si sta modificando nulla. */
    var editingIndex by mutableStateOf<Int?>(null)
        private set

    /**
     * Comincia a modificare un tuo messaggio (di qualsiasi punto della chat): la chat resta com'è finché non si conferma,
     * il testo torna a chi chiama e le foto del messaggio passano fra quelle da inviare.
     */
    fun startEditAt(index: Int): String? {
        if (sending) return null
        val m = chat.getOrNull(index)?.takeIf { it.role == "user" } ?: return null
        editingIndex = index
        pending.clear()
        if (m.images.isNotEmpty() && m.images.size == m.thumbs.size) m.images.indices.forEach { pending.add(Attachment(m.images[it], m.thumbs[it])) }
        return m.text
    }

    /** Rifà la risposta al posto [index]; i messaggi che la seguono vengono tolti. */
    fun regenerateAt(index: Int, tier: Int? = null) {
        if (sending) return
        if (chat.getOrNull(index)?.role != "model") return
        truncateFrom(index + 1)
        regenerate(tier)
    }

    fun cancelEdit() {
        editingIndex = null
        pending.clear()
    }

    // ---- Chat vocale (Gemini Live) ----

    /** Stato della conversazione a voce; null quando non è attiva. */
    var voiceState by mutableStateOf<LiveState?>(null)
        private set

    /** Vero quando la schermata della voce è ridotta a barra. */
    var voiceMinimized by mutableStateOf(false)

    var voiceLevel by mutableFloatStateOf(0f)
        private set

    var voiceMuted by mutableStateOf(false)
        private set

    var voiceModels by mutableStateOf<List<LiveModel>>(emptyList())
        private set

    var voiceModel by mutableStateOf<LiveModel?>(null)
        private set

    /** Ultima frase detta (dall'utente o dal coach), da mostrare sotto l'animazione. */
    var voiceCaption by mutableStateOf("")
        private set

    private var live: LiveSession? = null
    private var voiceGen = 0
    private val vUser = StringBuilder()
    private val vModel = StringBuilder()
    private val vCalls = mutableListOf<String>()

    fun startVoice() {
        if (live != null || voiceState != null) return
        val key = prefs.geminiKey
        if (key.isBlank()) {
            error = "Inserisci una chiave Gemini nelle Impostazioni."
            return
        }
        voiceState = LiveState.Connecting
        voiceMinimized = false
        voiceCaption = ""
        editingIndex = null
        val gen = ++voiceGen
        viewModelScope.launch {
            var models = voiceModels
            if (models.isEmpty()) {
                models = GeminiClient.listLiveModels(key).getOrElse {
                    error = "Non riesco a cercare i modelli vocali: ${it.message}"
                    voiceState = null
                    return@launch
                }
                voiceModels = models
            }
            if (gen != voiceGen) return@launch
            val chosen = models.firstOrNull { it.id == prefs.liveModel } ?: LiveProtocol.pickModel(models)
            if (chosen == null) {
                error = "Con la tua chiave non ci sono modelli per la voce (Live)."
                voiceState = null
                return@launch
            }
            voiceModel = chosen
            refreshAgenda()
            if (gen != voiceGen) return@launch
            live = LiveSession(
                getApplication(), key, chosen.id, voiceSystemPrompt(),
                onState = { s -> viewModelScope.launch { if (gen == voiceGen) onLiveState(s) } },
                onEvent = { e -> viewModelScope.launch { if (gen == voiceGen) onLiveEvent(e) } },
                onLevel = { if (gen == voiceGen) voiceLevel = it },
                onError = { m -> viewModelScope.launch { if (gen == voiceGen) error = m } },
            ).also {
                it.muted = voiceMuted
                it.start()
            }
        }
    }

    private fun onLiveState(s: LiveState) {
        if (live == null) return
        if (s == LiveState.Closed) {
            flushVoiceTurn()
            live = null
            voiceState = null
            voiceLevel = 0f
        } else {
            voiceState = s
        }
    }

    fun stopVoice() {
        voiceGen++
        val l = live
        if (l == null) {
            voiceState = null
            return
        }
        flushVoiceTurn()
        live = null
        voiceState = null
        voiceLevel = 0f
        voiceCaption = ""
        l.stop()
    }

    fun toggleVoiceMute() {
        voiceMuted = !voiceMuted
        live?.muted = voiceMuted
    }

    /** Cambia il modello della voce: se la conversazione è in corso, riparte con quello nuovo. */
    fun chooseVoiceModel(m: LiveModel) {
        prefs.liveModel = m.id
        if (live != null) {
            stopVoice()
            startVoice()
        } else {
            voiceModel = m
        }
    }

    private fun onLiveEvent(e: LiveEvent) {
        if (live == null) return
        when (e) {
            is LiveEvent.InText -> {
                if (vModel.isNotEmpty()) flushVoiceTurn()
                vUser.append(e.text)
                voiceCaption = vUser.toString().trim()
            }
            is LiveEvent.OutText -> {
                vModel.append(e.text)
                voiceCaption = vModel.toString().trim()
            }
            is LiveEvent.ToolCall -> {
                var result = "Azione non riconosciuta."
                if (e.name == LiveProtocol.CALENDAR_TOOL) {
                    val (from, to) = app.pulse.data.CalendarAgenda.range(e.args.optString("da"), e.args.optString("a"), java.time.LocalDate.now())
                    viewModelScope.launch { live?.sendToolResponse(e.id, e.name, calendarResult(from, to)) }
                    return
                }
                if (e.name == LiveProtocol.SLOT_TOOL) {
                    val slot = app.pulse.data.WorkoutSlot.parse(e.args.optString("data"), e.args.optString("da"), e.args.optString("a"), java.time.LocalDate.now())
                    if (slot == null) {
                        live?.sendToolResponse(e.id, e.name, "Fascia non valida: servono ora di inizio e di fine (HH:MM), al massimo ${app.pulse.data.WorkoutSlot.MAX_HOURS} ore.")
                    } else {
                        viewModelScope.launch { live?.sendToolResponse(e.id, e.name, slotResult(app.pulse.data.SlotRequest(slot.first, slot.second, ""))) }
                    }
                    return
                }
                if (e.name == LiveProtocol.ACTION_TOOL) {
                    val tag = e.args.optString("tag").trim().uppercase()
                    val marker = LiveProtocol.markerFor(tag, e.args.optString("campi"))
                    val spec = app.pulse.data.CoachActions.specs[tag]
                    if (marker != null && spec != null) {
                        vCalls += marker
                        result = if (spec.auto) "Salvato." else "Card mostrata sullo schermo: l'utente la conferma con un tocco."
                    }
                }
                live?.sendToolResponse(e.id, e.name, result)
            }
            is LiveEvent.Interrupted, is LiveEvent.TurnComplete -> flushVoiceTurn()
            else -> {}
        }
    }

    /** Porta nella chat ciò che è stato detto nel turno (con le card proposte) e salva la conversazione. */
    private fun flushVoiceTurn() {
        val u = vUser.toString().trim()
        val m = vModel.toString().trim()
        val calls = vCalls.toList()
        vUser.clear()
        vModel.clear()
        vCalls.clear()
        if (u.isEmpty() && m.isEmpty() && calls.isEmpty()) return
        if (u.isNotEmpty()) chat.add(ChatMessage("user", u))
        if (m.isNotEmpty() || calls.isNotEmpty()) {
            addModelReply(if (calls.isEmpty()) m else (m + "\n" + calls.joinToString("\n")).trim(), voiceModel?.label ?: "Voce", voiceModel?.id)
        }
        persistChat()
    }

    private fun voiceSystemPrompt(): String = buildString {
        append(systemPrompt())
        val recent = chat.filter { !it.error }.takeLast(12)
        if (recent.isNotEmpty()) {
            appendLine()
            appendLine("CONVERSAZIONE FINORA (per continuare il discorso):")
            recent.forEach { appendLine((if (it.role == "user") "Utente: " else "Coach: ") + it.text.take(300)) }
        }
        appendLine()
        appendLine("ORA STAI PARLANDO A VOCE:")
        appendLine("- Rispondi come in una telefonata: frasi brevi e naturali, niente elenchi, titoli, simboli o markdown, numeri letti in modo semplice.")
        appendLine("- Non scrivere mai i marcatori [[...]]: per proporre o salvare un'azione chiama la funzione ${LiveProtocol.ACTION_TOOL} con tag e campi (un oggetto JSON con gli stessi campi dei marcatori descritti sopra).")
        appendLine("- Per leggere battito e calorie di una fascia oraria in cui l'utente dice di essersi allenato chiama la funzione ${LiveProtocol.SLOT_TOOL} (data AAAA-MM-GG, da e a in HH:MM) invece del marcatore LEGGI_FASCIA; poi racconta com'è andato e, se serve, proponi REGISTRA_ALLENAMENTO con ${LiveProtocol.ACTION_TOOL}.")
        appendLine("- Per vedere altri giorni del calendario chiama la funzione ${LiveProtocol.CALENDAR_TOOL} con da e a (AAAA-MM-GG) invece del marcatore LEGGI_CALENDARIO.")
        appendLine("- Dopo aver proposto una card dillo con una frase (per esempio: te l'ho messa sullo schermo, confermala con un tocco). Se l'azione si salva da sola, dì solo cosa hai segnato.")
    }

    override fun onCleared() {
        live?.stop()
        super.onCleared()
    }

    /** L'app è andata in secondo piano: la voce si ferma, il microfono non resta acceso. */
    fun onAppStopped() {
        // Mentre è aperta la fotocamera per la conversazione a voce, l'app va in secondo piano ma la conversazione resta.
        if (live != null && !voiceCameraOpen) stopVoice()
    }

    /** Vero mentre la fotocamera, aperta dalla conversazione a voce, è davanti all'app. */
    var voiceCameraOpen = false

    /** Manda al coach una foto scattata durante la conversazione a voce. */
    fun sendVoicePhoto(uri: android.net.Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val a = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ImageUtil.prepare(ctx, uri) }
            if (a == null) { error = "Non sono riuscito a leggere la foto."; return@launch }
            live?.sendPhoto(a.data)
            voiceCaption = "Foto inviata al coach."
        }
    }

    /** Foto pronte da allegare al prossimo messaggio (al massimo [ImageUtil.MAX_PHOTOS]). */
    val pending = mutableStateListOf<Attachment>()

    fun addPhotos(uris: List<android.net.Uri>) {
        val room = ImageUtil.MAX_PHOTOS - pending.size
        if (room <= 0 || uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            var failed = 0
            for (u in uris.take(room)) {
                val a = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ImageUtil.prepare(ctx, u) }
                if (a != null && pending.size < ImageUtil.MAX_PHOTOS) pending.add(a) else if (a == null) failed++
            }
            if (failed > 0) error = "Non sono riuscito a leggere " + (if (failed == 1) "una foto." else "$failed foto.")
        }
    }

    /** Foto di un piatto dal widget: va al Coach con la richiesta di stimare; il pasto entra nel diario solo con la tua conferma sulla card. */
    fun sendDishPhoto(uri: android.net.Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val a = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ImageUtil.prepare(ctx, uri) }
            if (a == null) {
                error = "Non sono riuscito a leggere la foto."
                return@launch
            }
            if (pending.size < ImageUtil.MAX_PHOTOS) pending.add(a)
            send("Stima kcal e macro di questo piatto e proponi la card PASTO da confermare.")
        }
    }

    fun removePending(index: Int) {
        if (index in pending.indices) pending.removeAt(index)
    }

    /** Toglie dalla chat il messaggio dall'indice dato in poi (annullando ciò che il Coach aveva salvato da solo). */
    private fun truncateFrom(index: Int) {
        while (chat.size > index) {
            val m = chat.removeAt(chat.lastIndex)
            if (m.role == "model") m.actions.forEach { if (app.pulse.data.CoachActions.specs[it.tag]?.auto == true) undoAutoAction(it) }
        }
    }

    /**
     * Esegue un'azione proposta dal coach (con le correzioni dell'utente) e segna la card come fatta.
     * Il coach può agire su ogni parametro che anche l'utente può toccare, ma solo dopo il tocco sulla card.
     */
    fun applyCoachAction(messageIndex: Int, actionIndex: Int, action: app.pulse.data.CoachAction) {
        val f = action.fields
        fun d(k: String) = f[k]?.trim()?.replace(',', '.')?.toDoubleOrNull()
        fun i(k: String) = d(k)?.toInt()
        fun text(k: String) = f[k]?.trim()?.takeIf { it.isNotEmpty() }
        val ok: Boolean = when (action.tag) {
            "PASTO" -> {
                addFood(text("nome") ?: "Pasto", i("kcal") ?: 0, i("proteine") ?: 0, i("carboidrati") ?: 0, i("grassi") ?: 0)
                true
            }
            "PASTO_MODIFICA" -> {
                val e = food.firstOrNull { it.id == f["id"]?.trim()?.toLongOrNull() }
                if (e == null) {
                    error = "Non trovo più quel pasto."
                    false
                } else {
                    putFood(e.copy(name = text("nome") ?: e.name, kcal = i("kcal") ?: e.kcal, protein = i("proteine") ?: e.protein, carbs = i("carboidrati") ?: e.carbs, fat = i("grassi") ?: e.fat))
                    true
                }
            }
            "PASTO_ELIMINA" -> {
                val id = f["id"]?.trim()?.toLongOrNull()
                if (id == null || food.none { it.id == id }) {
                    error = "Non trovo più quel pasto."
                    false
                } else {
                    removeFood(id)
                    true
                }
            }
            "ACQUA" -> (i("ml") ?: 0).let { if (it > 0) { addIntake("acqua", it, "Acqua"); true } else false }
            "CAFFEINA" -> (i("mg") ?: 0).let { if (it > 0) { addIntake("caffeina", it, text("nome") ?: "Caffè"); true } else false }
            "PESO" -> d("kg")?.let { if (it in 20.0..400.0) { setWeight(it); true } else false } ?: false
            "OBIETTIVI" -> {
                text("adattivi")?.lowercase()?.let { prefs.adaptiveGoals = it == "si" || it == "sì" || it == "true" }
                i("kcal")?.takeIf { it > 0 }?.let { prefs.kcalGoal = it; prefs.baseSessionKcal = 0 }
                i("proteine")?.takeIf { it > 0 }?.let { prefs.proteinGoal = it }
                i("carboidrati")?.takeIf { it > 0 }?.let { prefs.carbsGoal = it }
                i("grassi")?.takeIf { it > 0 }?.let { prefs.fatGoal = it }
                d("sonno_ore")?.takeIf { it in 3.0..14.0 }?.let { prefs.sleepTargetH = it.toFloat() }
                i("acqua_ml")?.takeIf { it > 0 }?.let { setWaterGoal(it) }
                i("caffeina_max_mg")?.takeIf { it > 0 }?.let { prefs.caffeineLimitMg = it }
                d("peso_kg")?.let { setWeightGoal(it.toFloat()) }
                i("carico_max_aumento_pct")?.takeIf { it in 0..300 }?.let { prefs.loadWarnPct = it }
                settingsRev++
                true
            }
            "PROFILO" -> {
                i("eta")?.takeIf { it in 10..100 }?.let { prefs.age = it }
                i("fc_max")?.takeIf { it in 120..230 }?.let { prefs.maxHrOverride = it }
                settingsRev++
                refresh()
                true
            }
            "VALUTAZIONE_ALLENAMENTO" -> {
                val w = (metrics?.workouts.orEmpty() + (pastMetrics?.workouts.orEmpty())).firstOrNull { it.id == text("id") }
                val v = i("voto")
                if (w == null || v == null || v !in 1..5) {
                    error = "Non trovo quell'allenamento o il voto non è valido."
                    false
                } else {
                    rateWorkout(w, v, text("nota").orEmpty())
                    true
                }
            }
            "ALLENAMENTO_DOPPIONE" -> {
                val keep = text("tieni")
                val drop = text("scarta")
                if (keep == null || drop == null || keep == drop) { error = "Non trovo i due allenamenti."; false }
                else { keepWorkout(keep, drop); true }
            }
            "SONNO_PAUSA" -> {
                val id = text("id")
                val answer = text("risposta")?.lowercase()
                val separate = when { answer == null -> null; answer.startsWith("vegl") -> false; answer.startsWith("separ") -> true; else -> null }
                if (id == null || separate == null || !answerSleepDoubt(id, separate)) { error = "Non trovo la pausa di sonno."; false } else true
            }
            "GOOGLE_HEALTH" -> when {
                !prefs.googleHealthOn -> { error = "Prima collega Google Health in Impostazioni → Collegamenti."; false }
                text("azione")?.lowercase()?.startsWith("scolleg") == true -> { disconnectGoogleHealth(); true }
                else -> { syncGoogleHealth(); true }
            }
            "SVEGLIA" -> {
                val changed = wakeSchedule.apply(text("quando"), text("ora"), nextWakeDate())
                if (changed == null) { error = "Mi servono il giorno e l'orario della sveglia."; false }
                else { changeWakeSchedule(changed); true }
            }
            "PUNTEGGIO_GOOGLE" -> {
                val score = text("punti")?.let { app.pulse.data.ScoreNote.parseScore(it.substringBefore('.')) }
                val sleep = metrics?.sleep
                when {
                    !prefs.googleScoreField -> { error = "Il punteggio di Google è spento in Impostazioni → Collegamenti."; false }
                    sleep == null -> { error = "Non c'è una notte a cui collegarlo."; false }
                    score == null -> { error = "Serve un numero da 0 a 100."; false }
                    else -> { saveGoogleScore(score, sleep); true }
                }
            }
            "REGISTRA_ALLENAMENTO" -> {
                val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val time = text("ora")?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
                val minutes = i("minuti")
                if (time == null || minutes == null) { error = "Mi servono ora di inizio e durata."; false }
                else registerWorkout(text("titolo").orEmpty(), text("tipo"), day.atTime(time).atZone(java.time.ZoneId.systemDefault()).toInstant(), minutes, text("note"))
            }
            "ALLENAMENTO_RINOMINA" -> {
                val id = text("id"); val title = text("titolo")
                if (id == null || title == null) { error = "Mi servono l'allenamento e il nuovo nome."; false } else renameWorkout(id, title)
            }
            "HEVY_SINCRONIZZA" -> if (prefs.hevyKey.isBlank()) { error = "Prima collega Hevy in Impostazioni → Collegamenti."; false } else { syncHevy(manual = true); true }
            "COPIA_STORICO_HC" -> { copyHistoryToHc(); true }
            "ALLENAMENTO_ELIMINA" -> text("id")?.let { deleteOwnWorkout(it) } ?: false
            "FEEDBACK_SALTA" -> text("id")?.let { skipFeedback(it, "coach") } ?: false
            "FEEDBACK_RISPOSTA" -> {
                val id = text("id"); val voto = i("voto")
                if (id == null || voto == null) false else answerFeedback(id, voto, text("nota").orEmpty())
            }
            "DIARIO_GIORNATA" -> {
                val date = runCatching { LocalDate.parse(text("data") ?: LocalDate.now().toString()) }.getOrNull()
                val st = when (text("stato")?.lowercase()) { "completa" -> app.pulse.data.DiaryStatus.COMPLETE; "incompleta" -> app.pulse.data.DiaryStatus.INCOMPLETE; "automatica" -> "" ; else -> null }
                if (date == null || st == null) false else { setDiaryFlag(date, st.ifEmpty { null }); true }
            }
            "TDEE_AGGIORNA" -> applyTdeeProposal()
            "CALIBRAZIONE_CATEGORIE" -> text("attiva")?.lowercase()?.let { setCalibrationV2(it == "si" || it == "sì" || it == "true"); true } ?: false
            "CALIBRAZIONE_AZZERA" -> text("categoria")?.uppercase()?.takeIf { it in app.pulse.data.CalibrationCategory.all }?.let { resetCalibrationCategory(it); true } ?: false
            "VALUTAZIONE_MATTINA" -> (i("voto") ?: 0).let { if (it in 1..5) { rateMorning(it, text("nota").orEmpty()); true } else false }
            "MUSCOLI_ALLENAMENTO" -> {
                val id = text("id").orEmpty(); val g = MuscleRecovery.parseGroups(text("gruppi").orEmpty())
                if (id.isBlank() || g.isEmpty()) false else { setWorkoutMuscles(id, g); true }
            }
            "NOTIFICHE" -> {
                fun yes(k: String) = text(k)?.lowercase()?.let { it == "si" || it == "sì" || it == "true" }
                setNotifications(
                    workout = yes("allenamenti"), morning = yes("mattina"),
                    morningMin = QuietHours.parse(text("ora_mattina")),
                    quietStart = QuietHours.parse(text("silenzio_da")), quietEnd = QuietHours.parse(text("silenzio_a")),
                    nudge = yes("sprono"), weekly = yes("riepilogo"), weeklyMin = QuietHours.parse(text("ora_riepilogo")), advice = yes("consiglio"), bedtime = yes("letto"),
                    doms = yes("dolore_muscolare"), healthDiary = yes("diario"), diaryMin = QuietHours.parse(text("ora_diario")), healthVerify = yes("verifica"), verifyHours = i("ore_verifica"),
                    illness = yes("malattia"), recoveryAfter = yes("recupero_dopo"), recoveryEvening = yes("recupero_sera"), recoveryEveningMin = QuietHours.parse(text("ora_recupero")),
                )
                true
            }
            "STILE" -> {
                val v = i("durezza")
                if (v == null) false else { setCoachIntensity(v); true }
            }
            "MODELLI" -> {
                Tier.parse(text("selettore"))?.let { chooseLevel(it) }
                text("suggerimento")?.lowercase()?.let { x -> setLevelSuggestion(x == "si" || x == "sì" || x == "true") }
                text("ordine")?.let { csv ->
                    val ids = csv.split(',').map { it.trim().removePrefix("models/") }.filter { it.isNotEmpty() }
                    val cur = prefs.models
                    val byId = cur.associateBy { it.id }
                    val reordered = ids.mapNotNull { byId[it] } + cur.filter { it.id !in ids }
                    if (reordered.isNotEmpty()) { prefs.models = reordered; settingsRev++ }
                }
                true
            }
            "STORICO" -> {
                val raw = text("giorni")?.lowercase()
                val days = if (raw == "tutto" || raw == "tutti") HistoryImport.ALL else raw?.toIntOrNull()
                if (days == null || importRunning) false else { restartHistoryImport(if (days == HistoryImport.ALL) days else HistoryImport.steps[HistoryImport.indexOf(days)]); true }
            }
            "CHAT" -> {
                when (text("azione")?.lowercase()) {
                    "rinomina" -> text("titolo")?.let { t -> currentThreadId?.let { renameThread(it, t) } }
                    "apri" -> goToChatHistory = true
                    else -> if (!sending) { persistChat(); newChat() }
                }
                true
            }
            "VERIFICA_MODELLI" -> { checkModels(); true }
            "ROUTINE_HEVY" -> {
                val title = text("titolo")?.ifBlank { null } ?: "Routine di Pulse"
                val planned = HevyRoutine.parse(text("esercizi").orEmpty())
                if (prefs.hevyKey.isBlank()) { error = "Prima collega Hevy in Impostazioni → Collegamenti."; false }
                else if (planned.isEmpty()) { error = "Non ho capito gli esercizi: scrivi \"Nome serie×ripetizioni @ kg\", separati da punto e virgola."; false }
                else {
                    viewModelScope.launch {
                        hevyBusy = true
                        val result = hevy.createRoutine(title, text("note").orEmpty(), planned)
                        val problem = result.error
                        hevyBusy = false
                        runCatching { hevyTemplates = hevy.templates() } // il tentativo può aver scaricato l'elenco completo
                        if (problem != null) error = problem else {
                            hevyMessage = "Routine «$title» creata in Hevy: la trovi nella sezione Routine dell'app." +
                                (if (result.replaced.isNotEmpty()) " Nomi sistemati: " + result.replaced.joinToString("; ") { "${it.first} → ${it.second}" } + "." else "") +
                                (if (result.dropped.isNotEmpty()) " Lasciati fuori perché non esistono in Hevy: " + result.dropped.joinToString(", ") + "." else "")
                        }
                    }
                    true
                }
            }
            "CALENDARIO_ALLENAMENTI" -> {
                val a = text("auto")?.lowercase()?.let { it == "si" || it == "sì" || it == "true" }
                val w = text("parole")
                val x = text("escludi")
                if (a == null && w == null && x == null) false else { setCalendarAuto(a, w, x); true }
            }
            "REPORT_MESE" -> {
                val now = java.time.YearMonth.now()
                makeMonthlyReport(if (text("mese")?.lowercase()?.startsWith("corr") == true) now else now.minusMonths(1))
                true
            }
            "BACKUP" -> {
                when (text("azione")?.lowercase()) {
                    "ripristina" -> restoreRequest = true
                    else -> backupRequest = true
                }
                true
            }
            "LIMITI_MODELLO" -> {
                val id = text("modello")?.removePrefix("models/")
                val m = prefs.models.firstOrNull { it.id == id }
                if (m == null) {
                    error = "Non trovo quel modello."
                    false
                } else {
                    setModelLimits(m.id, ModelLimits(i("minuto") ?: m.limits.rpm, i("token") ?: m.limits.tpm, i("giorno") ?: m.limits.rpd))
                    Tier.parse(text("livello"))?.let { setModelTier(m.id, it) }
                    true
                }
            }
            "CALENDARIO_SCRITTURA" -> {
                val v = text("scrivi")?.lowercase()
                if (v == null) false
                else if (v == "nessuno" || v == "nessun") {
                    setCalendarWrite(-1L)
                    true
                } else {
                    val c = kotlinx.coroutines.runBlocking { deviceCalendars() }.filter { it.writable }.firstOrNull { it.name.lowercase().contains(v) }
                    if (c == null) {
                        error = "Non trovo un calendario in cui si possa scrivere con quel nome."
                        false
                    } else {
                        setCalendarWrite(c.id)
                        true
                    }
                }
            }
            "APRI_SALUTE" -> {
                val idx = when (text("sezione")?.lowercase()) { "sonno" -> 0; "malanni", "salute" -> 1; "recupero" -> 2; else -> null }
                if (idx == null) { error = "Sezione non valida: sonno, malanni o recupero."; false } else { healthRequest = idx; true }
            }
            "MALANNO_AGGIUNGI" -> {
                val zones = app.pulse.data.HealthRules.parseZones(text("zone"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName)
                val start = text("inizio")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                addIssue(
                    text("tipo")?.lowercase() ?: app.pulse.data.IssueType.OTHER, text("titolo").orEmpty(), zones, text("lato")?.lowercase() ?: app.pulse.data.BodySide.BOTH,
                    i("gravita") ?: 3, start, i("giorni") ?: 7, text("note").orEmpty(),
                )
            }
            "MALANNO_MODIFICA" -> {
                val cur = issueByRef(text("malanno"))
                if (cur == null) { error = "Non trovo quel malanno."; false }
                else {
                    val zones = if (f.containsKey("zone")) app.pulse.data.HealthRules.parseZones(text("zone"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName).joinToString(",") else cur.zones
                    updateIssue(
                        cur.copy(
                            type = text("tipo")?.lowercase()?.takeIf { it in app.pulse.data.IssueType.all } ?: cur.type,
                            title = text("titolo") ?: cur.title, zones = zones, side = text("lato")?.lowercase() ?: cur.side,
                            severity = i("gravita") ?: cur.severity, plannedDays = i("giorni") ?: cur.plannedDays, notes = text("note") ?: cur.notes,
                            startDate = text("inizio")?.let { d -> runCatching { LocalDate.parse(d).toString() }.getOrNull() } ?: cur.startDate,
                        ),
                    )
                }
            }
            "MALANNO_ELIMINA" -> issueByRef(text("malanno"))?.let { deleteIssue(it.id); true } ?: run { error = "Non trovo quel malanno."; false }
            "MALANNO_CHIUDI" -> {
                val cur = issueByRef(text("malanno"))
                val raw = text("data")
                val day = if (raw == null) LocalDate.now() else runCatching { LocalDate.parse(raw) }.getOrNull()
                if (cur == null) { error = "Non trovo quel malanno."; false }
                else if (day == null) { error = "La data di guarigione va scritta come aaaa-mm-gg."; false }
                else closeIssue(cur.id, day)
            }
            "MALANNO_RIAPRI" -> issueByRef(text("malanno"))?.let { reopenIssue(it.id, i("giorni") ?: 7) } ?: run { error = "Non trovo quel malanno."; false }
            "MALANNO_ESTENDI" -> issueByRef(text("malanno"))?.let { extendIssue(it.id, i("giorni") ?: 3) } ?: run { error = "Non trovo quel malanno."; false }
            "RECUPERO_AGGIUNGI" -> {
                val zone = java.time.ZoneId.systemDefault()
                val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val mins = i("minuti") ?: 0
                val time = text("ora")?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
                val startMs = if (time != null) day.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    else if (day == LocalDate.now()) System.currentTimeMillis() - mins * 60_000L
                    else day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
                val zones = app.pulse.data.HealthRules.parseZones(text("zone"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName)
                addRecovery(text("tipo").orEmpty(), startMs, mins, zones, text("note").orEmpty(), app.pulse.data.RecoverySource.COACH)
            }
            "RECUPERO_MODIFICA" -> {
                val cur = recoveryById(text("id"))
                if (cur == null) { error = "Non trovo quella sessione."; false }
                else {
                    val zone = java.time.ZoneId.systemDefault()
                    val old = java.time.Instant.ofEpochMilli(cur.startMs).atZone(zone)
                    val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: old.toLocalDate()
                    val time = text("ora")?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() } ?: old.toLocalTime()
                    val zones = if (f.containsKey("zone")) app.pulse.data.HealthRules.parseZones(text("zone"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName).joinToString(",") else cur.zones
                    updateRecovery(cur.copy(type = text("tipo") ?: cur.type, durationMin = i("minuti") ?: cur.durationMin, startMs = day.atTime(time).atZone(zone).toInstant().toEpochMilli(), zones = zones, notes = text("note") ?: cur.notes))
                }
            }
            "RECUPERO_GUIDATO" -> {
                val t = addRecoveryType(text("tipo").orEmpty())
                val steps = app.pulse.data.RecoveryPlans.parseSteps(text("passi"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName)
                val mins = i("minuti")
                when {
                    t == null -> { error = "Serve il tipo di recupero."; false }
                    steps.isNotEmpty() -> startTimer(app.pulse.data.TimerPlan(t, steps))
                    mins != null -> startSimpleTimer(t, mins, app.pulse.data.HealthRules.parseZones(text("zone"), app.pulse.ui.BodyShapes.zoneIds, app.pulse.data.Hevy::muscleName))
                    else -> { error = "Servono i passi (nome e secondi) oppure i minuti."; false }
                }
            }
            "RECUPERO_ELIMINA" -> recoveryById(text("id"))?.let { deleteRecovery(it.id); true } ?: run { error = "Non trovo quella sessione."; false }
            "RECUPERI_PREFERITI" -> {
                val wanted = text("tipi").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { addRecoveryType(it) }
                if (wanted.any { it == null }) { error = "Tipo di recupero non valido."; false } else { setRecoveryFavourites(wanted.filterNotNull()); true }
            }
            "MALANNO_STIMA" -> {
                val iss = issueByRef(text("malanno"))
                val d = i("giorni")
                if (iss == null || d == null) { error = "Servono il malanno e i giorni stimati."; false } else saveEstimate(iss.id, d)
            }
            "MALANNO_DURATA" -> {
                val iss = issueByRef(text("malanno"))
                when {
                    iss == null -> { error = "Non trovo quel malanno."; false }
                    text("scelta")?.lowercase() == "stima" -> useEstimate(iss.id).also { if (!it) error = "Non c'è nessuna stima salvata." }
                    else -> discardEstimate(iss.id)
                }
            }
            "PRIVACY_SALUTE" -> {
                val v = text("condividi")?.lowercase()
                if (v != "si" && v != "no") { error = "Scrivi si o no."; false } else { changeCoachSeesHealth(v == "si"); true }
            }
            "DOLORE_AGGIUNGI" -> {
                val iss = issueByRef(text("malanno"))
                val pain = i("dolore")
                if (iss == null || pain == null) { error = "Servono il malanno e il dolore da 1 a 5."; false }
                else logPain(iss.id, pain, text("nota").orEmpty(), text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now())
            }
            "DOLORE_MODIFICA" -> {
                val iss = issueByRef(text("malanno"))
                val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val log = iss?.let { painLogOn(it.id, day) }
                if (log == null) { error = "Non trovo quella voce del diario."; false } else { editPain(log, i("dolore") ?: log.pain, text("nota") ?: log.note); true }
            }
            "DOLORE_ELIMINA" -> {
                val iss = issueByRef(text("malanno"))
                val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                val log = iss?.let { painLogOn(it.id, day) }
                if (log == null) { error = "Non trovo quella voce del diario."; false } else { deletePain(log.id); true }
            }
            "APRI_CALENDARIO" -> {
                calendarRequest = text("giorno") ?: text("mese") ?: LocalDate.now().toString()
                true
            }
            "APRI_STORICO" -> {
                historyRequest = app.pulse.data.WorkoutHistory.request(text("periodo"), text("data"), text("filtro"), LocalDate.now())
                true
            }
            "APRI_STORICO_SONNO" -> {
                sleepHistoryRequest = app.pulse.data.SleepHistory.request(text("periodo"), text("data"), LocalDate.now())
                true
            }
            "TIPO_ALLENAMENTO" -> {
                val name = text("nome")
                if (name == null) false
                else if (text("azione")?.lowercase() == "elimina") {
                    saveWorkoutKinds(workoutKinds.filterNot { it.name.equals(name, ignoreCase = true) })
                    true
                } else {
                    val old = workoutKinds.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    val kind = app.pulse.data.WorkoutKind(
                        name = name,
                        sport = text("sport") ?: old?.sport.orEmpty(),
                        words = text("parole")?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() } ?: old?.words.orEmpty(),
                        color = if (f.containsKey("colore")) app.pulse.data.WorkoutFormats.colorByName(text("colore")) else old?.color,
                    )
                    saveWorkoutKinds(workoutKinds.filterNot { it.name.equals(name, ignoreCase = true) } + kind)
                    true
                }
            }
            "ASSEGNA_TIPO" -> {
                val kn = text("tipo")
                val day = text("data")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val kind = workoutKinds.firstOrNull { it.name.equals(kn, true) || it.label.equals(kn, true) }
                if (kind == null || day == null) { error = "Non trovo quel tipo o quella data."; false }
                else {
                    val zone = java.time.ZoneId.systemDefault()
                    val title = text("titolo")?.lowercase()
                    val hits = allWorkouts(metrics?.workouts.orEmpty()).filter {
                        it.start.atZone(zone).toLocalDate() == day && (title == null || it.title.lowercase().contains(title))
                    }
                    if (hits.isEmpty()) { error = "Non trovo allenamenti in quel giorno."; false }
                    else { hits.forEach { assignKind(it, kind.name) }; true }
                }
            }
            "FORMATO_ALLENAMENTO" -> {
                val name = text("nome")
                if (name == null) false
                else if (text("azione")?.lowercase() == "elimina") {
                    saveWorkoutFormats(workoutFormats.filterNot { it.name.equals(name, ignoreCase = true) })
                    true
                } else {
                    val old = workoutFormats.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    val fmt = app.pulse.data.WorkoutFormat(
                        name = name,
                        words = text("parole")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: old?.words ?: listOf(name.lowercase()),
                        minutes = (i("minuti") ?: old?.minutes ?: 60).coerceIn(5, 600),
                        reminderMin = (i("promemoria") ?: old?.reminderMin ?: 30).coerceIn(0, 1440),
                        color = if (f.containsKey("colore")) app.pulse.data.WorkoutFormats.colorByName(text("colore")) else old?.color,
                    )
                    saveWorkoutFormats(workoutFormats.filterNot { it.name.equals(name, ignoreCase = true) } + fmt)
                    true
                }
            }
            "PIANO_SETTIMANA" -> {
                val plan = app.pulse.data.WeekPlan.parse(text("eventi").orEmpty(), workoutFormats)
                val cal = prefs.calendarWriteId
                if (plan.isEmpty()) {
                    error = "Non riesco a leggere gli allenamenti della card."
                    false
                } else if (cal < 0) {
                    error = "Scegli prima il calendario dove scrivere (Impostazioni → Calendario)."
                    false
                } else if (!calendarRepository.hasWritePermission()) {
                    error = "Manca il permesso di scrivere sul calendario: concedilo in Impostazioni → Calendario."
                    false
                } else {
                    val ids = plan.mapNotNull { e -> kotlinx.coroutines.runBlocking { calendarRepository.createEvent(cal, e) } }
                    prefs.pulseEventIds = prefs.pulseEventIds + ids
                    if (ids.size < plan.size) error = "Ho creato ${ids.size} eventi su ${plan.size}: controlla il calendario."
                    viewModelScope.launch { refreshCalendar() }
                    ids.isNotEmpty()
                }
            }
            "EVENTO_MODIFICA" -> {
                val id = f["id"]?.trim()?.toLongOrNull()
                if (id == null || id !in prefs.pulseEventIds) {
                    error = "Posso spostare solo gli eventi creati da Pulse."
                    false
                } else {
                    val date = text("data")?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                    val time = text("ora")?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
                    val ok2 = kotlinx.coroutines.runBlocking {
                        val start = if (date != null || time != null) {
                            // data e ora mancanti restano quelle già presenti, quindi serve l'evento attuale
                            val now = System.currentTimeMillis()
                            val cur = runCatching { calendarRepository.events(now - 400L * 86_400_000, now + 400L * 86_400_000, null, 2000) }.getOrDefault(emptyList()).firstOrNull { it.id == id }
                            val base = cur?.let { java.time.Instant.ofEpochMilli(it.startMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime() }
                            if (base == null && (date == null || time == null)) null
                            else java.time.LocalDateTime.of(date ?: base!!.toLocalDate(), time ?: base!!.toLocalTime())
                        } else null
                        if ((date != null || time != null) && start == null) false
                        else calendarRepository.updateEvent(id, text("titolo"), start, i("minuti"))
                    }
                    if (!ok2) error = "Non sono riuscito a modificare l'evento."
                    viewModelScope.launch { refreshCalendar() }
                    ok2
                }
            }
            "EVENTO_ELIMINA" -> {
                val id = f["id"]?.trim()?.toLongOrNull()
                if (id == null || id !in prefs.pulseEventIds) {
                    error = "Posso eliminare solo gli eventi creati da Pulse."
                    false
                } else {
                    val ok2 = kotlinx.coroutines.runBlocking { calendarRepository.deleteEvent(id) }
                    if (ok2) prefs.pulseEventIds = prefs.pulseEventIds - id else error = "Non sono riuscito a eliminare l'evento."
                    viewModelScope.launch { refreshCalendar() }
                    ok2
                }
            }
            "CALENDARI" -> {
                val v = text("leggi")?.lowercase()
                if (v == null) false
                else if (v == "tutti") {
                    setCalendarRead(null)
                    true
                } else {
                    val names = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val ids = kotlinx.coroutines.runBlocking { deviceCalendars() }
                        .filter { c -> names.any { n -> c.name.lowercase().contains(n) } }.map { it.id }.toSet()
                    if (ids.isEmpty()) {
                        error = "Non trovo quei calendari."
                        false
                    } else {
                        setCalendarRead(ids)
                        true
                    }
                }
            }
            "MONITOR_RIQUADRI" -> {
                val tiles = text("riquadri")?.let { app.pulse.data.HealthMonitor.fromCoach(it) }
                if (tiles == null) { error = "Non riconosco quei riquadri."; false } else { setMonitorTiles(tiles); true }
            }
            "CALENDARI_WIDGET" -> {
                val v = text("mostra")?.lowercase()
                if (v == null) false
                else if (v == "nessuno") {
                    setWidgetCalendars(emptySet())
                    true
                } else {
                    val names = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val all = kotlinx.coroutines.runBlocking { deviceCalendars() }
                    val ids = if (v == "tutti") all.map { it.id }.toSet()
                    else all.filter { c -> names.any { n -> c.name.lowercase().contains(n) } }.map { it.id }.toSet()
                    if (ids.isEmpty()) {
                        error = "Non trovo quei calendari."
                        false
                    } else {
                        setWidgetCalendars(ids)
                        true
                    }
                }
            }
            "TEMA" -> {
                text("modo")?.lowercase()?.let {
                    when (it) {
                        "chiaro", "light" -> changeTheme("light")
                        "scuro", "dark" -> changeTheme("dark")
                        "auto" -> changeTheme("auto")
                    }
                }
                text("amoled")?.lowercase()?.let { changeAmoled(it == "si" || it == "sì" || it == "true") }
                text("colore")?.lowercase()?.let { c -> if (app.pulse.ui.Accents.byKey(c).key == c) changeAccent(c) }
                true
            }
            else -> false
        }
        if (!ok) return
        val msg = chat.getOrNull(messageIndex) ?: return
        val list = msg.actions.toMutableList()
        if (actionIndex !in list.indices) return
        list[actionIndex] = action.copy(saved = true)
        chat[messageIndex] = msg.copy(actions = list)
        persistChat()
    }

    fun clearChat() {
        val id = currentThreadId
        chat.clear()
        currentThreadId = null
        currentTitle = "Nuova chat"
        if (id != null) viewModelScope.launch { chatStore.delete(id) }
    }
}
