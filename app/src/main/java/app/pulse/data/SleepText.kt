package app.pulse.data

/** Frasi sulla durata del sonno rispetto all'obiettivo (testabili senza Android). */
object SleepText {
    private fun duration(min: Int): String = when {
        min % 60 == 0 && min >= 60 -> if (min == 60) "1 ora" else "${min / 60} ore"
        min >= 60 -> "${min / 60}h ${min % 60}m"
        min == 1 -> "1 minuto"
        else -> "$min minuti"
    }

    fun goalDelta(asleepMin: Int, targetMin: Int): String {
        val goal = "obiettivo di ${duration(targetMin)}"
        val diff = asleepMin - targetMin
        return when {
            diff == 0 -> "Hai raggiunto il tuo $goal"
            diff < 0 -> "${duration(-diff)} sotto il tuo $goal"
            else -> "${duration(diff)} sopra il tuo $goal"
        }
    }
}
