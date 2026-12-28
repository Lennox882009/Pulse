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
    /** Notti valide di HRV prima del giorno e stato della baseline HRV (vedi [HrvBaseline]). */
    val hrvNights: Int = 0,
    val hrvStatus: HrvBaselineStatus = HrvBaselineStatus.BUILDING,
) {
    companion object {
        const val WINDOW_DAYS = 28L

        fun forDate(
            date: LocalDate,
            hrvByDay: Map<LocalDate, Double>,
            rhrByDay: Map<LocalDate, Double>,
            sleepDays: Set<LocalDate>,
            /** I giorni di malessere non entrano nella norma (il conto dei giorni di calibrazione resta quello vero). */
            sick: SickDays = SickDays(),
        ): Baselines {
            val first = date.minusDays(WINDOW_DAYS)
            fun inWindow(d: LocalDate) = !d.isBefore(first) && d.isBefore(date)

            val hrv = HrvBaseline.before(date, hrvByDay.filterKeys { it !in sick })
            val rhrPast = rhrByDay.filterKeys { inWindow(it) && it !in sick }.values.toList()
            val rhrBase = if (rhrPast.size >= 3) Scores.median(rhrPast) else null
            val calibration = (hrvByDay.keys + rhrByDay.keys + sleepDays).filter(::inWindow).toSet().size
            return Baselines(hrv.base, hrv.sigma, rhrBase, calibration, hrv.nights, hrv.status)
        }
    }
}

enum class HrvBaselineStatus { BUILDING, PRELIMINARY, STABLE }

/**
 * Baseline dell'HRV notturna: media mobile esponenziale (EWMA) del logaritmo dell'RMSSD con varianza esponenziale e
 * restringimento verso una dispersione tipica quando le notti sono poche. Il Recupero di un giorno confronta la sua
 * notte con la baseline calcolata **prima** di quella notte (la notte non entra nella propria norma).
 *
 * Costanti **[scelta]**: alfa = 2/29 (circa 28 notti), dispersione tipica 0,15 in scala log, peso del prior 7 notti, minimo 0,06.
 */
object HrvBaseline {
    const val ALPHA = 2.0 / 29.0
    const val SIGMA0 = 0.15
    const val PRIOR_NIGHTS = 7
    const val SIGMA_MIN = 0.06
    const val MIN_NIGHTS = 5
    const val STABLE_NIGHTS = 14

    /** [base] in ms (exp della media in log) e [sigma] in log; nulli finché le notti sono meno di 5. */
    data class Result(val base: Double?, val sigma: Double?, val nights: Int, val status: HrvBaselineStatus)

    /** Baseline con le sole notti valide **prima** di [date], in ordine di data. */
    fun before(date: LocalDate, hrvByDay: Map<LocalDate, Double>): Result =
        of(hrvByDay.filter { it.key.isBefore(date) && it.value > 0 }.toSortedMap().values.toList())

    /** Baseline da una serie cronologica di RMSSD (ms), una per notte valida. */
    fun of(rmssd: List<Double>): Result {
        val x = rmssd.filter { it > 0 && it.isFinite() }.map { ln(it) }
        val n = x.size
        if (n == 0) return Result(null, null, 0, HrvBaselineStatus.BUILDING)
        var mu = x[0]
        var v = 0.0
        for (t in 1 until n) {
            val delta = x[t] - mu
            mu += ALPHA * delta
            v = (1 - ALPHA) * (v + ALPHA * delta * delta)
        }
        if (n < MIN_NIGHTS) return Result(null, null, n, HrvBaselineStatus.BUILDING)
        val sigma = kotlin.math.max(SIGMA_MIN, kotlin.math.sqrt(((n - 1) * v + PRIOR_NIGHTS * SIGMA0 * SIGMA0) / ((n - 1) + PRIOR_NIGHTS)))
        return Result(exp(mu), sigma, n, if (n >= STABLE_NIGHTS) HrvBaselineStatus.STABLE else HrvBaselineStatus.PRELIMINARY)
    }

    fun buildingText(nights: Int) = "Baseline HRV in costruzione ($nights/$MIN_NIGHTS notti)"
    const val PRELIMINARY_TEXT = "Baseline HRV preliminare (meno di 14 notti)"
}
