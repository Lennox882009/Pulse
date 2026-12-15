package app.pulse.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/** Risposta a «quanto sei indolenzito?» (0-5) per un muscolo dopo un allenamento. */
data class DomsAnswer(val muscle: String, val workoutId: String, val soreness: Int, val timeMs: Long)

/**
 * Corregge i tempi di recupero standard di un muscolo (H) in base ai DOMS dichiarati. Euristica prudente, non uno studio:
 * - servono almeno 5 risposte (una per allenamento) su almeno 3 allenamenti diversi, con peso che dimezza ogni 90 giorni;
 * - ogni risposta pesa +1 se l'indolenzimento a 24-48 h è alto (3-5), -1 se è basso (0-1), 0 se medio (2);
 * - il tempo cambia al massimo del 20 % (in più o in meno), con una rampa che parte da 5 risposte effettive e arriva al massimo a 12.
 * Il DOMS è un proxy soggettivo di indolenzimento, non una misura di riparazione muscolare.
 */
object DomsCalibration {
    const val MIN_ANSWERS = 5
    const val MIN_SESSIONS = 3
    const val MAX_CHANGE = 0.20
    const val HALF_LIFE_DAYS = 90.0
    const val RAMP_SPAN = 8.0

    data class Result(val muscle: String, val answers: Int, val effective: Double, val factor: Double) {
        val active get() = factor != 1.0
    }

    private fun signal(soreness: Int) = when { soreness >= 3 -> 1.0; soreness <= 1 -> -1.0; else -> 0.0 }

    fun forMuscle(muscle: String, all: List<DomsAnswer>, nowMs: Long): Result {
        val a = all.filter { it.muscle == muscle && it.soreness in 0..5 }.distinctBy { it.workoutId }
        if (a.size < MIN_ANSWERS || a.map { it.workoutId }.toSet().size < MIN_SESSIONS) return Result(muscle, a.size, 0.0, 1.0)
        val w = a.map { exp(-ln(2.0) * ((nowMs - it.timeMs) / 86_400_000.0).coerceAtLeast(0.0) / HALF_LIFE_DAYS) }
        val sw = w.sum()
        val ess = sw * sw / w.sumOf { it * it }
        if (ess < MIN_ANSWERS) return Result(muscle, a.size, ess, 1.0)
        val mean = a.indices.sumOf { w[it] * signal(a[it].soreness) } / sw
        val ramp = min(1.0, (ess - (MIN_ANSWERS - 1)) / RAMP_SPAN)
        return Result(muscle, a.size, ess, exp(ln(1.0 + MAX_CHANGE) * mean * ramp))
    }

    fun all(answers: List<DomsAnswer>, nowMs: Long): Map<String, Result> =
        answers.map { it.muscle }.distinct().associateWith { forMuscle(it, answers, nowMs) }

    fun factors(answers: List<DomsAnswer>, nowMs: Long): Map<String, Double> =
        all(answers, nowMs).filterValues { it.active }.mapValues { it.value.factor }
}
