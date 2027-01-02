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
    /** Quanta parte del carico sul muscolo veniva da ogni sport (somma 1); vuota per le risposte vecchie. */
    val sports: Map<String, Double> = emptyMap(),
)

/**
 * Il dolore muscolare dichiarato (DOMS). Si segue mattina e sera e, dopo almeno [MIN_EPISODES] episodi dello stesso
 * sport sullo stesso muscolo, allunga o accorcia di poco i tempi di recupero di quello sport. Un episodio è la serie di
 * allenamenti fatti prima che il muscolo recuperasse; se mescola sport diversi conta per ciascuno in proporzione al
 * carico. È un indolenzimento percepito, non una misura della riparazione muscolare: per questo la correzione è piccola.
 * Soglie e pesi sono **[scelti]**.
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
     * Cosa dice un episodio: +1 se dopo il tempo stimato faceva ancora male, -1 se era passato ben prima, 0 se i tempi
     * tornano; nullo se le risposte non bastano per dirlo. Ogni risposta si legge con la stima di quando è stata data,
     * perché un allenamento in più la allunga.
     */
    fun signal(episode: List<DomsAnswer>): Int? {
        val timed = episode.sortedBy { it.timeMs }.mapNotNull { a ->
            val end = a.workoutEndMs ?: return@mapNotNull null
            val hours = a.neededH ?: return@mapNotNull null
            Triple(a, end, hours)
        }
        if (timed.isEmpty()) return null
        fun late(t: Triple<DomsAnswer, Long, Double>) = t.first.timeMs >= t.second + (t.third * 3_600_000).toLong()
        if (timed.any { it.first.soreness >= STILL_SORE && late(it) }) return 1
        val gone = timed.firstOrNull { it.first.soreness <= GONE }
        if (gone != null) return if (gone.first.timeMs <= gone.second + (gone.third * EARLY_SHARE * 3_600_000).toLong()) -1 else 0
        return if (timed.any { late(it) }) 0 else null
    }

    /** Lo sport di un episodio; le risposte vecchie si riconoscono solo se venivano da Hevy. */
    private fun sportsOf(episode: List<DomsAnswer>): Map<String, Double> =
        episode.sortedBy { it.timeMs }.lastOrNull { it.sports.isNotEmpty() }?.sports
            ?: if (episode.first().workoutId.startsWith(HevyRepository.PREFIX)) mapOf(MuscleRecovery.GYM to 1.0) else emptyMap()

    /** Moltiplicatore dei tempi per muscolo e sport ([MuscleRecovery.personalKey]), tra circa 0,83 e 1,2; solo con abbastanza episodi. */
    fun factors(answers: List<DomsAnswer>, nowMs: Long): Map<String, Double> {
        val out = HashMap<String, Double>()
        answers.groupBy { it.muscle }.forEach { (muscle, list) ->
            val episodes = list.groupBy { it.workoutId }.values.mapNotNull { e ->
                signal(e)?.let { Triple(it, e.maxOf { a -> a.timeMs }, sportsOf(e)) }
            }
            episodes.flatMap { it.third.keys }.distinct().forEach { sport ->
                val mine = episodes.filter { (it.third[sport] ?: 0.0) > 0.0 }
                // Un episodio misto vale solo per la sua parte.
                val count = mine.sumOf { it.third.getValue(sport) }
                if (count < MIN_EPISODES - 0.001) return@forEach
                val weights = mine.map { (_, t, shares) ->
                    shares.getValue(sport) * 0.5.pow(((nowMs - t).coerceAtLeast(0) / 86_400_000.0) / HALF_LIFE_DAYS)
                }
                val mean = mine.indices.sumOf { mine[it].first * weights[it] } / weights.sum()
                val ramp = ((count - (MIN_EPISODES - 1)) / 8.0).coerceAtMost(1.0)
                out[MuscleRecovery.personalKey(muscle, sport)] = exp(ln(MAX_FACTOR) * mean * ramp)
            }
        }
        return out
    }
}
