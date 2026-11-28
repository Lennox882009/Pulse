package app.pulse.data

import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln

/** Valori di riferimento personali per un giorno, calcolati solo con i 28 giorni precedenti. */
data class Baselines(
    val hrvBase: Double?,
    val hrvLogStdDev: Double?,
    val rhrBase: Double?,
    val calibrationDays: Int,
) {
    companion object {
        const val WINDOW_DAYS = 28L

        fun forDate(
            date: LocalDate,
            hrvByDay: Map<LocalDate, Double>,
            rhrByDay: Map<LocalDate, Double>,
            sleepDays: Set<LocalDate>,
        ): Baselines {
            val first = date.minusDays(WINDOW_DAYS)
            fun inWindow(d: LocalDate) = !d.isBefore(first) && d.isBefore(date)

            val hrvLog = hrvByDay.filterKeys(::inWindow).values.filter { it > 0 }.map { ln(it) }
            val hrvBase = if (hrvLog.size >= 3) Scores.median(hrvLog)?.let(::exp) else null
            val rhrPast = rhrByDay.filterKeys(::inWindow).values.toList()
            val rhrBase = if (rhrPast.size >= 3) Scores.median(rhrPast) else null
            val calibration = (hrvByDay.keys + rhrByDay.keys + sleepDays).filter(::inWindow).toSet().size
            return Baselines(hrvBase, Scores.standardDeviation(hrvLog), rhrBase, calibration)
        }
    }
}
