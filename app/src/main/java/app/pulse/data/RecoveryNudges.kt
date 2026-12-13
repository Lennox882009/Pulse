package app.pulse.data

/** Quando consigliare una sessione di recupero: subito dopo un allenamento e la sera. Regole pure, testabili. */
object RecoveryNudges {
    /** Un allenamento è "appena finito" per 90 minuti: il controllo in background gira ogni ~15 minuti. */
    const val WINDOW_MIN = 90
    const val DEFAULT_EVENING_MIN = 21 * 60 + 30
    private const val EVENING_LAST_MIN = 23 * 60 + 30

    /** Allenamenti veri (non di recupero) finiti da poco, non ancora notificati, senza una sessione di recupero già fatta dopo. */
    fun afterWorkoutDue(workouts: List<WorkoutItem>, nowMs: Long, notified: Set<String>, sessions: List<RecoverySession>): List<WorkoutItem> =
        workouts.filter { w ->
            val end = w.end.toEpochMilli()
            w.id !in notified && w.standardStrain >= 1.0 && !RecoveryRules.isRecoveryExercise(w.type) &&
                end <= nowMs && nowMs - end <= WINDOW_MIN * 60_000L &&
                sessions.none { RecoveryRules.endMs(it) > end }
        }.sortedBy { it.end }

    /** La sera, una volta al giorno, dall'ora scelta e solo se oggi non hai già fatto recupero. */
    fun eveningDue(nowMinute: Int, eveningMinute: Int, lastSentDate: String?, today: java.time.LocalDate, recoveryDoneToday: Boolean): Boolean =
        nowMinute >= eveningMinute && nowMinute < EVENING_LAST_MIN && lastSentDate != today.toString() && !recoveryDoneToday

    private fun pickType(favourites: List<String>, dayOfYear: Int) = favourites[Math.floorMod(dayOfYear, favourites.size)]

    /** Dopo l'allenamento: un preferito sulle zone lavorate da quell'allenamento (non bloccate). Null senza preferiti. */
    fun afterTip(favourites: List<String>, report: BodyReport?, workoutId: String, dayOfYear: Int): TodayAdvice.RecoveryTip? {
        if (favourites.isEmpty()) return null
        val zones = report?.states?.values.orEmpty().filter { it.lastId == workoutId && !it.blocked }.sortedByDescending { it.fatigue }.take(3).map { it.muscle }
        return tip(pickType(favourites, dayOfYear), zones)
    }

    /** La sera: un preferito sulle zone più in recupero; senza zone, solo il preferito. Null senza preferiti. */
    fun eveningTip(favourites: List<String>, report: BodyReport?, dayOfYear: Int): TodayAdvice.RecoveryTip? {
        if (favourites.isEmpty()) return null
        return TodayAdvice.recoveryTip(favourites, report, dayOfYear) ?: tip(pickType(favourites, dayOfYear), emptyList())
    }

    private fun tip(type: String, zones: List<String>): TodayAdvice.RecoveryTip {
        val m = TodayAdvice.TIP_MINUTES
        val text = if (zones.isEmpty()) "Se ti va: $type, $m min."
        else "Se ti va: $type su " + zones.joinToString(", ") { Hevy.muscleName(it).lowercase() } + ", $m min."
        return TodayAdvice.RecoveryTip(type, zones, m, text)
    }
}
