package app.pulse.data

import android.content.Context

class Prefs(context: Context) {
    private val appContext = context.applicationContext
    private val sp = appContext.getSharedPreferences("pulse", Context.MODE_PRIVATE)
    private val secureSp = appContext.getSharedPreferences("pulse_secure", Context.MODE_PRIVATE)
    private val apiKeyCipher = GeminiApiKeyCipher()

    var age: Int
        get() = sp.getInt("age", 30)
        set(v) = sp.edit().putInt("age", v).apply()

    var sleepTargetH: Float
        get() = sp.getFloat("sleepTargetH", 8f)
        set(v) = sp.edit().putFloat("sleepTargetH", v).apply()

    var waterGoalMl: Int
        get() = sp.getInt("waterGoalMl", 2500)
        set(v) = sp.edit().putInt("waterGoalMl", v).apply()

    var caffeineLimitMg: Int
        get() = sp.getInt("caffeineLimitMg", 400)
        set(v) = sp.edit().putInt("caffeineLimitMg", v).apply()

    /** Peso obiettivo in kg; 0 = nessun obiettivo. */
    var weightGoalKg: Float
        get() = sp.getFloat("weightGoalKg", 0f)
        set(v) = sp.edit().putFloat("weightGoalKg", v).apply()

    /** Avviso se il carico settimanale supera la media precedente di questa percentuale; 0 = nessun avviso. */
    var loadWarnPct: Int
        get() = sp.getInt("loadWarnPct", 50)
        set(v) = sp.edit().putInt("loadWarnPct", v.coerceIn(0, 300)).apply()

    /** Dolore muscolare mattina e sera nei giorni dopo un allenamento (orari di mattino e diario). */
    var notifyDoms: Boolean
        get() = sp.getBoolean("notifyDoms", true)
        set(v) = sp.edit().putBoolean("notifyDoms", v).apply()

    var notifyWorkout: Boolean
        get() = sp.getBoolean("notifyWorkout", true)
        set(v) = sp.edit().putBoolean("notifyWorkout", v).apply()

    /** Riepilogo settimanale (insight) la domenica sera. */
    /** Una notifica al mattino se più segnali sono fuori dalla tua norma. */
    var notifyIllness: Boolean
        get() = sp.getBoolean("notifyIllness", true)
        set(v) = sp.edit().putBoolean("notifyIllness", v).apply()

    /** Giorni con avviso di segnali fuori norma, risposte «no, stavo bene» e ultimo giorno risposto (per tarare la soglia). */
    /** Riquadri del Monitor della salute nell'ordine scelto; vuoto = tutti nell'ordine standard. */
    var monitorTiles: String
        get() = sp.getString("monitorTiles", "") ?: ""
        set(v) = sp.edit().putString("monitorTiles", v).apply()
    var illnessAlertDates: String
        get() = sp.getString("illnessAlertDates", "") ?: ""
        set(v) = sp.edit().putString("illnessAlertDates", v).apply()
    var illnessNoDates: String
        get() = sp.getString("illnessNoDates", "") ?: ""
        set(v) = sp.edit().putString("illnessNoDates", v).apply()
    var illnessAnsweredDate: String
        get() = sp.getString("illnessAnsweredDate", "") ?: ""
        set(v) = sp.edit().putString("illnessAnsweredDate", v).apply()

    var notifyWeekly: Boolean
        get() = sp.getBoolean("notifyWeekly", true)
        set(v) = sp.edit().putBoolean("notifyWeekly", v).apply()

    /** Ultimo commento del modello più veloce agli insight e a quali dati si riferiva. */
    var insightComment: String
        get() = sp.getString("insightComment", "") ?: ""
        set(v) = sp.edit().putString("insightComment", v).apply()
    var insightCommentKey: String
        get() = sp.getString("insightCommentKey", "") ?: ""
        set(v) = sp.edit().putString("insightCommentKey", v).apply()

    var notifyAdvice: Boolean
        get() = sp.getBoolean("notifyAdvice", true)
        set(v) = sp.edit().putBoolean("notifyAdvice", v).apply()

    var notifyBedtime: Boolean
        get() = sp.getBoolean("notifyBedtime", true)
        set(v) = sp.edit().putBoolean("notifyBedtime", v).apply()

    var notifyMorning: Boolean
        get() = sp.getBoolean("notifyMorning", true)
        set(v) = sp.edit().putBoolean("notifyMorning", v).apply()

    /** Orari in minuti dalla mezzanotte. */
    var morningMinute: Int
        get() = sp.getInt("morningMinute", 8 * 60)
        set(v) = sp.edit().putInt("morningMinute", v.coerceIn(0, 1439)).apply()

    var quietStartMinute: Int
        get() = sp.getInt("quietStartMinute", 23 * 60)
        set(v) = sp.edit().putInt("quietStartMinute", v.coerceIn(0, 1439)).apply()

    var quietEndMinute: Int
        get() = sp.getInt("quietEndMinute", 7 * 60)
        set(v) = sp.edit().putInt("quietEndMinute", v.coerceIn(0, 1439)).apply()

    /** Durezza del Coach: 0 (Dolce) - 100 (Spietato). */
    var coachIntensity: Int
        get() = sp.getInt("coachIntensity", CoachStyle.DEFAULT)
        set(v) = sp.edit().putInt("coachIntensity", v.coerceIn(0, 100)).apply()

    var notifyNudge: Boolean
        get() = sp.getBoolean("notifyNudge", true)
        set(v) = sp.edit().putBoolean("notifyNudge", v).apply()

    /** Calendari da leggere (id); null = tutti quelli del telefono. */
    var calendarReadIds: Set<Long>?
        get() = sp.getString("calendarReadIds", null)?.let { s -> s.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet() }
        set(v) = sp.edit().apply { if (v == null) remove("calendarReadIds") else putString("calendarReadIds", v.joinToString(",")) }.apply()

    /** Calendari mostrati nei widget (id); vuoto o assente = nessuno finché non li scegli. */
    var widgetCalendarIds: Set<Long>?
        get() = sp.getString("widgetCalendarIds", null)?.let { s -> s.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet() }
        set(v) = sp.edit().apply { if (v == null) remove("widgetCalendarIds") else putString("widgetCalendarIds", v.joinToString(",")) }.apply()

    /** Calendario dove il Coach può creare eventi; -1 = nessuno. */
    var calendarWriteId: Long
        get() = sp.getLong("calendarWriteId", -1L)
        set(v) = sp.edit().putLong("calendarWriteId", v).apply()

    var workoutFormats: List<WorkoutFormat>
        get() = WorkoutFormats.fromJson(sp.getString("workoutFormats", null))
        set(v) = sp.edit().putString("workoutFormats", WorkoutFormats.toJson(v)).apply()

    /** Id degli eventi creati da Pulse: sono i soli che il Coach può spostare o eliminare. */
    var pulseEventIds: Set<Long>
        get() = sp.getString("pulseEventIds", "").orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
        set(v) = sp.edit().putString("pulseEventIds", v.joinToString(",")).apply()

    var liveModel: String
        get() = sp.getString("liveModel", "").orEmpty()
        set(v) = sp.edit().putString("liveModel", v).apply()

    var photoWarningSeen: Boolean
        get() = sp.getBoolean("photoWarningSeen", false)
        set(v) = sp.edit().putBoolean("photoWarningSeen", v).apply()

    var notifPermissionAsked: Boolean
        get() = sp.getBoolean("notifPermissionAsked", false)
        set(v) = sp.edit().putBoolean("notifPermissionAsked", v).apply()

    var kcalGoal: Int
        get() = sp.getInt("kcalGoal", 2200)
        set(v) = sp.edit().putInt("kcalGoal", v).apply()

    var proteinGoal: Int
        get() = sp.getInt("proteinGoal", 150)
        set(v) = sp.edit().putInt("proteinGoal", v).apply()

    /** Nei giorni di allenamento gli obiettivi di cibo salgono (calorie, carboidrati, proteine). */
    /** Calorie al giorno di «media allenamenti» comprese nell'obiettivo di base (0 se non ci sono o se l'hai scritto tu a mano). */
    var baseSessionKcal: Int
        get() = sp.getInt("baseSessionKcal", 0)
        set(v) = sp.edit().putInt("baseSessionKcal", v.coerceAtLeast(0)).apply()

    /** Ultimo giorno in cui è stata riletta la finestra di 7 giorni (sincronizzazione retroattiva). */
    var retroSyncDay: String
        get() = sp.getString("retroSyncDay", "") ?: ""
        set(v) = sp.edit().putString("retroSyncDay", v).apply()

    /**
     * Extra giornaliero per l'allenamento dalle calorie stimate dall'orologio. Spento di base: il Fitbit Air può
     * sottostimarle molto con i pesi, quindi l'obiettivo include la media degli allenamenti e basta.
     */
    var adaptiveGoals: Boolean
        get() = sp.getBoolean("adaptiveGoals", false)
        set(v) = sp.edit().putBoolean("adaptiveGoals", v).apply()

    var carbsGoal: Int
        get() = sp.getInt("carbsGoal", 250)
        set(v) = sp.edit().putInt("carbsGoal", v).apply()

    var fatGoal: Int
        get() = sp.getInt("fatGoal", 70)
        set(v) = sp.edit().putInt("fatGoal", v).apply()

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboardingDone", false)
        set(v) = sp.edit().putBoolean("onboardingDone", v).apply()

    /** "female", "male" oppure "unspecified". */
    var sex: String
        get() = sp.getString("sex", "unspecified") ?: "unspecified"
        set(v) = sp.edit().putString("sex", v).apply()

    /** 0 = non indicata. */
    var heightCm: Int
        get() = sp.getInt("heightCm", 0)
        set(v) = sp.edit().putInt("heightCm", v).apply()

    /** 0 = non indicato. */
    var weightKg: Float
        get() = sp.getFloat("weightKg", 0f)
        set(v) = sp.edit().putFloat("weightKg", v).apply()

    /** "health", "performance", "lose" oppure "gain". */
    var goal: String
        get() = sp.getString("goal", "health") ?: "health"
        set(v) = sp.edit().putString("goal", v).apply()

    /** Le domande iniziali sugli obiettivi sono state completate. */
    /** L'interruttore degli obiettivi che seguono l'allenamento è mai stato toccato (o scritto dal setup)? */
    val adaptiveGoalsTouched: Boolean get() = sp.contains("adaptiveGoals")

    /** Giorni (AAAA-MM-GG) in cui il fabbisogno osservato aveva confidenza alta. */
    var tdeeHighDays: Set<String>
        get() = sp.getStringSet("tdeeHighDays", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("tdeeHighDays", v).apply()

    /** Aggiornamenti applicati al fabbisogno: «AAAA-MM-GG:kcal». */
    var tdeeApplied: Set<String>
        get() = sp.getStringSet("tdeeApplied", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("tdeeApplied", v).apply()

    /** Fabbisogno di riferimento dopo gli aggiornamenti (0 = quello calcolato dal profilo). */
    var tdeeReference: Int
        get() = sp.getInt("tdeeReference", 0)
        set(v) = sp.edit().putInt("tdeeReference", v).apply()

    /** Avviso una tantum sul nuovo obiettivo che include già la media degli allenamenti. */
    var adaptiveNoticeSeen: Boolean
        get() = sp.getBoolean("adaptiveNoticeSeen", false)
        set(v) = sp.edit().putBoolean("adaptiveNoticeSeen", v).apply()

    var setupDone: Boolean
        get() = sp.getBoolean("setupDone", false)
        set(v) = sp.edit().putBoolean("setupDone", v).apply()

    /** "lose", "maintain" oppure "gain". */
    var goalDirection: String
        get() = sp.getString("goalDirection", "maintain") ?: "maintain"
        set(v) = sp.edit().putString("goalDirection", v).apply()

    /** "slow", "normal" oppure "fast". */
    var goalPace: String
        get() = sp.getString("goalPace", "normal") ?: "normal"
        set(v) = sp.edit().putString("goalPace", v).apply()

    /** Come ti muovi fuori dagli allenamenti: "low", "mid" oppure "high". */
    var activityLevel: String
        get() = sp.getString("activityLevel", "mid") ?: "mid"
        set(v) = sp.edit().putString("activityLevel", v).apply()

    var sessionsPerWeek: Int
        get() = sp.getInt("sessionsPerWeek", 3)
        set(v) = sp.edit().putInt("sessionsPerWeek", v.coerceIn(0, 14)).apply()

    /** Orari abituali di sonno, in minuti dalla mezzanotte. */
    var bedtimeMinute: Int
        get() = sp.getInt("bedtimeMinute", 23 * 60 + 30)
        set(v) = sp.edit().putInt("bedtimeMinute", v.coerceIn(0, 1439)).apply()

    var wakeMinute: Int
        get() = sp.getInt("wakeMinute", 7 * 60)
        set(v) = sp.edit().putInt("wakeMinute", v.coerceIn(0, 1439)).apply()

    /** Sveglia per giorno della settimana; finché non la tocchi vale [wakeMinute] tutti i giorni. */
    var wakeSchedule: WakeSchedule
        get() = WakeSchedule.decode(sp.getString("wakeWeek", null), sp.getString("wakeOverride", null), wakeMinute)
        set(v) = sp.edit().putString("wakeWeek", v.encodeWeek()).putString("wakeOverride", v.encodeOverride()).apply()

    /** Cambiando la sveglia dalla configurazione guidata, i giorni programmati la seguono. */
    fun changeUsualWake(min: Int) {
        val old = wakeSchedule
        if (min != wakeMinute && sp.contains("wakeWeek")) wakeSchedule = old.copy(week = old.week.map { it?.let { min } })
        wakeMinute = min
    }

    /** Cose stabili su di te che il Coach tiene sempre presenti (sport, attrezzatura, orari, impegni). */
    var who: List<WhoItem>
        get() = WhoCats.fromJson(sp.getString("whoJson", null))
        set(v) = sp.edit().putString("whoJson", WhoCats.toJson(v)).apply()

    /** Quanti giorni di storico importare da Health Connect. */
    var historyImportDays: Int
        get() = sp.getInt("historyImportDays", 90)
        set(v) = sp.edit().putInt("historyImportDays", v).apply()

    /** L'importazione è arrivata in fondo: non va ripresa a ogni aggiornamento. Si azzera quando la si fa ripartire. */
    var historyImportDone: Boolean
        get() = sp.getBoolean("historyImportDone", false)
        set(v) = sp.edit().putBoolean("historyImportDone", v).apply()

    /** Giorno più vecchio già importato (l'importazione procede dal più recente al più vecchio). */
    var historyOldestDone: String?
        get() = sp.getString("historyOldestDone", null)
        set(v) = sp.edit().apply { if (v == null) remove("historyOldestDone") else putString("historyOldestDone", v) }.apply()

    /** "auto", "dark", "amoled", "light" oppure "dynamic". */
    var themeMode: String
        get() = when (val v = sp.getString("themeMode", "auto") ?: "auto") {
            "auto", "light", "dark" -> v
            "amoled" -> "dark"
            else -> "auto"
        }
        set(v) = sp.edit().putString("themeMode", v).apply()

    /** Nero puro nel modo scuro. Chi usava il vecchio tema "amoled" lo ritrova attivo. */
    var amoled: Boolean
        get() = sp.getBoolean("amoled", sp.getString("themeMode", "auto") == "amoled")
        set(v) = sp.edit().putBoolean("amoled", v).apply()

    /** Colore del tema (vedi Accents). */
    var accentKey: String
        get() = sp.getString("accentKey", "indigo") ?: "indigo"
        set(v) = sp.edit().putString("accentKey", v).apply()

    /** Registra da solo gli allenamenti trovati nel calendario quando finiscono. */
    var calendarAuto: Boolean
        get() = sp.getBoolean("calendarAuto", true)
        set(v) = sp.edit().putBoolean("calendarAuto", v).apply()

    /** Parole che nel titolo di un evento lo fanno riconoscere come allenamento (vuoto = elenco di base). */
    var calendarKeywords: String
        get() = sp.getString("calendarKeywords", "") ?: ""
        set(v) = sp.edit().putString("calendarKeywords", v).apply()

    /** Parole che escludono un evento dalla registrazione. Mai scelte: con Hevy collegato parte da «palestra» (le sedute arrivano da Hevy), senza resta vuoto. */
    var calendarExclude: String
        get() = sp.getString("calendarExclude", null) ?: if (hevyKey.isNotBlank()) "palestra" else ""
        set(v) = sp.edit().putString("calendarExclude", v).apply()

    var workoutKinds: List<WorkoutKind>
        get() = WorkoutKinds.kindsFromJson(sp.getString("workoutKinds", null))
        set(v) = sp.edit().putString("workoutKinds", WorkoutKinds.kindsToJson(v)).apply()

    var kindRules: List<KindRule>
        get() = WorkoutKinds.rulesFromJson(sp.getString("kindRules", null))
        set(v) = sp.edit().putString("kindRules", WorkoutKinds.rulesToJson(v)).apply()

    /** Tipo scelto dall'utente per ogni allenamento (id → nome del tipo, oppure "-" per nessuno). */
    var kindAssign: Map<String, String>
        get() = WorkoutKinds.assignFromJson(sp.getString("kindAssign", null))
        set(v) = sp.edit().putString("kindAssign", WorkoutKinds.assignToJson(v)).apply()

    /** Se vero, il Coach vede i malanni e il diario (vengono inviati al modello insieme agli altri dati). */
    var coachSeesHealth: Boolean
        get() = sp.getBoolean("coachSeesHealth", true)
        set(v) = sp.edit().putBoolean("coachSeesHealth", v).apply()

    /** Se vero, sforzo e Recupero usano il motore di calibrazione v2 (per categoria); se falso, solo la vecchia calibrazione. */
    var calibrationV2Active: Boolean
        get() = sp.getBoolean("calibrationV2Active", true)
        set(v) = sp.edit().putBoolean("calibrationV2Active", v).apply()

    /** Per categoria, il momento dell'ultimo azzeramento: i voti precedenti non contano più (restano salvati). */
    var calibrationResets: Map<String, Long>
        get() = (sp.getString("calibrationResets", "") ?: "").split(';').mapNotNull { p ->
            val i = p.indexOf(':')
            if (i <= 0) null else p.substring(0, i) to (p.substring(i + 1).toLongOrNull() ?: return@mapNotNull null)
        }.toMap()
        set(v) = sp.edit().putString("calibrationResets", v.entries.joinToString(";") { "${it.key}:${it.value}" }).apply()

    /** Consigli di recupero: subito dopo un allenamento e la sera all'ora scelta (21:30 di default). */
    var notifyRecoveryAfter: Boolean
        get() = sp.getBoolean("notifyRecoveryAfter", true)
        set(v) = sp.edit().putBoolean("notifyRecoveryAfter", v).apply()

    var notifyRecoveryEvening: Boolean
        get() = sp.getBoolean("notifyRecoveryEvening", true)
        set(v) = sp.edit().putBoolean("notifyRecoveryEvening", v).apply()

    var recoveryEveningMinute: Int
        get() = sp.getInt("recoveryEveningMinute", RecoveryNudges.DEFAULT_EVENING_MIN)
        set(v) = sp.edit().putInt("recoveryEveningMinute", v.coerceIn(0, 1439)).apply()

    /** Il timer guidato imposta anche il timer dell'app Orologio del telefono. */
    var phoneTimer: Boolean
        get() = sp.getBoolean("phoneTimer", true)
        set(v) = sp.edit().putBoolean("phoneTimer", v).apply()

    var notifyHealthDiary: Boolean
        get() = sp.getBoolean("notifyHealthDiary", true)
        set(v) = sp.edit().putBoolean("notifyHealthDiary", v).apply()

    var diaryMinute: Int
        get() = sp.getInt("diaryMinute", 20 * 60)
        set(v) = sp.edit().putInt("diaryMinute", v.coerceIn(0, 1439)).apply()

    var notifyHealthVerify: Boolean
        get() = sp.getBoolean("notifyHealthVerify", true)
        set(v) = sp.edit().putBoolean("notifyHealthVerify", v).apply()

    /** Ogni quante ore si ripete la notifica di verifica (1–12). */
    var verifyHours: Int
        get() = sp.getInt("verifyHours", 2)
        set(v) = sp.edit().putInt("verifyHours", v.coerceIn(1, 12)).apply()

    var notifyKinds: Boolean
        get() = sp.getBoolean("notifyKinds", true)
        set(v) = sp.edit().putBoolean("notifyKinds", v).apply()

    var calendarEnabled: Boolean
        get() = sp.getBoolean("calendarEnabled", false)
        set(v) = sp.edit().putBoolean("calendarEnabled", v).apply()

    // ---- Chiavi API (più account) ----

    private class KeyRecord(val id: String, var name: String, var enc: String)

    private fun loadKeyRecords(): MutableList<KeyRecord> {
        val json = secureSp.getString(KEYS_JSON, null)
        if (json != null) {
            return runCatching {
                val arr = org.json.JSONArray(json)
                (0 until arr.length()).map { arr.getJSONObject(it).let { o -> KeyRecord(o.getString("id"), o.getString("name"), o.getString("enc")) } }
            }.getOrDefault(emptyList()).toMutableList()
        }
        // Prima volta: porta la vecchia chiave singola nell'elenco come "Account A".
        val legacy = readGeminiKey()
        val list = mutableListOf<KeyRecord>()
        if (legacy.isNotBlank()) {
            val enc = runCatching { apiKeyCipher.encrypt(legacy) }.getOrNull()
            if (enc != null) {
                list += KeyRecord("k1", "Account A", enc)
                if (saveKeyRecords(list)) secureSp.edit().remove(ENCRYPTED_API_KEY).commit()
            }
        }
        return list
    }

    private fun saveKeyRecords(list: List<KeyRecord>): Boolean {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(org.json.JSONObject().put("id", it.id).put("name", it.name).put("enc", it.enc)) }
        return secureSp.edit().putString(KEYS_JSON, arr.toString()).commit()
    }

    val keyEntries: List<ApiKeyEntry> get() = loadKeyRecords().map { ApiKeyEntry(it.id, it.name) }

    fun apiKeyFor(id: String): String =
        loadKeyRecords().firstOrNull { it.id == id }?.let { runCatching { apiKeyCipher.decrypt(it.enc) }.getOrDefault("") }.orEmpty()

    /** Chiave della prima voce (per i controlli "c'è una chiave?" e la diagnostica). */
    val geminiKey: String get() = keyEntries.firstOrNull()?.let { apiKeyFor(it.id) }.orEmpty()

    /** Aggiunge (id nullo) o aggiorna una chiave. Restituisce l'id, o null se non si riesce a cifrarla. */
    fun saveKey(id: String?, name: String, value: String?): String? {
        val list = loadKeyRecords()
        val existing = id?.let { i -> list.firstOrNull { it.id == i } }
        val enc = if (value != null) runCatching { apiKeyCipher.encrypt(value.trim()) }.getOrNull() ?: return null else existing?.enc ?: return null
        val cleanName = name.trim().ifBlank { "Account ${'A' + list.size}" }
        val target = existing ?: KeyRecord("k${System.currentTimeMillis()}", cleanName, enc).also { list += it }
        target.name = cleanName
        target.enc = enc
        return if (saveKeyRecords(list)) target.id else null
    }

    fun removeKey(id: String) {
        val list = loadKeyRecords()
        list.removeAll { it.id == id }
        saveKeyRecords(list)
    }

    // ---- Modelli e instradamento ----

    var models: List<ModelEntry>
        get() = ModelCatalog.fromJson(sp.getString("modelsJson", null)) ?: legacyModels()
        set(v) = sp.edit().putString("modelsJson", ModelCatalog.toJson(v)).apply()

    private fun legacyModels(): List<ModelEntry> {
        val legacy = sp.getString("geminiModel", null)?.trim()?.removePrefix("models/").orEmpty()
        val base = ModelCatalog.defaults
        return if (legacy.isNotEmpty() && base.none { it.id == legacy }) {
            base + (ModelCatalog.byId(legacy) ?: ModelEntry(legacy, legacy, ModelLimits(0, 0, 0), Tier.guess(legacy)))
        } else base
    }

    /** Il modello in cima all'elenco. */
    val geminiModel: String get() = models.firstOrNull()?.id ?: ModelCatalog.defaults.first().id

    /** Tipi di recupero aggiunti dall'utente (oltre ai predefiniti) e preferiti, uno per riga. */
    var recoveryCustomTypes: List<String>
        get() = sp.getString("recoveryCustomTypes", "").orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = sp.edit().putString("recoveryCustomTypes", v.joinToString("\n")).apply()

    var recoveryFavourites: List<String>
        get() = sp.getString("recoveryFavourites", "").orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = sp.edit().putString("recoveryFavourites", v.joinToString("\n")).apply()

    /** Allenamenti nascosti perché doppioni di un altro, scelti dall'utente. */
    var hiddenWorkouts: Set<String>
        get() = sp.getStringSet("hiddenWorkouts", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("hiddenWorkouts", v.toSet()).apply()

    /** Muscoli scelti dall'utente per gli allenamenti senza pesi (id allenamento → gruppi). */
    var muscleOverrides: String
        get() = sp.getString("muscleOverrides", "").orEmpty()
        set(v) = sp.edit().putString("muscleOverrides", v).apply()

    /** Chiave API di Hevy, cifrata come quelle di Gemini. */
    var hevyKey: String
        get() = secureSp.getString("hevyKeyEnc", null)?.let { runCatching { apiKeyCipher.decrypt(it) }.getOrNull() }.orEmpty()
        set(v) {
            if (v.isBlank()) secureSp.edit().remove("hevyKeyEnc").commit()
            else runCatching { apiKeyCipher.encrypt(v.trim()) }.getOrNull()?.let { secureSp.edit().putString("hevyKeyEnc", it).commit() }
        }

    /** Quando Hevy è stato sincronizzato l'ultima volta (millisecondi); 0 = mai. */
    var hevyLastSyncMs: Long
        get() = sp.getLong("hevyLastSyncMs", 0L)
        set(v) = sp.edit().putLong("hevyLastSyncMs", v).apply()

    /** Ora del riepilogo settimanale della domenica (minuti dalla mezzanotte). */
    var weeklyMinute: Int
        get() = sp.getInt("weeklyMinute", 19 * 60)
        set(v) = sp.edit().putInt("weeklyMinute", v.coerceIn(0, 1439)).apply()

    /** Cosa scrivere su Health Connect quando lo registri in Pulse (gli allenamenti si scrivono quando confermi). */
    var hcWriteWeight: Boolean
        get() = sp.getBoolean("hcWriteWeight", false)
        set(v) = sp.edit().putBoolean("hcWriteWeight", v).apply()
    var hcWriteWater: Boolean
        get() = sp.getBoolean("hcWriteWater", false)
        set(v) = sp.edit().putBoolean("hcWriteWater", v).apply()
    var hcWriteFood: Boolean
        get() = sp.getBoolean("hcWriteFood", false)
        set(v) = sp.edit().putBoolean("hcWriteFood", v).apply()

    /** Coppie di allenamenti già esaminate (chiavi di [WorkoutDuplicates.pairKey]): non si chiede più. */
    var decidedPairs: Set<String>
        get() = sp.getStringSet("decidedPairs", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("decidedPairs", v.toSet()).apply()

    /** Risposte sulle pause di sonno dubbie: chiave della pausa → [SleepDoubt.AWAKE] o [SleepDoubt.SEPARATE]. */
    var sleepGapAnswers: Map<String, String>
        get() = (sp.getStringSet("sleepGapAnswers", emptySet()) ?: emptySet()).associate { it.substringBefore('=') to it.substringAfter('=') }
        set(v) = sp.edit().putStringSet("sleepGapAnswers", v.map { "${it.key}=${it.value}" }.toSet()).apply()

    /** Pause di sonno recenti in attesa di risposta, dalla più vecchia. */
    var sleepDoubts: List<SleepDoubt>
        get() = (sp.getStringSet("sleepDoubts", emptySet()) ?: emptySet()).mapNotNull { SleepDoubt.decode(it) }.sortedBy { it.secondStart }
        set(v) = sp.edit().putStringSet("sleepDoubts", v.map { it.encode() }.toSet()).apply()

    var googleSpo2On: Boolean
        get() = sp.getBoolean("googleSpo2On", false)
        set(v) = sp.edit().putBoolean("googleSpo2On", v).apply()

    var googleSpo2Status: String
        get() = sp.getString("googleSpo2Status", "") ?: ""
        set(v) = sp.edit().putString("googleSpo2Status", v).apply()

    var googleHealthOn: Boolean
        get() = sp.getBoolean("googleHealthOn", false)
        set(v) = sp.edit().putBoolean("googleHealthOn", v).apply()

    /** Ultime sessioni lette da Google Health (vedi [GoogleSleep]). */
    var googleSleep: String
        get() = sp.getString("googleSleep", "") ?: ""
        set(v) = sp.edit().putString("googleSleep", v).apply()

    /** Per la diagnostica: esito dell'ultima lettura e nomi dei campi ricevuti, senza dati personali. */
    var googleHealthStatus: String
        get() = sp.getString("googleHealthStatus", "") ?: ""
        set(v) = sp.edit().putString("googleHealthStatus", v).apply()

    /** Mostra nella pagina Sonno il campo per annotare il punteggio di Google. */
    var googleScoreField: Boolean
        get() = sp.getBoolean("googleScoreField", true)
        set(v) = sp.edit().putBoolean("googleScoreField", v).apply()

    /** Punteggi di Google annotati dall'utente (vedi [ScoreNote]). */
    var googleScores: String
        get() = sp.getString("googleScores", "") ?: ""
        set(v) = sp.edit().putString("googleScores", v).apply()

    /** Livello scelto con lo slider della chat: 0 Veloce, 1 Normale, 2 Pro. Resta quello finché non lo cambi tu. */
    var coachLevel: Int
        get() = sp.getInt("coachLevel", Tier.FAST).coerceIn(Tier.FAST, Tier.PRO)
        set(v) = sp.edit().putInt("coachLevel", v.coerceIn(Tier.FAST, Tier.PRO)).apply()

    /** Prima dell'invio, in Veloce, suggerisce il livello Normale se la richiesta sembra difficile. */
    var levelSuggestion: Boolean
        get() = sp.getBoolean("levelSuggestion", true)
        set(v) = sp.edit().putBoolean("levelSuggestion", v).apply()

    /** Solo per la migrazione dalla vecchia chiave singola. */
    private fun readGeminiKey(): String {
        val encrypted = secureSp.getString(ENCRYPTED_API_KEY, null)
        if (!encrypted.isNullOrBlank()) {
            val plaintext = runCatching { apiKeyCipher.decrypt(encrypted) }.getOrDefault("")
            if (plaintext.isNotEmpty()) sp.edit().remove(LEGACY_API_KEY).commit()
            return plaintext
        }

        // Upgrade path: encrypt the old SharedPreferences value before removing it.
        val legacy = sp.getString(LEGACY_API_KEY, null).orEmpty()
        if (legacy.isBlank()) return ""
        return runCatching {
            val saved = secureSp.edit().putString(ENCRYPTED_API_KEY, apiKeyCipher.encrypt(legacy)).commit()
            if (!saved) return ""
            sp.edit().remove(LEGACY_API_KEY).commit()
            legacy
        }.getOrDefault("")
    }

    var maxHrOverride: Int?
        get() = sp.getInt("maxHrOverride", 0).takeIf { it in 100..240 }
        set(value) {
            if (value == null) {
                sp.edit().remove("maxHrOverride").apply()
            } else {
                sp.edit().putInt("maxHrOverride", value.coerceIn(100, 240)).apply()
            }
        }

    val maxHr: Int get() = maxHrOverride ?: Scores.estimatedMaxHr(age)

    private companion object {
        const val ENCRYPTED_API_KEY = "geminiKeyEncrypted"
        const val LEGACY_API_KEY = "geminiKey"
        const val KEYS_JSON = "geminiKeysJson"
    }
}
