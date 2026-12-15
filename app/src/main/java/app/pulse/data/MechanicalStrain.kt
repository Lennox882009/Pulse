package app.pulse.data

import java.time.Instant
import kotlin.math.max
import kotlin.math.min

/**
 * Sforzo dei pesi dalle serie di Hevy (stima meccanica) e sua unione con il battito.
 *
 * Costanti **[scelta]**, non validate da uno studio: 6,5 punti per serie ponderata, 0,35 punti al minuto di durata, peso
 * dell'RPE da 0,4 a 1,3, mix 60 % meccanico / 40 % cardio. Servono a non avere sforzo zero quando il battito manca;
 * si calibrano con i voti dell'utente come ogni altro sforzo.
 */
object MechanicalStrain {
    const val SOURCE_HYBRID = "IBRIDO_HEVY_CARDIO"
    const val SOURCE_MECH_ONLY = "SOLO_MECCANICO_CARDIO_MANCANTE"
    const val BADGE_MISSING_CARDIO = "Cardio mancante (stima da serie Hevy)"
    const val BADGE_NO_DATA = "Dati insufficienti (né serie né battiti)"

    const val POINTS_PER_SET = 6.5
    const val POINTS_PER_MINUTE = 0.35
    const val MECH_SHARE = 0.60
    const val MIN_COVERAGE = 0.50
    const val MAX_GAP_MIN = 5L
    private const val MIN_MIN = 10.0
    private const val MAX_MIN = 120.0

    /** Peso di una serie di lavoro: dall'RPE se valido (6-10), altrimenti dal tipo di serie. */
    fun setWeight(s: HevySet): Double {
        val rpe = s.rpe
        if (rpe != null && rpe in 6.0..10.0) return (0.5 + 0.7 * (rpe - 6.0) / 4.0).coerceIn(0.4, 1.3)
        return when (s.type) {
            "failure" -> 1.15
            "dropset" -> 0.90
            else -> 0.85
        }
    }

    /** TRIMP meccanico dell'allenamento di Hevy (riscaldamento escluso). Zero se non ci sono serie di lavoro. */
    fun trimp(w: HevyWorkout): Double {
        val s = w.exercises.sumOf { e -> e.sets.filter { it.counts }.sumOf { setWeight(it) } }
        if (s <= 0.0) return 0.0
        val minutes = ((w.endMs - w.startMs) / 60_000.0).coerceIn(MIN_MIN, MAX_MIN)
        return POINTS_PER_SET * s + POINTS_PER_MINUTE * minutes
    }

    /** Quota della seduta coperta da battito: conta solo gli intervalli tra due misure distanti al massimo 5 minuti. */
    fun coverage(times: List<Instant>, start: Instant, end: Instant): Double {
        val total = end.toEpochMilli() - start.toEpochMilli()
        if (total <= 0 || times.size < 2) return 0.0
        val ms = times.map { it.toEpochMilli() }.sorted()
        var covered = 0L
        for (i in 1 until ms.size) {
            val gap = ms[i] - ms[i - 1]
            if (gap <= MAX_GAP_MIN * 60_000L) covered += max(0L, min(ms[i], end.toEpochMilli()) - max(ms[i - 1], start.toEpochMilli()))
        }
        return (covered.toDouble() / total).coerceIn(0.0, 1.0)
    }

    data class Result(val trimp: Double, val source: String)

    /** Caso A: battito sufficiente, 0,60 meccanico + 0,40 cardio. Caso B: solo meccanico. Senza serie (caso C) non si chiama. */
    fun combine(mech: Double, cardioTrimp: Double?, coverage: Double): Result =
        if (cardioTrimp != null && coverage >= MIN_COVERAGE) Result(MECH_SHARE * mech + (1 - MECH_SHARE) * cardioTrimp, SOURCE_HYBRID)
        else Result(mech, SOURCE_MECH_ONLY)

    /** Etichetta da mostrare accanto allo sforzo, se serve. [source]: fonte salvata; [strain]: sforzo standard dell'allenamento. */
    fun badge(source: String?, strain: Double, isStrength: Boolean): String? = when {
        source == SOURCE_MECH_ONLY -> BADGE_MISSING_CARDIO
        source == null && isStrength && strain <= 0.0 -> BADGE_NO_DATA
        else -> null
    }
}
