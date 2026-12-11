package app.pulse.data

/** Cosa conviene fare oggi, dalle sole regole: recupero del Fitbit, sonno e muscoli riposati. */
object TodayAdvice {
    data class Advice(val title: String, val text: String)

    private fun names(l: List<MuscleState>, n: Int) = l.take(n).joinToString(", ") { Hevy.muscleName(it.muscle).lowercase() }

    /** Null se non c'è niente da dire: manca il recupero o hai già allenato oggi. */
    fun compute(recovery: Int?, sleepMin: Int?, report: BodyReport?, trainedToday: Boolean): Advice? {
        if (recovery == null || trainedToday) return null
        val ready = report?.ready.orEmpty()
        val resting = report?.resting.orEmpty()
        val hasMuscles = report != null && (ready.isNotEmpty() || resting.isNotEmpty())
        val sleepNote = if (sleepMin != null && sleepMin in 1 until 360) " Hai dormito poco (${sleepMin / 60} h ${"%02d".format(sleepMin % 60)} min): tieni bassa l'intensità." else ""
        return when {
            recovery < 34 -> Advice(
                "Oggi vai piano",
                "Recupero $recovery%: meglio riposo o una camminata leggera." +
                    (if (resting.isNotEmpty()) " Ancora in recupero: ${names(resting, 3)}." else "") + sleepNote,
            )
            recovery < 67 -> Advice(
                "Allenamento moderato",
                "Recupero $recovery%: una sessione contenuta va bene." + muscleLine(ready, resting, hasMuscles) + sleepNote,
            )
            else -> Advice(
                "Giornata giusta per spingere",
                "Recupero $recovery%: sei pronto per un allenamento impegnativo." + muscleLine(ready, resting, hasMuscles) + sleepNote,
            )
        }
    }

    private fun muscleLine(ready: List<MuscleState>, resting: List<MuscleState>, hasMuscles: Boolean): String = when {
        !hasMuscles -> ""
        ready.isNotEmpty() -> " Muscoli pronti: ${names(ready, 3)}."
        else -> " I muscoli principali sono ancora in recupero (${names(resting, 3)}): meglio cardio leggero."
    }
}
