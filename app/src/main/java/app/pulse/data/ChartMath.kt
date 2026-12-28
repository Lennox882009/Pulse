package app.pulse.data

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Calcoli puri per i grafici, testabili senza telefono. */
object ChartMath {
    /** Indice del punto più vicino alla posizione [x], con [count] punti equidistanti su [width]. */
    fun nearestIndex(x: Float, width: Float, count: Int): Int {
        if (count <= 1 || width <= 0f) return 0
        val step = width / (count - 1)
        return (x / step).roundToInt().coerceIn(0, count - 1)
    }

    /** Fascia "norma" = mediana ± una deviazione standard; null con meno di 3 valori. */
    fun band(values: List<Double?>): Pair<Double, Double>? {
        val v = values.filterNotNull().filter { it.isFinite() }
        if (v.size < 3) return null
        val mid = Scores.median(v) ?: return null
        val sd = Scores.standardDeviation(v) ?: return null
        return (mid - sd) to (mid + sd)
    }

    /**
     * La fascia di un grafico senza i giorni di malessere: [excluded] valori scartati, [healthy] rimasti. Se ne sono stati
     * scartati e i sani sono troppo pochi la fascia non c'è ([waiting]).
     */
    data class Norm(val band: Pair<Double, Double>?, val excluded: Int, val healthy: Int) {
        val waiting get() = excluded > 0 && healthy < HrvBaseline.MIN_NIGHTS
    }

    fun norm(values: List<Pair<LocalDate, Double?>>, sick: SickDays): Norm {
        val present = values.filter { it.second?.isFinite() == true }
        val healthy = present.filter { it.first !in sick }
        val excluded = present.size - healthy.size
        val enough = excluded == 0 || healthy.size >= HrvBaseline.MIN_NIGHTS
        return Norm(if (enough) band(healthy.map { it.second }) else null, excluded, healthy.size)
    }

    /** Intervallo verticale con un po' di margine; mai di ampiezza zero. */
    fun range(values: List<Double?>, band: Pair<Double, Double>?): Pair<Double, Double> {
        val v = values.filterNotNull().filter { it.isFinite() } + listOfNotNull(band?.first, band?.second)
        if (v.isEmpty()) return 0.0 to 1.0
        var lo = v.min()
        var hi = v.max()
        if (abs(hi - lo) < 1e-9) {
            lo -= 1.0
            hi += 1.0
        }
        val pad = (hi - lo) * 0.1
        return (lo - pad) to (hi + pad)
    }

    /** Una voce per ognuno degli ultimi [days] giorni, con null dove manca il dato. */
    fun fillDays(days: Int, today: LocalDate, byDate: Map<LocalDate, Double?>): List<Pair<LocalDate, Double?>> =
        (days - 1 downTo 0).map { off ->
            val d = today.minusDays(off.toLong())
            d to byDate[d]
        }

    data class Summary(val min: Double, val max: Double, val avg: Double)

    /** Minimo, massimo e media dei valori presenti; null se non ce ne sono. */
    fun summary(values: List<Double?>): Summary? {
        val v = values.filterNotNull().filter { it.isFinite() }
        if (v.isEmpty()) return null
        return Summary(v.min(), v.max(), v.average())
    }
}
