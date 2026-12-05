package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Carico di una finestra di 7 giorni: somma degli sforzi, minuti e numero di sessioni. */
data class WeekLoad(val start: LocalDate, val end: LocalDate, val load: Double, val minutes: Int, val sessions: Int)

data class LoadSummary(
    /** Dalla più vecchia alla più recente: 4 finestre di 7 giorni, l'ultima termina oggi. */
    val weeks: List<WeekLoad>,
    /** Media del carico delle 3 finestre precedenti a quella corrente. */
    val baseline: Double,
    /** Carico corrente / media precedente; null se non c'è una base di confronto. */
    val ratio: Double?,
    val warning: Boolean,
) {
    val current: WeekLoad get() = weeks.last()
}

object TrainingLoad {
    /** Sotto questo carico (somma sforzi) un aumento percentuale non è significativo. */
    private const val MIN_LOAD_FOR_WARNING = 6.0

    /** [warnPct] = aumento percentuale oltre il quale avvisare (0 = nessun avviso). */
    fun summarize(workouts: List<WorkoutItem>, today: LocalDate, warnPct: Int, zone: ZoneId = ZoneId.systemDefault()): LoadSummary {
        fun day(t: Instant) = t.atZone(zone).toLocalDate()
        val weeks = (3 downTo 0).map { back ->
            val end = today.minusDays(back * 7L)
            val start = end.minusDays(6)
            val inside = workouts.filter { day(it.start) in start..end }
            WeekLoad(
                start, end, inside.sumOf { it.strain },
                inside.sumOf { java.time.Duration.between(it.start, it.end).toMinutes().toInt() }, inside.size,
            )
        }
        val baseline = weeks.take(3).map { it.load }.average()
        val ratio = if (baseline > 0.0) weeks.last().load / baseline else null
        val warning = warnPct > 0 && ratio != null && weeks.last().load >= MIN_LOAD_FOR_WARNING && ratio > 1.0 + warnPct / 100.0
        return LoadSummary(weeks, baseline, ratio, warning)
    }
}
