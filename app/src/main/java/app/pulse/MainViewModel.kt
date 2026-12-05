package app.pulse

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pulse.data.CalendarEvent
import app.pulse.data.CalendarRepository
import app.pulse.data.ChatMessage
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.FoodEntry
import app.pulse.data.GeminiClient
import app.pulse.data.HealthRepository
import app.pulse.data.HealthHistoryStore
import app.pulse.data.NutritionStore
import androidx.glance.appwidget.updateAll
import app.pulse.data.DailyPoint
import app.pulse.widget.PulseWidget
import app.pulse.data.HistoryImporter
import app.pulse.data.ImportProgress
import app.pulse.data.SleepHistoryStore
import app.pulse.data.Prefs
import app.pulse.data.Scores
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Passi, calorie e sforzo cambiano durante la giornata: oltre questa età si rilegge Health Connect. */
private const val HISTORY_DAYS = 90
private const val LIVE_DATA_MAX_AGE_MS = 10 * 60 * 1000L

enum class HcStatus { CHECKING, UNAVAILABLE, NEEDS_PERMISSION, READY, DEMO }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val repo = HealthRepository(app)
    private val appContext = app.applicationContext
    private val store = NutritionStore(app)
    private val sleepHistoryStore = SleepHistoryStore(app)
    private val healthHistoryStore = HealthHistoryStore(app)
    private val calendarRepository = CalendarRepository(app)

    val permissions: Set<String> get() = repo.permissions

    fun backgroundReadFeatureAvailable(): Boolean = repo.backgroundReadFeatureAvailable()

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
    /** Giorno mostrato nelle schede; null = oggi. */
    var selectedDate by mutableStateOf<LocalDate?>(null)
        private set
    private var pastMetrics by mutableStateOf<DayMetrics?>(null)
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
    val chat = mutableStateListOf<ChatMessage>()

    init {
        viewModelScope.launch {
            healthHistoryStore.observeDay(LocalDate.now(ZoneId.systemDefault())).collect { cached ->
                if (cached != null) metrics = cached
            }
        }
        viewModelScope.launch {
            healthHistoryStore.observeDaily(HISTORY_DAYS).collect { history = it }
        }
        viewModelScope.launch {
            sleepHistoryStore.observeRecent().collect { history ->
                metrics = metrics?.copy(sleepHistory = history)
            }
        }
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
            upcomingEvents = calendarRepository.upcomingEvents()
            calendarStatus = if (upcomingEvents.isEmpty()) "Nessun evento nelle prossime 24 ore." else ""
        } catch (_: Exception) {
            upcomingEvents = emptyList()
            calendarStatus = "Impossibile leggere il calendario. Verifica il permesso e aggiorna."
        }
    }

    fun refresh(force: Boolean = false) {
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
                        sleepHistoryStore.save(loaded.sleepHistory)
                        healthHistoryStore.saveSnapshot(today, loaded)
                        metrics = loaded.copy(sleepHistory = sleepHistoryStore.recent())
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Errore nella lettura dei dati"
            }
            refreshCalendar()
            loading = false
            if (status == HcStatus.READY) {
                runCatching { PulseWidget().updateAll(getApplication<Application>()) }
                startHistoryImport()
            }
        }
    }

    fun selectDate(date: LocalDate?) {
        val zone = ZoneId.systemDefault()
        val day = date?.takeIf { it.isBefore(LocalDate.now(zone)) }
        selectedDate = day
        pastMetrics = null
        if (day != null) {
            viewModelScope.launch {
                val start = day.atStartOfDay(zone).toInstant()
                val end = day.plusDays(1).atStartOfDay(zone).toInstant()
                pastMetrics = healthHistoryStore.loadDay(day, sleepHistoryStore.recent())?.let { m ->
                    m.copy(workouts = m.workouts.filter { !it.start.isBefore(start) && it.start.isBefore(end) })
                }
            }
        }
    }

    /** Dati del giorno mostrato: oggi oppure un giorno passato letto dal database. */
    fun shownMetrics(): DayMetrics? = if (selectedDate == null) metrics else pastMetrics

    /** Riepilogo tecnico da incollare in chat per capire cosa non va. Contiene solo conteggi e stati. */
    suspend fun diagnosticsText(): String {
        val app = getApplication<Application>()
        val info = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        val sync = app.getSharedPreferences("pulse_sync", android.content.Context.MODE_PRIVATE)
        val lines = mutableListOf(
            "Pulse ${info?.versionName ?: "?"} (${info?.longVersionCode ?: 0})",
            "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MODEL}",
            "Stato Health Connect: $status",
            "Tema: $themeMode, AMOLED $amoled, colore $accentKey",
            "Storico: giorni scelti ${prefs.historyImportDays}, più vecchio importato ${prefs.historyOldestDone ?: "nessuno"}",
            "Importazione: ${importProgress?.let { "${it.doneDays}/${it.totalDays}" } ?: "non avviata"}, in corso $importRunning, errore ${importError ?: "nessuno"}",
            "Ultima sincronizzazione: ${sync.getLong("last_success_ms", 0L).takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it) } ?: "mai"}",
            "Modifiche rilevate: ${sync.getInt("last_change_count", 0)}, ultimo errore: ${sync.getString("last_error", null) ?: "nessuno"}",
            "Giorni nel database: ${history.size}, con recupero ${history.count { it.recovery != null }}, con HRV ${history.count { it.hrv != null }}, con sonno ${history.count { it.sleepScore != null }}",
        )
        if (status == HcStatus.READY || status == HcStatus.NEEDS_PERMISSION) {
            lines += "--- Health Connect ---"
            lines += runCatching { repo.diagnostics() }.getOrElse { "errore ${it.javaClass.simpleName}" }
        }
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

    /** Importa lo storico a blocchi; se è già completo o in corso non fa nulla. */
    fun startHistoryImport() {
        if (importRunning) return
        viewModelScope.launch {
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

    /** Ricomincia l'importazione da capo con un numero di giorni diverso. */
    fun restartHistoryImport(days: Int) {
        if (importRunning) return
        prefs.historyImportDays = days
        prefs.historyOldestDone = null
        importProgress = null
        startHistoryImport()
    }

    // ---------- Nutrizione ----------

    fun foodToday(): List<FoodEntry> {
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return food.filter { it.time >= start }.sortedByDescending { it.time }
    }

    fun addFood(name: String, kcal: Int, protein: Int, carbs: Int, fat: Int) {
        val e = FoodEntry(System.currentTimeMillis(), name, kcal, protein, carbs, fat, System.currentTimeMillis())
        viewModelScope.launch {
            try {
                food = store.add(e)
            } catch (_: Exception) {
                error = "Impossibile salvare il pasto."
            }
        }
    }

    fun removeFood(id: Long) {
        viewModelScope.launch {
            try {
                food = store.remove(id)
            } catch (_: Exception) {
                error = "Impossibile eliminare il pasto."
            }
        }
    }

    // ---------- Impostazioni ----------

    fun saveSettings(
        age: Int,
        maxHr: Int?,
        sleepH: Float,
        kcal: Int,
        protein: Int,
        carbs: Int,
        fat: Int,
        key: String,
        model: String,
        calendarEnabled: Boolean,
    ): Boolean {
        if (!prefs.setGeminiKey(key.trim())) return false
        prefs.age = age
        prefs.maxHrOverride = maxHr
        prefs.sleepTargetH = sleepH
        prefs.kcalGoal = kcal
        prefs.proteinGoal = protein
        prefs.carbsGoal = carbs
        prefs.fatGoal = fat
        prefs.geminiModel = model.trim().ifBlank { "gemini-3.5-flash-lite" }
        prefs.calendarEnabled = calendarEnabled
        settingsRev++
        refresh()
        return true
    }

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
            appendLine("REGOLE DI STILE:")
            appendLine("- Messaggi brevi: una o due frasi, salvo quando l'utente chiede dati, un'analisi o un piano.")
            appendLine("- Non riepilogare i dati dell'utente in ogni risposta e non ripetere numeri che già conosce. Citane uno solo se serve davvero a spiegare un consiglio.")
            appendLine("- Se l'utente saluta o fa una domanda semplice, rispondi in modo semplice. Niente elenchi, titoli o intestazioni; usa il **grassetto** solo per qualche parola chiave.")
            appendLine("- Usa i dati sotto come contesto per ragionare. Non fare diagnosi mediche: per sintomi o dubbi clinici consiglia di sentire un medico.")
            appendLine()
            appendLine("REGISTRARE UN PASTO:")
            appendLine("Quando l'utente dice cosa ha mangiato o bevuto (o ti chiede di registrarlo), stima porzione, calorie e macro in modo realistico e aggiungi alla fine del messaggio, su una riga a parte, un blocco per ogni pasto in questo formato esatto:")
            appendLine("""[[PASTO {"nome":"Pasta al pomodoro (120 g)","kcal":420,"proteine":14,"carboidrati":86,"grassi":5}]]""")
            appendLine("Valori interi, kcal e grammi. Il blocco diventa una card che l'utente può correggere e registrare con un tocco, quindi non chiedere conferme e non scrivere i numeri anche nel testo: di' solo in breve cosa hai stimato. Se la porzione è davvero incerta, scegli quella più comune e dillo. Non proporre un pasto se l'utente non ha parlato di cibo.")
            appendLine()
            appendLine("DATI DI OGGI:")
            if (m == null) {
                appendLine("- Dati di salute non disponibili.")
            } else {
                appendLine("- Recupero: ${m.recovery?.let { "$it/100 (${Scores.recoveryLabel(it)})" } ?: "n/d"}")
                appendLine("- Sforzo: ${"%.1f".format(m.strain)}/21")
                m.sleep?.let {
                    appendLine("- Sonno: ${it.asleepMin / 60}h ${it.asleepMin % 60}m, punteggio ${it.score}/100, profondo ${it.deepMin} min, REM ${it.remMin} min")
                } ?: appendLine("- Sonno: n/d")
                appendLine("- HRV: ${m.hrv?.let { "%.0f ms".format(it) } ?: "n/d"} (media 14 giorni: ${m.hrvBase?.let { "%.0f ms".format(it) } ?: "n/d"})")
                appendLine("- FC a riposo: ${m.rhr?.let { "%.0f bpm".format(it) } ?: "n/d"} (media 14 giorni: ${m.rhrBase?.let { "%.0f bpm".format(it) } ?: "n/d"})")
                appendLine("- Passi: ${m.steps}, calorie attive: ${m.activeKcal} kcal")
                if (m.workouts.isNotEmpty()) {
                    appendLine("- Ultimi allenamenti:")
                    m.workouts.take(5).forEach {
                        appendLine("  * ${it.title}, sforzo ${"%.1f".format(it.strain)}, FC media ${it.avgHr ?: "n/d"}")
                    }
                }
            }
            appendLine("- Alimentazione oggi: ${today.sumOf { it.kcal }} kcal (obiettivo ${prefs.kcalGoal}), proteine ${today.sumOf { it.protein }} g, carboidrati ${today.sumOf { it.carbs }} g, grassi ${today.sumOf { it.fat }} g")
        }
    }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || sending) return
        chat.add(ChatMessage("user", t))
        sending = true
        viewModelScope.launch {
            val result = GeminiClient.chatWithRetry(prefs.geminiKey, prefs.geminiModel, systemPrompt(), chat.toList())
            result
                .onSuccess {
                    val (text, meals) = app.pulse.data.CoachActions.parse(it)
                    chat.add(ChatMessage("model", text.ifBlank { if (meals.isNotEmpty()) "Fatto, controlla e registra." else it }, meals = meals))
                }
                .onFailure { chat.add(ChatMessage("model", it.message ?: "Errore sconosciuto", error = true)) }
            sending = false
        }
    }

    /** Registra un pasto proposto dal coach (con eventuali correzioni) e segna la card come salvata. */
    fun logCoachMeal(messageIndex: Int, mealIndex: Int, meal: app.pulse.data.MealProposal) {
        addFood(meal.name, meal.kcal, meal.protein, meal.carbs, meal.fat)
        val msg = chat.getOrNull(messageIndex) ?: return
        val meals = msg.meals.toMutableList()
        if (mealIndex !in meals.indices) return
        meals[mealIndex] = meal.copy(saved = true)
        chat[messageIndex] = msg.copy(meals = meals)
    }

    fun clearChat() {
        chat.clear()
    }
}
