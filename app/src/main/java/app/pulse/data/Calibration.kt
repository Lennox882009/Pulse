package app.pulse.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Valutazione di un allenamento (1-5) con lo sforzo standard che l'app aveva calcolato in quel momento. */
data class WorkoutSample(val strain: Double, val rating: Int)

/** Valutazione del mattino (1-5) con il Recupero standard di quel giorno. */
data class MorningSample(val recovery: Int, val rating: Int)

/** Stato della calibrazione personale: quanto sforzo e recupero vanno corretti rispetto alla scala standard. */
data class CalibrationState(
    val strainFactor: Double = 1.0,
    val recoveryShift: Int = 0,
    val workoutCount: Int = 0,
    val morningCount: Int = 0,
) {
    val isDefault get() = strainFactor == 1.0 && recoveryShift == 0
}

/**
 * Calibra la scala di sforzo e di recupero sulla persona, confrontando i voti 1-5 con i valori calcolati.
 * Con pochi voti la correzione è minima (si resta sulla scala standard) e cresce col numero di valutazioni.
 */
object Calibration {
    /** Con questo numero di voti la correzione pesa a metà del suo valore pieno. */
    const val PRIOR = 8.0

    /** Sforzo standard (0-21) che corrisponde a ciascun voto di fatica percepita. */
    private val expectedStrain = mapOf(1 to 3.0, 2 to 6.0, 3 to 10.0, 4 to 14.0, 5 to 18.0)

    /** Recupero standard (0-100) che corrisponde a ciascun voto di "come mi sento". */
    private val expectedRecovery = mapOf(1 to 10, 2 to 30, 3 to 50, 4 to 70, 5 to 90)

    private fun weight(n: Int) = n / (n + PRIOR)

    fun strainFactor(samples: List<WorkoutSample>): Double {
        val usable = samples.filter { it.strain >= 1.0 && it.rating in 1..5 }
        if (usable.isEmpty()) return 1.0
        val logs = usable.map { ln((expectedStrain.getValue(it.rating) / it.strain).coerceIn(0.4, 2.5)) }
        return exp(weight(usable.size) * logs.average()).coerceIn(0.6, 1.6)
    }

    fun recoveryShift(samples: List<MorningSample>): Int {
        val usable = samples.filter { it.rating in 1..5 }
        if (usable.isEmpty()) return 0
        val diffs = usable.map { expectedRecovery.getValue(it.rating) - it.recovery }
        return (weight(usable.size) * diffs.average()).roundToInt().coerceIn(-15, 15)
    }

    fun state(workouts: List<WorkoutSample>, mornings: List<MorningSample>) = CalibrationState(
        strainFactor = strainFactor(workouts),
        recoveryShift = recoveryShift(mornings),
        workoutCount = workouts.count { it.strain >= 1.0 && it.rating in 1..5 },
        morningCount = mornings.count { it.rating in 1..5 },
    )

    fun personalStrain(standard: Double, factor: Double): Double = (standard * factor).coerceIn(0.0, 21.0)

    fun personalRecovery(standard: Int?, shift: Int): Int? = standard?.let { (it + shift).coerceIn(0, 100) }
}
