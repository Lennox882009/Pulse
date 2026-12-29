package app.pulse.data

/** Cosa conviene fare oggi, dalle sole regole: recupero del Fitbit, sonno e muscoli riposati. */
object TodayAdvice {
    /** Proposta di recupero tra i preferiti dell'utente, sulle zone più in recupero. Non promette effetti sul recupero muscolare. */
    data class RecoveryTip(val type: String, val zones: List<String>, val minutes: Int, val text: String)

    data class Advice(val title: String, val text: String, val tip: RecoveryTip? = null)

    const val TIP_MINUTES = 10

    fun recoveryTip(favourites: List<String>, report: BodyReport?, dayOfYear: Int): RecoveryTip? {
        if (favourites.isEmpty() || report == null) return null
        val zones = report.resting.take(3).map { it.muscle }
        if (zones.isEmpty()) return null
        val type = favourites[Math.floorMod(dayOfYear, favourites.size)]
        val where = zones.joinToString(", ") { Hevy.muscleName(it).lowercase() }
        return RecoveryTip(type, zones, TIP_MINUTES, "Se ti va: $type su $where, $TIP_MINUTES min.")
    }

    private fun names(l: List<MuscleState>, n: Int) = l.take(n).joinToString(", ") { Hevy.muscleName(it.muscle).lowercase() }

    /** Null se non c'è niente da dire: manca il recupero o hai già allenato oggi. */
    fun compute(
        recovery: Int?, sleepMin: Int?, report: BodyReport?, trainedToday: Boolean,
        favourites: List<String> = emptyList(), dayOfYear: Int = 0, phase: SickPhase? = null,
    ): Advice? {
        // Con un malessere il Recupero non decide niente, e senza Recupero il consiglio c'è lo stesso.
        val base = when {
            phase == null -> computeBase(recovery, sleepMin, report, trainedToday)
            trainedToday -> null
            phase == SickPhase.ILL -> return Advice(
                "Oggi riposa",
                "Hai un malessere registrato: niente allenamento, anche se il Recupero è alto. Se peggiora, senti un medico. Se sei già guarito, chiudilo in Salute.",
            )
            else -> Advice("Riprendi con calma", "Sei guarito da poco: se ti alleni tieni bassa l'intensità, anche se il Recupero è alto.")
        } ?: return null
        val tip = recoveryTip(favourites, report, dayOfYear)
        return if (tip == null) base else base.copy(text = base.text + " " + tip.text, tip = tip)
    }

    private fun computeBase(recovery: Int?, sleepMin: Int?, report: BodyReport?, trainedToday: Boolean): Advice? {
        if (recovery == null || trainedToday) return null
        val ready = report?.ready.orEmpty()
        val resting = report?.resting.orEmpty()
        val hasMuscles = report != null && (ready.isNotEmpty() || resting.isNotEmpty())
        val sleepNote = if (sleepMin != null && sleepMin in 1 until 360) " Hai dormito poco (${sleepMin / 60} h ${"%02d".format(sleepMin % 60)} min): tieni bassa l'intensità." else ""
        return when {
            PulseThresholds.band(recovery) == RecoveryBand.LOW -> Advice(
                "Oggi vai piano",
                "Recupero $recovery%: meglio riposo o una camminata leggera." +
                    (if (resting.isNotEmpty()) " Ancora in recupero: ${names(resting, 3)}." else "") + sleepNote,
            )
            PulseThresholds.band(recovery) == RecoveryBand.FAIR -> Advice(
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
