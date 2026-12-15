package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Categorie della calibrazione: un voto vale solo per la sua categoria. */
object CalibrationCategory {
    const val PESI = "PESI"
    const val CARDIO = "CARDIO"
    const val ALTRO = "ALTRO"

    const val RECUPERO = "RECUPERO"

    val strainCategories = listOf(PESI, CARDIO, ALTRO)
    val all = strainCategories + RECUPERO

    fun label(c: String) = when (c) {
        PESI -> "Pesi"
        CARDIO -> "Cardio"
        ALTRO -> "Altri sport"
        RECUPERO -> "Recupero"
        else -> c
    }
}

/** A quale categoria appartiene un allenamento (per la calibrazione dello sforzo). */
object WorkoutCategory {
    private val strengthTypes = setOf(
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS,
    )
    private val cardioTypes = setOf(
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER,
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING, ExerciseSessionRecord.EXERCISE_TYPE_HIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING,
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE, ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING, ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE,
    )
    private val strengthWords = listOf(
        "pesi", "forza", "palestra", "push", "pull", "leg day", "spinta", "tirata", "petto", "schiena", "braccia",
        "spalle", "gambe", "bicipiti", "tricipiti", "upper", "lower", "full body", "hevy",
    )
    private val cardioWords = listOf(
        "corsa", "running", "bici", "ciclismo", "cycling", "nuoto", "swim", "camminata", "walk", "hiit", "remo",
        "rowing", "ellittica", "trekking", "escursion", "cardio",
    )

    /** Prima il tipo di Health Connect (se noto), poi l'app di origine, poi le parole del titolo. */
    fun of(type: Int, title: String, source: String = ""): String {
        if (type in strengthTypes) return CalibrationCategory.PESI
        if (type in cardioTypes) return CalibrationCategory.CARDIO
        if (source.contains("hevy", ignoreCase = true)) return CalibrationCategory.PESI
        val t = title.lowercase()
        if (strengthWords.any { it in t }) return CalibrationCategory.PESI
        if (cardioWords.any { it in t }) return CalibrationCategory.CARDIO
        return CalibrationCategory.ALTRO
    }
}

/** Un voto: [standard] è il valore che l'app aveva calcolato in quel momento, [rating] il giudizio 1-5 dell'utente. */
data class CalVote(val id: String, val timeMs: Long, val standard: Double, val rating: Int)

/** Parametri tecnici del motore (scelti, non da studi). Congelati nella versione 1. */
object CalibrationConfig {
    const val VERSION = 1

    /** Incertezza a priori della correzione e rumore di ogni voto, in scala logaritmica per lo sforzo. */
    const val TAU_LOG = 0.15
    const val SIGMA_LOG = 0.35
    val LIMIT_LOW_LOG = ln(0.8)
    val LIMIT_HIGH_LOG = ln(1.25)

    /** Idem per il Recupero, in punti sulla scala 0-100. */
    const val TAU_POINTS = 6.0
    const val SIGMA_POINTS = 18.0
    const val LIMIT_POINTS = 10.0

    const val HALF_LIFE_DAYS = 90.0
    const val MAD_MIN_LOG = 0.1
    const val MAD_MIN_POINTS = 8.0

    /** Voti effettivi minimi prima di toccare un valore; a 12 la correzione pesa per intero. */
    const val MIN_EFFECTIVE_VOTES = 5.0
    const val RAMP_SPAN = 8.0
}

/** Risultato per una categoria. [applied] è il fattore (sforzo) o i punti (Recupero) da applicare davvero. */
data class CalEstimate(
    val category: String,
    val sampleCount: Int,
    val effectiveVotes: Double,
    val posteriorMean: Double,
    val posteriorSd: Double,
    val ramp: Double,
    val applied: Double,
    val lastVoteMs: Long?,
) {
    val active get() = effectiveVotes >= CalibrationConfig.MIN_EFFECTIVE_VOTES
}

data class CalibrationV2State(val strain: Map<String, CalEstimate>, val recovery: CalEstimate) {
    fun strainFactor(category: String): Double = strain[category]?.applied ?: 1.0
    val recoveryShift: Int get() = recovery.applied.roundToInt().coerceIn(-10, 10)
    val totalVotes: Int get() = strain.values.sumOf { it.sampleCount }
}

/**
 * Motore di calibrazione v2: per ogni categoria una correzione bayesiana (prior normale a media 0), voti pesati per età
 * (emivita 90 giorni), residui limitati a ±2 MAD, nessun effetto sotto 5 voti effettivi, ricalcolo sempre dai voti attivi.
 */
object CalibrationEngine {
    private val expectedStrain = ExpectedMap.STRAIN
    private val expectedRecovery = ExpectedMap.RECOVERY

    private fun median(v: List<Double>): Double {
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun winsorize(res: List<Double>, madMin: Double): List<Double> {
        if (res.size < 3) return res
        val m = median(res)
        val mad = max(1.4826 * median(res.map { kotlin.math.abs(it - m) }), madMin)
        return res.map { it.coerceIn(m - 2 * mad, m + 2 * mad) }
    }

    private fun weights(votes: List<CalVote>, nowMs: Long): List<Double> = votes.map {
        val ageDays = max(0.0, (nowMs - it.timeMs) / 86_400_000.0)
        exp(-ln(2.0) * ageDays / CalibrationConfig.HALF_LIFE_DAYS)
    }

    private fun estimate(
        category: String, votes: List<CalVote>, residual: (CalVote) -> Double, nowMs: Long,
        tau: Double, sigma: Double, madMin: Double, low: Double, high: Double, perStep: (Double, Double) -> Double,
    ): CalEstimate {
        if (votes.isEmpty()) return CalEstimate(category, 0, 0.0, 0.0, tau, 0.0, perStep(0.0, 0.0), null)
        val res = winsorize(votes.map(residual), madMin)
        val a = weights(votes, nowMs)
        val sumA = a.sum()
        val ess = sumA * sumA / a.sumOf { it * it }
        val precision = 1 / (tau * tau) + sumA / (sigma * sigma)
        val mu = a.indices.sumOf { a[it] * res[it] } / (sigma * sigma) / precision
        val ramp = if (ess >= CalibrationConfig.MIN_EFFECTIVE_VOTES) ((ess - 4) / CalibrationConfig.RAMP_SPAN).coerceIn(0.0, 1.0) else 0.0
        return CalEstimate(category, votes.size, ess, mu, sqrt(1 / precision), ramp, perStep(mu.coerceIn(low, high), ramp), votes.maxOf { it.timeMs })
    }

    /** Voti dello sforzo: un voto per allenamento (l'ultimo), sforzo standard almeno 1, voto 1-5. */
    private fun usableStrain(v: List<CalVote>) = v.filter { it.standard >= 1.0 && it.rating in 1..5 }.groupBy { it.id }.map { (_, g) -> g.maxBy { it.timeMs } }

    fun strain(category: String, votes: List<CalVote>, nowMs: Long): CalEstimate {
        val u = usableStrain(votes)
        val map = ExpectedMap.adaptive(expectedStrain, u, weights(u, nowMs))
        return estimate(
            category, u, { ln((map.getValue(it.rating) / it.standard).coerceIn(0.4, 2.5)) }, nowMs,
            CalibrationConfig.TAU_LOG, CalibrationConfig.SIGMA_LOG, CalibrationConfig.MAD_MIN_LOG,
            CalibrationConfig.LIMIT_LOW_LOG, CalibrationConfig.LIMIT_HIGH_LOG,
        ) { m, ramp -> exp(ramp * m) }
    }

    fun recovery(votes: List<CalVote>, nowMs: Long): CalEstimate {
        val u = votes.filter { it.rating in 1..5 }.groupBy { it.id }.map { (_, g) -> g.maxBy { it.timeMs } }
        val map = ExpectedMap.adaptive(expectedRecovery, u, weights(u, nowMs))
        return estimate(
            CalibrationCategory.RECUPERO, u, { map.getValue(it.rating) - it.standard }, nowMs,
            CalibrationConfig.TAU_POINTS, CalibrationConfig.SIGMA_POINTS, CalibrationConfig.MAD_MIN_POINTS,
            -CalibrationConfig.LIMIT_POINTS, CalibrationConfig.LIMIT_POINTS,
        ) { m, ramp -> ramp * m }
    }

    /**
     * [workouts]: voti agli allenamenti con la categoria; [mornings]: voti del mattino. [resets]: per categoria,
     * il momento dopo il quale i voti contano ancora (chi azzera esclude i voti precedenti, non li cancella).
     */
    fun compute(
        workouts: List<Pair<String, CalVote>>, mornings: List<CalVote>, nowMs: Long, resets: Map<String, Long> = emptyMap(),
    ): CalibrationV2State {
        fun alive(category: String, v: CalVote) = v.timeMs > (resets[category] ?: 0L)
        val byCategory = CalibrationCategory.strainCategories.associateWith { c ->
            strain(c, workouts.filter { it.first == c }.map { it.second }.filter { alive(c, it) }, nowMs)
        }
        val rec = recovery(mornings.filter { alive(CalibrationCategory.RECUPERO, it) }, nowMs)
        return CalibrationV2State(byCategory, rec)
    }

    /** Voto del mattino come campione: il tempo è l'inizio della giornata. */
    fun morningVote(date: String, rating: Int, standardRecovery: Int, zone: ZoneId = ZoneId.systemDefault()): CalVote =
        CalVote(date, LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli(), standardRecovery.toDouble(), rating)
}

/**
 * Lo sforzo è una curva saturante del carico (TRIMP): `sforzo = 21 × (1 − exp(−TRIMP/200))`. Le correzioni per categoria
 * si applicano al carico, non al numero già saturato: così la somma degli allenamenti torna con il totale del giorno.
 */
object StrainSpace {
    const val SCALE = 200.0
    private const val MAX_STRAIN = 20.99

    fun trimpOf(strain: Double): Double = -SCALE * ln(1 - strain.coerceIn(0.0, MAX_STRAIN) / 21.0)
    fun strainOf(trimp: Double): Double = 21.0 * (1 - exp(-max(0.0, trimp) / SCALE))

    /** Sforzo di un allenamento con il fattore della sua categoria applicato al carico. */
    fun workout(standard: Double, factor: Double): Double = strainOf(trimpOf(standard) * factor)

    /**
     * Sforzo del giorno: il carico fuori dagli allenamenti (giornata normale) non si scala; quello di ogni allenamento si
     * scala col fattore della sua categoria. [workouts]: sforzo standard e fattore di ciascuno.
     */
    fun day(standardDay: Double, workouts: List<Pair<Double, Double>>, extra: List<Pair<Double, Double>> = emptyList()): Double {
        val dayLoad = trimpOf(standardDay)
        val inWorkouts = workouts.sumOf { trimpOf(it.first) }
        val free = max(0.0, dayLoad - inWorkouts)
        // [extra]: allenamenti il cui carico non è nel battito della giornata (solo serie di Hevy): si sommano, non si tolgono.
        return strainOf(free + workouts.sumOf { trimpOf(it.first) * it.second } + extra.sumOf { trimpOf(it.first) * it.second })
    }
}

/**
 * Mappa «voto 1-5 → valore atteso». Di partenza fissa (M0). Se la persona usa bene la scala (almeno 10 voti effettivi e
 * voti abbastanza diversi tra loro) la mappa si sposta in parte (al massimo metà) verso la sua: il voto 3 resta ancorato
 * al valore M0(3), le altre posizioni seguono il rapporto tra la dispersione dei suoi valori e quella dei suoi voti.
 * Mai fuori dall'intervallo di M0. Costanti **[scelta]**.
 */
object ExpectedMap {
    val STRAIN = mapOf(1 to 3.0, 2 to 6.0, 3 to 10.0, 4 to 14.0, 5 to 18.0)
    val RECOVERY = mapOf(1 to 10.0, 2 to 30.0, 3 to 50.0, 4 to 70.0, 5 to 90.0)
    const val MIN_ESS = 10.0
    const val MIN_VOTE_SD = 0.35
    const val LAMBDA_SPAN = 20.0
    const val LAMBDA_MAX = 0.50

    private fun wMean(x: List<Double>, w: List<Double>) = x.indices.sumOf { x[it] * w[it] } / w.sum()
    private fun wSd(x: List<Double>, w: List<Double>): Double {
        val m = wMean(x, w)
        return sqrt(x.indices.sumOf { w[it] * (x[it] - m) * (x[it] - m) } / w.sum())
    }

    /** [votes] e [weights] (peso per età) devono avere la stessa lunghezza. */
    fun adaptive(m0: Map<Int, Double>, votes: List<CalVote>, weights: List<Double>): Map<Int, Double> {
        if (votes.size < 2 || votes.size != weights.size) return m0
        val sumW = weights.sum()
        val ess = sumW * sumW / weights.sumOf { it * it }
        val sv = wSd(votes.map { it.rating.toDouble() }, weights)
        if (ess < MIN_ESS || sv < MIN_VOTE_SD) return m0
        val sy = wSd(votes.map { it.standard }, weights)
        val lambda = ((ess - MIN_ESS) / LAMBDA_SPAN).coerceIn(0.0, LAMBDA_MAX)
        val lo = m0.values.min(); val hi = m0.values.max()
        val anchor = m0.getValue(3)
        return m0.mapValues { (v, base) ->
            val rel = (anchor + (v - 3) / sv * sy).coerceIn(lo, hi)
            (1 - lambda) * base + lambda * rel
        }
    }
}
