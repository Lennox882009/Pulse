package app.pulse.data

import java.util.Locale
import kotlin.math.sqrt

/** Differenza standardizzata tra due gruppi di giorni (g di Hedges) con intervallo di confidenza bootstrap al 95 %. */
data class Effect(val g: Double, val lo: Double?, val hi: Double?, val n1: Int, val n0: Int, val meanDiff: Double) {
    /** L'intervallo comprende lo zero: la differenza osservata potrebbe essere solo caso. */
    val uncertain get() = lo == null || hi == null || (lo <= 0.0 && hi >= 0.0)

    fun text(): String {
        fun f(v: Double) = "%.2f".format(Locale.ITALY, v)
        val ci = if (lo != null && hi != null) " (intervallo 95 % da ${f(lo)} a ${f(hi)}; $n1 e $n0 giorni)" else " ($n1 e $n0 giorni)"
        return "Effetto standardizzato g = ${f(g)}$ci" + (if (uncertain) ", incerto" else "") +
            ": associazione nei giorni osservati, non dimostra la causa."
    }
}

object EffectSize {
    const val MIN_GROUP = 5
    const val REPLICATES = 1000
    const val SEED = 42L

    private fun variance(v: List<Double>): Double { val m = v.average(); return v.sumOf { (it - m) * (it - m) } / (v.size - 1) }

    /** g = d × (1 − 3 / (4(n1+n0) − 9)), con d = differenza delle medie / deviazione standard combinata. Null se la dispersione è nulla. */
    fun hedgesG(group1: List<Double>, group0: List<Double>): Double? {
        val n1 = group1.size; val n0 = group0.size
        if (n1 < 2 || n0 < 2) return null
        val pooled = sqrt(((n1 - 1) * variance(group1) + (n0 - 1) * variance(group0)) / (n1 + n0 - 2))
        if (pooled <= 1e-12 || !pooled.isFinite()) return null
        val d = (group1.average() - group0.average()) / pooled
        return d * (1 - 3.0 / (4.0 * (n1 + n0) - 9.0))
    }

    /** Effetto con intervallo bootstrap (1000 ricampionamenti con seme fisso: stesso dato, stesso risultato). Null sotto 5 giorni per gruppo. */
    fun effect(group1: List<Double>, group0: List<Double>, seed: Long = SEED, replicates: Int = REPLICATES): Effect? {
        if (group1.size < MIN_GROUP || group0.size < MIN_GROUP) return null
        val g = hedgesG(group1, group0) ?: return null
        val rnd = java.util.Random(seed)
        val gs = ArrayList<Double>(replicates)
        repeat(replicates) {
            val a = List(group1.size) { group1[rnd.nextInt(group1.size)] }
            val b = List(group0.size) { group0[rnd.nextInt(group0.size)] }
            hedgesG(a, b)?.let { gs += it }
        }
        val ok = gs.size >= replicates * 9 / 10
        val sorted = gs.sorted()
        fun q(p: Double) = sorted[((sorted.size - 1) * p).toInt().coerceIn(0, sorted.size - 1)]
        return Effect(g, if (ok) q(0.025) else null, if (ok) q(0.975) else null, group1.size, group0.size, group1.average() - group0.average())
    }

    fun fromPairs(pairs: List<Pair<Boolean, Double>>): Effect? =
        effect(pairs.filter { it.first }.map { it.second }, pairs.filter { !it.first }.map { it.second })

}
