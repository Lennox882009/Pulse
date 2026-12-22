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
    const val DOMS_AFTER_MS = 24L * 3600 * 1000
    const val DOMS_TTL_MS = 72L * 3600 * 1000
    /** Sotto queste serie efficaci sul muscolo principale non si chiede il dolore: il carico è troppo piccolo per dire qualcosa. */
    const val DOMS_MIN_SETS = 3.0
    const val ESTIMATED_SECONDS_RATING = 10

    fun endOfDayMs(date: LocalDate, zone: ZoneId): Long = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun morningKey(date: LocalDate) = "morning:$date"
    fun domsKey(workoutId: String) = "doms:$workoutId"

    /**
     * Una domanda sul dolore muscolare per allenamento, tra 24 e 72 ore dopo la fine, sul muscolo più lavorato.
     * Non si chiede se quel muscolo è fermo per un infortunio (per quello c'è la sezione Salute).
     */
    fun planDoms(loads: List<MuscleLoad>, blockedMuscles: Set<String>, nowMs: Long): List<FeedbackItemEntity> =
        loads.mapNotNull { l ->
            val id = l.workoutId ?: return@mapNotNull null
            if (nowMs < l.endMs + DOMS_AFTER_MS || nowMs >= l.endMs + DOMS_TTL_MS) return@mapNotNull null
            val top = l.sets.filterKeys { it !in blockedMuscles }.maxByOrNull { it.value } ?: return@mapNotNull null
            if (top.value < DOMS_MIN_SETS) return@mapNotNull null
            FeedbackItemEntity(
                id = "fb-" + domsKey(id), kind = FeedbackKind.DOMS, category = "MUSCOLO:" + top.key, sourceId = id,
                createdAt = nowMs, dueAt = l.endMs + DOMS_AFTER_MS, expiresAt = l.endMs + DOMS_TTL_MS, status = FeedbackStatus.OPEN,
                priority = PRIORITY_DOMS, estimatedSeconds = ESTIMATED_SECONDS_RATING, dedupeKey = domsKey(id),
                formulaVersion = FORMULA_VERSION, calibrationVersion = CALIBRATION_VERSION,
                contextJson = "{\"workoutId\":${jsonString(id)},\"title\":${jsonString(l.label)},\"muscle\":\"${top.key}\",\"sets\":${"%.1f".format(java.util.Locale.US, top.value)}}",
                answeredAt = null, answerJson = null, skipReason = null, coachProposalId = null, snoozedUntil = 0L,
            )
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
