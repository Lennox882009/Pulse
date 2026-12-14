package app.pulse.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Risposte alle domande iniziali. */
data class SetupInput(
    val sex: String, // "female", "male" oppure "unspecified"
    val age: Int,
    val heightCm: Int,
    val weightKg: Float,
    val direction: String, // "lose", "maintain", "gain"
    val targetKg: Float,
    val pace: String, // "slow", "normal", "fast"
    val activity: String, // "low", "mid", "high": come ti muovi fuori dagli allenamenti
    val sessionsPerWeek: Int,
    val sleepHours: Float, // ore che dormi di solito
)

data class SetupResult(
    val bmr: Int,
    val tdee: Int,
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val sleepH: Float,
    val waterMl: Int,
    val targetKg: Float,
    /** Come sono stati calcolati i numeri, in frasi brevi. */
    val notes: List<String>,
    /** Vero se il fabbisogno comprende la media di 300 kcal a seduta. */
    val includesSessions: Boolean = true,
)

/** Calcolo degli obiettivi con formule fisse: stessi dati, stessi numeri. */
object GoalCalc {
    private const val KCAL_PER_SESSION = 300
    private const val KCAL_PER_KG = 7700.0

    fun activityFactor(level: String): Double = when (level) {
        "low" -> 1.2
        "high" -> 1.5
        else -> 1.35
    }

    fun bmr(i: SetupInput): Double {
        val base = 10.0 * i.weightKg + 6.25 * i.heightCm - 5.0 * i.age
        return base + when (i.sex) {
            "male" -> 5.0
            "female" -> -161.0
            else -> -78.0
        }
    }

    private fun floorKcal(sex: String) = when (sex) {
        "male" -> 1500
        "female" -> 1200
        else -> 1350
    }

    fun dailyDelta(direction: String, pace: String): Int = when (direction) {
        "lose" -> when (pace) { "slow" -> -275; "fast" -> -750; else -> -550 }
        "gain" -> when (pace) { "slow" -> 150; "fast" -> 450; else -> 300 }
        else -> 0
    }

    /** Peso obiettivo proposto quando l'utente non ne ha ancora scelto uno. */
    fun suggestedTarget(direction: String, weightKg: Float): Float = when (direction) {
        "lose" -> ((weightKg * 0.92f) * 2).roundToInt() / 2f
        "gain" -> ((weightKg * 1.05f) * 2).roundToInt() / 2f
        else -> weightKg
    }

    fun sleepTarget(habitualHours: Float): Float =
        if (habitualHours < 7f) 8f else (min(habitualHours, 9f) * 2).roundToInt() / 2f

    private fun round5(v: Double) = ((v / 5.0).roundToInt() * 5)

    /**
     * [includeSessions]: aggiunge al fabbisogno la media di 300 kcal a seduta. Va spento se i giorni di allenamento
     * ricevono già un extra (opzione «Seguono l'allenamento»), altrimenti la stessa spesa si conta due volte.
     */
    fun sessionKcal(i: SetupInput): Double = i.sessionsPerWeek.coerceIn(0, 14) * KCAL_PER_SESSION / 7.0

    fun compute(i: SetupInput, includeSessions: Boolean = true): SetupResult {
        val notes = mutableListOf<String>()
        val bmr = bmr(i)
        val tdee = bmr * activityFactor(i.activity) + if (includeSessions) sessionKcal(i) else 0.0
        notes += "Metabolismo a riposo circa ${bmr.roundToInt()} kcal; con le tue attività il fabbisogno è circa ${tdee.roundToInt()} kcal al giorno" + (if (includeSessions) "." else " (senza gli allenamenti: nei giorni in cui ti alleni si aggiungono).")

        var delta = dailyDelta(i.direction, i.pace)
        if (delta < 0 && -delta > tdee * 0.20) {
            delta = -(tdee * 0.20).roundToInt()
            notes += "Ho limitato il deficit al 20% del fabbisogno."
        }
        var kcal = (tdee + delta).roundToInt()
        val floor = floorKcal(i.sex)
        if (kcal < floor) {
            kcal = floor
            notes += "Non scendo sotto $floor kcal al giorno, minimo di sicurezza."
        }
        kcal = round5(kcal.toDouble())
        notes += when {
            delta < 0 -> "Obiettivo calorie: fabbisogno meno ${-delta} kcal."
            delta > 0 -> "Obiettivo calorie: fabbisogno più $delta kcal."
            else -> "Obiettivo calorie: pari al fabbisogno, per mantenere il peso."
        }

        val perKg = when (i.direction) { "lose" -> 2.0; "gain" -> 1.8; else -> 1.6 }
        val protein = round5(perKg * i.weightKg)
        val fat = round5(kcal * 0.25 / 9.0)
        val carbs = max(0, round5((kcal - 4.0 * protein - 9.0 * fat) / 4.0))
        notes += "Proteine ${"%.1f".format(perKg).replace('.', ',')} g per kg, grassi 25% delle calorie, carboidrati il resto."

        val water = (((35.0 * i.weightKg) / 100.0).roundToInt() * 100).coerceIn(1500, 4000)
        val sleep = sleepTarget(i.sleepHours)
        val target = if (i.direction == "maintain") i.weightKg else i.targetKg
        if (i.direction != "maintain" && delta != 0) {
            val weeks = kotlin.math.abs(target - i.weightKg) / (kotlin.math.abs(delta) * 7.0 / KCAL_PER_KG)
            if (weeks.isFinite() && weeks > 0) notes += "A questo ritmo arrivi a ${"%.1f".format(target).replace('.', ',')} kg in circa ${weeks.roundToInt().coerceAtLeast(1)} settimane."
        }
        return SetupResult(bmr.roundToInt(), tdee.roundToInt(), kcal, protein, carbs, fat, sleep, water, target, notes, includeSessions)
    }
}
