package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object FeedbackKind {
    const val MORNING = "MORNING"
    const val WORKOUT = "WORKOUT"
    const val SLEEP = "SLEEP"
    const val DOMS = "DOMS"
}

object FeedbackStatus {
    const val OPEN = "OPEN"
    const val ANSWERED = "ANSWERED"
    const val SKIPPED = "SKIPPED"
    const val EXPIRED = "EXPIRED"
    const val DONE_ELSEWHERE = "DONE_ELSEWHERE"
}

/** Quanto tempo dedicato oggi e cosa si può ancora chiedere. */
data class FeedbackBudgetView(val answeredToday: Int, val secondsToday: Int, val remainingItems: Int, val remainingSeconds: Int)

/**
 * Regole pure della coda: creazione delle domande, scadenze, tetto giornaliero (10 domande e 5 minuti),
 * ordine. Nessun accesso a database, orologio o preferenze.
 */
object FeedbackQueue {
    const val MAX_ITEMS_PER_DAY = 10
    const val MAX_SECONDS_PER_DAY = 300
    const val FORMULA_VERSION = 1
    const val CALIBRATION_VERSION = 1

    /** Un voto all'allenamento si può dare entro 24 ore dalla fine: dopo, la percezione non è più affidabile. */
    const val WORKOUT_TTL_MS = 24L * 3600 * 1000

    /** Prima di questi minuti dalla fine l'utente sta ancora recuperando fiato: non si chiede. */
    const val WORKOUT_DELAY_MIN = 10L

    /** Priorità: mattino e dopo allenamento passano avanti agli altri tipi. */
    const val PRIORITY_MORNING = 80
    const val PRIORITY_WORKOUT = 70
    const val PRIORITY_SLEEP = 60
    const val PRIORITY_DOMS = 50
    const val MAX_DOMS_VISIBLE = 2
    /** Giorni dopo l'allenamento in cui si segue il dolore, mattina e sera, finché non passa. */
    const val DOMS_DAYS = 4L
    /** Sotto queste serie efficaci sul muscolo principale non si chiede il dolore: il carico è troppo piccolo per dire qualcosa. */
    const val DOMS_MIN_SETS = 3.0
    const val ESTIMATED_SECONDS_RATING = 10

    fun endOfDayMs(date: LocalDate, zone: ZoneId): Long = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun morningKey(date: LocalDate) = "morning:$date"
    fun domsKey(workoutId: String) = "doms:$workoutId"

    /** La fascia (mattina o sera) in corso: quando è cominciata e quando inizia la prossima. */
    data class DomsSlot(val date: LocalDate, val evening: Boolean, val startMs: Long, val nextMs: Long)

    fun domsSlot(nowMs: Long, morningMin: Int, eveningMin: Int, zone: ZoneId): DomsSlot {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val times = listOf(morningMin, eveningMin).distinct().sorted()
        val starts = (-1L..1L).flatMap { d ->
            val date = today.plusDays(d)
            times.mapIndexed { i, m -> Triple(date, i > 0, date.atTime(m / 60, m % 60).atZone(zone).toInstant().toEpochMilli()) }
        }
        val current = starts.last { it.third <= nowMs }
        return DomsSlot(current.first, current.second, current.third, starts.first { it.third > nowMs }.third)
    }

    /**
     * Dolore muscolare: una sola domanda per muscolo, per i muscoli più lavorati di ogni allenamento, mattina e sera
     * dal giorno dopo, finché rispondi 0 o 1 o passano [DOMS_DAYS] giorni. La domanda vale per tutti gli allenamenti
     * fatti prima che il muscolo recuperasse. Non si chiede se il muscolo è fermo per un infortunio (per quello c'è la
     * sezione Salute).
     */
    fun planDoms(
        loads: List<MuscleLoad>, blockedMuscles: Set<String>, answers: List<DomsAnswer>, nowMs: Long,
        morningMin: Int, eveningMin: Int, zone: ZoneId,
    ): List<FeedbackItemEntity> {
        val slot = domsSlot(nowMs, morningMin, eveningMin, zone)
        val known = loads.filter { it.workoutId != null }
        fun dayOf(l: MuscleLoad) = Instant.ofEpochMilli(l.endMs).atZone(zone).toLocalDate()
        fun eligible(l: MuscleLoad) = dayOf(l).let { slot.date.isAfter(it) && !slot.date.isAfter(it.plusDays(DOMS_DAYS)) }
        val muscles = known.filter(::eligible).mapNotNull { l ->
            l.sets.filterKeys { it !in blockedMuscles }.maxByOrNull { it.value }?.takeIf { it.value >= DOMS_MIN_SETS }?.key
        }.distinct()
        val when_ = java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.ITALIAN)
        return muscles.mapNotNull { muscle ->
            // La stima senza fattore personale: è quella contro cui il fattore impara.
            val windows = MuscleRecovery.timeline(known, muscle)
            val anchor = windows.filter { eligible(it.load) }.maxByOrNull { it.load.endMs } ?: return@mapNotNull null
            val block = windows.filter { it.block == anchor.block }
            val end = block.maxOf { it.load.endMs }
            if (answers.any { it.muscle == muscle && it.soreness <= DomsInfo.GONE && it.timeMs >= end }) return@mapNotNull null
            val id = block.first().load.workoutId ?: return@mapNotNull null
            val needed = (block.maxOf { it.readyAtMs } - end) / 3_600_000.0
            val total = block.sumOf { it.load.sets.getValue(muscle) }
            val sports = block.groupBy { it.load.sport }
                .map { (k, v) -> jsonString(k) + ":" + "%.3f".format(java.util.Locale.US, v.sumOf { it.load.sets.getValue(muscle) } / total) }
            val titles = block.joinToString(", ") { it.load.label + " (" + when_.format(dayOf(it.load)) + ")" }
            val key = "doms:$muscle:${slot.date}:" + if (slot.evening) "sera" else "mattina"
            FeedbackItemEntity(
                id = "fb-$key", kind = FeedbackKind.DOMS, category = "MUSCOLO:$muscle", sourceId = id,
                createdAt = nowMs, dueAt = slot.startMs, expiresAt = slot.nextMs, status = FeedbackStatus.OPEN,
                priority = PRIORITY_DOMS, estimatedSeconds = ESTIMATED_SECONDS_RATING, dedupeKey = key,
                formulaVersion = FORMULA_VERSION, calibrationVersion = CALIBRATION_VERSION,
                contextJson = "{\"workoutId\":${jsonString(id)},\"title\":${jsonString(titles)},\"muscle\":\"$muscle\",\"sets\":${"%.1f".format(java.util.Locale.US, total)}," +
                    "\"endMs\":$end,\"needH\":${"%.2f".format(java.util.Locale.US, needed)},\"sports\":{${sports.joinToString(",")}}}",
                answeredAt = null, answerJson = null, skipReason = null, coachProposalId = null, snoozedUntil = 0L,
            )
        }
    }

    fun sleepKey(date: LocalDate) = "sleep:$date"

    /**
     * «Com'è stato il sonno?»: una volta al giorno, solo dopo una notte registrata che è finita oggi, dopo le 5.
     * La risposta resta nel registro delle domande (analisi in prova): non cambia il punteggio del sonno.
     */
    fun planSleep(today: LocalDate, sleepEnd: java.time.Instant?, asleepMin: Int?, score: Int?, nowMs: Long, zone: ZoneId): FeedbackItemEntity? {
        if (sleepEnd == null || (asleepMin ?: 0) <= 0) return null
        if (sleepEnd.atZone(zone).toLocalDate() != today) return null
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        if (nowMs < start + 5L * 3600 * 1000) return null
        return FeedbackItemEntity(
            id = "fb-" + sleepKey(today), kind = FeedbackKind.SLEEP, category = "SONNO", sourceId = today.toString(),
            createdAt = nowMs, dueAt = start, expiresAt = endOfDayMs(today, zone), status = FeedbackStatus.OPEN,
            priority = PRIORITY_SLEEP, estimatedSeconds = ESTIMATED_SECONDS_RATING, dedupeKey = sleepKey(today),
            formulaVersion = FORMULA_VERSION, calibrationVersion = CALIBRATION_VERSION,
            contextJson = "{\"date\":\"$today\",\"asleepMin\":$asleepMin,\"score\":${score ?: "null"}}",
            answeredAt = null, answerJson = null, skipReason = null, coachProposalId = null, snoozedUntil = 0L,
        )
    }
    private val dayFmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ITALIAN)
    private val timeFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ITALIAN)

    /** «Notte tra mer 23 dic e gio 24 dic»: la notte si indica con la sera prima e il giorno del risveglio. */
    fun nightText(wake: LocalDate): String = "Notte tra ${dayFmt.format(wake.minusDays(1))} e ${dayFmt.format(wake)}"

    /** La notte con l'orario: «Notte tra mer 23 dic e gio 24 dic · 23:40–07:10». */
    fun nightText(start: Instant, end: Instant, zone: ZoneId): String =
        nightText(end.atZone(zone).toLocalDate()) + " · ${timeFmt.format(start.atZone(zone))}–${timeFmt.format(end.atZone(zone))}"

    /** A quando si riferisce una domanda in coda; null se non si può ricavare. */
    fun whenText(item: FeedbackItemEntity, zone: ZoneId): String? {
        fun date() = runCatching { LocalDate.parse(item.sourceId) }.getOrNull()
        fun day(ms: Long) = dayFmt.format(Instant.ofEpochMilli(ms).atZone(zone))
        fun workout(endMs: Long) = "Allenamento di ${day(endMs)}, finito alle ${timeFmt.format(Instant.ofEpochMilli(endMs).atZone(zone))}"
        return when (item.kind) {
            FeedbackKind.SLEEP -> date()?.let { nightText(it) }
            FeedbackKind.MORNING -> date()?.let { dayFmt.format(it) }
            // Per l'allenamento «dueAt» è il momento in cui è finito.
            FeedbackKind.WORKOUT -> workout(item.dueAt)
            FeedbackKind.DOMS -> Regex("\"endMs\":(\\d+)").find(item.contextJson)?.let { workout(it.groupValues[1].toLong()) }
            else -> null
        }
    }

    /**
     * Domanda aperta da non fare perché riguarda giorni di malessere. Il dolore muscolare non si chiede nemmeno per
     * allenamenti precedenti finché dura il malessere.
     */
    fun skippedWhenSick(item: FeedbackItemEntity, sick: SickDays, today: LocalDate, zone: ZoneId): Boolean = when (item.kind) {
        FeedbackKind.MORNING, FeedbackKind.SLEEP -> runCatching { LocalDate.parse(item.sourceId) }.getOrNull()?.let { it in sick } == true
        // Per l'allenamento «dueAt» è il momento in cui è finito.
        FeedbackKind.WORKOUT -> sick.contains(item.dueAt, zone)
        FeedbackKind.DOMS -> today in sick ||
            Regex("\"endMs\":(\\d+)").find(item.contextJson)?.let { sick.contains(it.groupValues[1].toLong(), zone) } == true
        else -> false
    }

    /** La risposta da salvare: il voto e, se c'è, la nota scritta sotto. */
    fun answerJson(rating: Int, note: String): String = org.json.JSONObject()
        .put("rating", rating)
        .apply { if (note.isNotBlank()) put("note", note.trim()) }
        .toString()

    /** La nota di una risposta salvata, se ce n'è una. */
    fun noteOf(answerJson: String?): String? =
        answerJson?.let { runCatching { org.json.JSONObject(it).optString("note") }.getOrNull() }?.takeIf { it.isNotBlank() }

    fun workoutKey(workoutId: String) = "workout:$workoutId"

    /** La domanda del mattino: una al giorno, scade a fine giornata, non c'è se il voto è già stato dato. */
    fun planMorning(today: LocalDate, alreadyRated: Boolean, nowMs: Long, zone: ZoneId): FeedbackItemEntity? {
        if (alreadyRated) return null
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        // Prima delle 5 non si chiede: la persona sta ancora dormendo.
        if (nowMs < start + 5L * 3600 * 1000) return null
        return FeedbackItemEntity(
            id = "fb-" + morningKey(today), kind = FeedbackKind.MORNING, category = "RECUPERO", sourceId = today.toString(),
            createdAt = nowMs, dueAt = start, expiresAt = endOfDayMs(today, zone), status = FeedbackStatus.OPEN,
            priority = PRIORITY_MORNING, estimatedSeconds = ESTIMATED_SECONDS_RATING, dedupeKey = morningKey(today),
            formulaVersion = FORMULA_VERSION, calibrationVersion = CALIBRATION_VERSION,
            contextJson = "{\"date\":\"$today\"}", answeredAt = null, answerJson = null, skipReason = null,
            coachProposalId = null, snoozedUntil = 0L,
        )
    }

    /** Una domanda per ogni allenamento finito da almeno 10 minuti e da meno di 24 ore, senza voto e con sforzo almeno 1. */
    fun planWorkouts(workouts: List<WorkoutItem>, ratedIds: Set<String>, nowMs: Long): List<FeedbackItemEntity> =
        workouts.filter { it.id !in ratedIds && it.standardStrain >= 1.0 }.mapNotNull { w ->
            val end = w.end.toEpochMilli()
            if (end > nowMs - WORKOUT_DELAY_MIN * 60_000) return@mapNotNull null
            if (end + WORKOUT_TTL_MS <= nowMs) return@mapNotNull null
            FeedbackItemEntity(
                id = "fb-" + workoutKey(w.id), kind = FeedbackKind.WORKOUT, category = workoutCategory(w), sourceId = w.id,
                createdAt = nowMs, dueAt = end, expiresAt = end + WORKOUT_TTL_MS, status = FeedbackStatus.OPEN,
                priority = PRIORITY_WORKOUT, estimatedSeconds = ESTIMATED_SECONDS_RATING, dedupeKey = workoutKey(w.id),
                formulaVersion = FORMULA_VERSION, calibrationVersion = CALIBRATION_VERSION,
                contextJson = "{\"title\":${jsonString(w.title)},\"strain\":${"%.1f".format(java.util.Locale.US, w.standardStrain)}}",
                answeredAt = null, answerJson = null, skipReason = null, coachProposalId = null, snoozedUntil = 0L,
            )
        }

    /** Categoria per la calibrazione per sport (passi 5-6): per ora solo un'etichetta. */
    fun workoutCategory(w: WorkoutItem): String = "ALLENAMENTO"

    fun budget(row: FeedbackDailyBudgetEntity?): FeedbackBudgetView {
        val answered = row?.answeredCount ?: 0
        val seconds = row?.estimatedSeconds ?: 0
        return FeedbackBudgetView(
            answered, seconds,
            (MAX_ITEMS_PER_DAY - answered).coerceAtLeast(0), (MAX_SECONDS_PER_DAY - seconds).coerceAtLeast(0),
        )
    }

    /**
     * Le domande da mostrare adesso: aperte, non scadute, non rimandate, nell'ordine scadenza più vicina,
     * priorità, più recente; si fermano quando finiscono le 10 domande o i 5 minuti del giorno.
     */
    fun visible(open: List<FeedbackItemEntity>, budgetRow: FeedbackDailyBudgetEntity?, nowMs: Long): List<FeedbackItemEntity> {
        val b = budget(budgetRow)
        var items = b.remainingItems
        var seconds = b.remainingSeconds
        val out = ArrayList<FeedbackItemEntity>()
        var doms = 0
        open.filter { it.status == FeedbackStatus.OPEN && it.dueAt <= nowMs && it.expiresAt > nowMs && it.snoozedUntil <= nowMs }
            .sortedWith(compareBy<FeedbackItemEntity> { it.expiresAt }.thenByDescending { it.priority }.thenByDescending { it.createdAt })
            .forEach {
                val domsOk = it.kind != FeedbackKind.DOMS || doms < MAX_DOMS_VISIBLE
                if (items > 0 && seconds >= it.estimatedSeconds && domsOk) {
                    if (it.kind == FeedbackKind.DOMS) doms += 1
                    out += it
                    items -= 1
                    seconds -= it.estimatedSeconds
                }
            }
        return out
    }

    fun totalSeconds(items: List<FeedbackItemEntity>) = items.sumOf { it.estimatedSeconds }

    /** «circa 1 min» / «meno di 1 min». */
    fun minutesText(seconds: Int): String = if (seconds < 60) "meno di 1 min" else "circa ${(seconds + 30) / 60} min"

    private fun jsonString(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
}
