package app.pulse.data

import kotlin.math.roundToInt

/** Obiettivi di cibo di oggi: quelli di base più un extra nei giorni di allenamento. */
data class DayGoals(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val bonusKcal: Int, val note: String?)

object GoalAdjust {
    const val MIN_WORKOUT_KCAL = 150
    private const val SHARE = 0.6
    private const val MAX_BONUS = 600
    private const val STRENGTH_PROTEIN_G = 15

    /**
     * Agli obiettivi di base si aggiunge il 60 % delle calorie bruciate allenandosi (al massimo 600 kcal, a 10 a 10),
     * in gran parte carboidrati; nei giorni di pesi le proteine salgono di 15 g.
     */
    fun compute(kcal: Int, protein: Int, carbs: Int, fat: Int, workoutKcal: Int, strength: Boolean, enabled: Boolean, baseSessionKcal: Int = 0): DayGoals {
        // Se la base già contiene la media degli allenamenti, con l'extra giornaliero si toglie (altrimenti si conterebbe due volte).
        if (enabled && baseSessionKcal > 0) {
            val g = compute(kcal - baseSessionKcal, protein, carbs - (baseSessionKcal / 4.0).roundToInt(), fat, workoutKcal, strength, true)
            return g.copy(note = (g.note?.let { "$it " } ?: "") + "La base di ${kcal - baseSessionKcal} kcal non include gli allenamenti: si aggiungono solo nei giorni in cui ti alleni.")
        }
        if (!enabled || (workoutKcal < MIN_WORKOUT_KCAL && !strength)) return DayGoals(kcal, protein, carbs, fat, 0, null)
        val bonus = if (workoutKcal >= MIN_WORKOUT_KCAL) ((workoutKcal * SHARE / 10).roundToInt() * 10).coerceAtMost(MAX_BONUS) else 0
        val extraProtein = (if (strength) STRENGTH_PROTEIN_G else 0) + (bonus * 0.15 / 4).roundToInt()
        val extraCarbs = (bonus * 0.65 / 4).roundToInt()
        val extraFat = (bonus * 0.20 / 9).roundToInt()
        val total = bonus + (if (strength) STRENGTH_PROTEIN_G * 4 else 0)
        val parts = listOfNotNull(
            if (bonus > 0) "+$bonus kcal per l'allenamento ($workoutKcal kcal bruciate)" else null,
            if (strength) "proteine +$STRENGTH_PROTEIN_G g (giorno di pesi)" else null,
        )
        return DayGoals(kcal + total, protein + extraProtein, carbs + extraCarbs, fat + extraFat, total, "Oggi " + parts.joinToString(", ") + ".")
    }
}
