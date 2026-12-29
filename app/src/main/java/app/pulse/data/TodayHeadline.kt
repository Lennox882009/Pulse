package app.pulse.data

import kotlin.math.ceil

/** La frase grande in cima a Oggi: dice cosa fare, dal Recupero, dallo sforzo già fatto e dal malessere. */
object TodayHeadline {

    fun compute(recovery: Int?, calibrating: Boolean, isToday: Boolean, strain: Double, phase: SickPhase?): String {
        when (phase) {
            SickPhase.ILL -> return if (isToday) "Stai poco bene: riposa." else "Giorno di malessere."
            SickPhase.RECOVERING -> return if (isToday) "Riprendi con calma." else "Giorno di ripresa."
            null -> Unit
        }
        if (calibrating || recovery == null) return if (isToday) "Servono ancora dati." else "Recupero non disponibile."
        val band = PulseThresholds.band(recovery)
        // Sui giorni passati non c'è niente da fare: solo com'era.
        if (!isToday) return when (band) {
            RecoveryBand.GOOD -> "Recupero alto."
            RecoveryBand.FAIR -> "Recupero medio."
            RecoveryBand.LOW -> "Recupero basso."
        }
        val goal = Scores.strainGoal(recovery)
        if (strain > goal.high) return "Sei oltre l'obiettivo di sforzo: ora recupera."
        if (band == RecoveryBand.LOW) return "Oggi punta a recuperare. Il Recupero è basso."
        val start = if (band == RecoveryBand.GOOD) "Puoi spingere. Sei recuperato e" else "Vai con equilibrio."
        if (strain >= goal.low) {
            return if (band == RecoveryBand.GOOD) "Obiettivo di sforzo raggiunto. Bel lavoro." else "Obiettivo di sforzo raggiunto."
        }
        val missing = ceil(goal.low - strain).toInt().coerceAtLeast(1)
        val points = if (missing == 1) "ti manca ancora 1 punto di sforzo." else "ti mancano ancora $missing punti di sforzo."
        return "$start " + if (band == RecoveryBand.GOOD) points else points.replaceFirstChar { it.uppercase() }
    }
}
