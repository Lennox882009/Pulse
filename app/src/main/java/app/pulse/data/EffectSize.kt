package app.pulse.data

import java.util.Locale
import kotlin.math.sqrt

/**
 * Differenza standardizzata tra due gruppi di giorni (g di Hedges) con intervallo di confidenza bootstrap a blocchi.
 * L'intervallo è corretto per 3 confronti (Bonferroni: 98,3 %), perché ogni apertura mostra al massimo tre correlazioni.
 */
data class Effect(val g: Double, val lo: Double?, val hi: Double?, val n1: Int, val n0: Int, val meanDiff: Double) {
    /** L'intervallo comprende lo zero: la differenza osservata potrebbe essere solo caso. */
    val uncertain get() = lo == null || hi == null || (lo <= 0.0 && hi >= 0.0)

    /** «Evidenza rilevante»: effetto non trascurabile (|g| almeno 0,35) e intervallo che esclude lo zero. */
    val relevant get() = !uncertain && kotlin.math.abs(g) >= EffectSize.MIN_RELEVANT_G

    fun text(): String {
        fun f(v: Double) = "%.2f".format(Locale.ITALY, v)
        val ci = if (lo != null && hi != null) " (intervallo 98,3 % da ${f(lo)} a ${f(hi)}; $n1 e $n0 giorni)" else " ($n1 e $n0 giorni)"
        val verdict = if (relevant) "Evidenza rilevante" else "Nessuna associazione chiara: rumore compatibile con zero"
        return "$verdict. Effetto standardizzato g = ${f(g)}$ci: associazione nei giorni osservati, non dimostra la causa."
    }
}

object EffectSize {
    const val MIN_GROUP = 7
    const val BLOCK = 3
    const val MIN_RELEVANT_G = 0.35
    /** Bonferroni per 3 confronti: 2,5 % / 3 per coda. */
    const val TAIL = 0.025 / 3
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

    /**
     * Ricampiona una serie a blocchi di 3 giorni consecutivi (moving block bootstrap): i giorni vicini sono simili tra loro,
     * ricampionarli uno a uno farebbe sembrare l'intervallo più stretto di quanto sia.
     * La serie è nell'ordine dei giorni del gruppo.
     */
    private fun resample(x: List<Double>, rnd: java.util.Random): List<Double> {
        val n = x.size
        val block = minOf(BLOCK, n)
        val out = ArrayList<Double>(n + block)
        while (out.size < n) {
            val start = rnd.nextInt(n - block + 1)
            for (k in 0 until block) out += x[start + k]
        }
        return out.subList(0, n)
    }

    /** Effetto con intervallo bootstrap a blocchi (1000 ricampionamenti, seme fisso: stesso dato, stesso risultato). Null sotto 7 giorni per gruppo. */
    fun effect(group1: List<Double>, group0: List<Double>, seed: Long = SEED, replicates: Int = REPLICATES): Effect? {
        if (group1.size < MIN_GROUP || group0.size < MIN_GROUP) return null
        val g = hedgesG(group1, group0) ?: return null
        val rnd = java.util.Random(seed)
        val gs = ArrayList<Double>(replicates)
        repeat(replicates) {
            hedgesG(resample(group1, rnd), resample(group0, rnd))?.let { gs += it }
        }
        val ok = gs.size >= replicates * 9 / 10
        val sorted = gs.sorted()
        fun q(p: Double) = sorted[((sorted.size - 1) * p).toInt().coerceIn(0, sorted.size - 1)]
        return Effect(g, if (ok) q(TAIL) else null, if (ok) q(1 - TAIL) else null, group1.size, group0.size, group1.average() - group0.average())
    }

    fun fromPairs(pairs: List<Pair<Boolean, Double>>): Effect? =
        effect(pairs.filter { it.first }.map { it.second }, pairs.filter { !it.first }.map { it.second })

}
