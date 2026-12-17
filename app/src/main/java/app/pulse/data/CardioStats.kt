package app.pulse.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Calcoli per le schede Cardio della pagina Sport. */
object CardioStats {
    enum class Kind { DURATION, ENERGY }

    /**
     * Totali cumulati giorno per giorno del mese in corso (fino a oggi) e del mese scorso (intero).
     * [prevAtSameDay] è il totale del mese scorso allo stesso giorno del mese di oggi.
     */
    data class Cumulative(val current: List<Double>, val previous: List<Double>, val prevAtSameDay: Double) {
        val total: Double get() = current.lastOrNull() ?: 0.0
    }

    private fun valueOf(w: WorkoutItem, kind: Kind): Double = when (kind) {
        Kind.DURATION -> Duration.between(w.start, w.end).seconds.coerceAtLeast(0L) / 60.0
        Kind.ENERGY -> (w.kcal ?: 0).toDouble()
    }

    fun cumulative(workouts: List<WorkoutItem>, kind: Kind, today: LocalDate, zone: ZoneId): Cumulative {
        val perDay = HashMap<LocalDate, Double>()
        workouts.forEach { w ->
            val d = w.start.atZone(zone).toLocalDate()
            perDay[d] = (perDay[d] ?: 0.0) + valueOf(w, kind)
        }
        fun run(first: LocalDate, days: Int): List<Double> {
            var acc = 0.0
            return (0 until days).map { i -> acc += perDay[first.plusDays(i.toLong())] ?: 0.0; acc }
        }
        val monthStart = today.withDayOfMonth(1)
        val prevStart = monthStart.minusMonths(1)
        val current = run(monthStart, today.dayOfMonth)
        val previous = run(prevStart, prevStart.lengthOfMonth())
        val same = previous[minOf(today.dayOfMonth, previous.size) - 1]
        return Cumulative(current, previous, same)
    }

    /** Sotto questa FC a fine allenamento il calo del primo minuto non è confrontabile. */
    const val MIN_END_HR = 110

    private fun mean(v: List<Int>): Double? = if (v.isEmpty()) null else v.sum().toDouble() / v.size

    /**
     * Calo della FC nel primo minuto dopo la fine: media degli ultimi 30 s meno la media tra 30 e 90 s dopo.
     * Null se mancano i battiti o se la FC alla fine era sotto [MIN_END_HR] (allenamento troppo leggero o a pause, come i pesi).
     */
    fun heartRecovery(samples: List<Pair<Instant, Int>>, end: Instant): Int? {
        val last = mean(samples.filter { !it.first.isBefore(end.minusSeconds(30)) && !it.first.isAfter(end) }.map { it.second }) ?: return null
        if (last < MIN_END_HR) return null
        val after = mean(samples.filter { !it.first.isBefore(end.plusSeconds(30)) && !it.first.isAfter(end.plusSeconds(90)) }.map { it.second }) ?: return null
        return Math.round(last - after).toInt()
    }

    /** Livello del calo del primo minuto: 12 battiti come minimo normale è un valore da studi, il resto è scelto. */
    fun recoveryLevel(bpm: Int): SleepLevel = when {
        bpm >= 25 -> SleepLevel.EXCELLENT
        bpm >= 18 -> SleepLevel.GOOD
        bpm >= 12 -> SleepLevel.FAIR
        bpm >= 8 -> SleepLevel.POOR
        else -> SleepLevel.BAD
    }
}
