package app.pulse.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/** Risposta a «quanto sei indolenzito?» (0-5) per un muscolo dopo un allenamento. */
data class DomsAnswer(
    val muscle: String,
    val workoutId: String,
    val soreness: Int,
    val timeMs: Long,
    /** Fine dell'allenamento e ore stimate allora (senza fattore personale); nulle per le risposte vecchie. */
    val workoutEndMs: Long? = null,
    val neededH: Double? = null,
)

/**
 * Il dolore muscolare dichiarato (DOMS). Si segue mattina e sera e, dopo almeno [MIN_EPISODES] episodi sullo stesso muscolo,
 * allunga o accorcia di poco i suoi tempi di recupero. È un indolenzimento percepito, non una misura della riparazione
 * muscolare: per questo la correzione è piccola. Soglie e pesi sono **[scelti]**.
 */
object DomsInfo {
    const val SHOW_DAYS = 7L
    const val MIN_EPISODES = 5
    private const val MAX_FACTOR = 1.2
    private const val HALF_LIFE_DAYS = 90.0
    /** Fino a qui «ancora indolenzito» dopo il tempo stimato allunga. */
    private const val STILL_SORE = 3
    /** Fino a qui il dolore è considerato passato. */
    const val GONE = 1
    private const val EARLY_SHARE = 0.75

    /** L'ultima risposta su un muscolo, se recente. */
    fun latest(answers: List<DomsAnswer>, muscle: String, nowMs: Long): DomsAnswer? =
        answers.filter { it.muscle == muscle && it.timeMs >= nowMs - SHOW_DAYS * 86_400_000L }.maxByOrNull { it.timeMs }

    /** Un'ultima risposta per muscolo, dalla più recente. */
    fun recent(answers: List<DomsAnswer>, nowMs: Long): List<DomsAnswer> =
        answers.filter { it.timeMs >= nowMs - SHOW_DAYS * 86_400_000L }.groupBy { it.muscle }.map { (_, g) -> g.maxBy { it.timeMs } }.sortedByDescending { it.timeMs }

    fun label(a: DomsAnswer) = "Dolore segnalato: ${a.soreness}/5"

    /**
     * Cosa dice un episodio (le risposte dopo un allenamento su un muscolo): +1 se dopo il tempo stimato faceva ancora male,
     * -1 se era passato ben prima, 0 se i tempi tornano; nullo se le risposte non bastano per dirlo.
     */
    fun signal(episode: List<DomsAnswer>): Int? {
        val sorted = episode.sortedBy { it.timeMs }
        val end = sorted.firstNotNullOfOrNull { it.workoutEndMs } ?: return null
        val hours = sorted.firstNotNullOfOrNull { it.neededH } ?: return null
        val deadline = end + (hours * 3_600_000).toLong()
        if (sorted.any { it.soreness >= STILL_SORE && it.timeMs >= deadline }) return 1
        val gone = sorted.firstOrNull { it.soreness <= GONE }
        if (gone != null) return if (gone.timeMs <= end + (hours * EARLY_SHARE * 3_600_000).toLong()) -1 else 0
        return if (sorted.any { it.timeMs >= deadline }) 0 else null
    }

    /** Moltiplicatore dei tempi per muscolo, tra circa 0,83 e 1,2; solo con abbastanza episodi. */
    fun factors(answers: List<DomsAnswer>, nowMs: Long): Map<String, Double> =
        answers.groupBy { it.muscle }.mapNotNull { (muscle, list) ->
            val episodes = list.groupBy { it.workoutId }.values.mapNotNull { e -> signal(e)?.let { it to e.maxOf { a -> a.timeMs } } }
            if (episodes.size < MIN_EPISODES) return@mapNotNull null
            val weights = episodes.map { (_, t) -> 0.5.pow(((nowMs - t).coerceAtLeast(0) / 86_400_000.0) / HALF_LIFE_DAYS) }
            val mean = episodes.indices.sumOf { episodes[it].first * weights[it] } / weights.sum()
            val ramp = ((episodes.size - (MIN_EPISODES - 1)) / 8.0).coerceAtMost(1.0)
            muscle to exp(ln(MAX_FACTOR) * mean * ramp)
        }.toMap()
}
