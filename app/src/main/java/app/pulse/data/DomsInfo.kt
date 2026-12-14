package app.pulse.data

/** Risposta a «quanto sei indolenzito?» (0-5) per un muscolo dopo un allenamento. */
data class DomsAnswer(val muscle: String, val workoutId: String, val soreness: Int, val timeMs: Long)

/**
 * Il dolore muscolare dichiarato (DOMS) è **solo un'informazione**: si mostra nella scheda del muscolo e si dà al Coach
 * (se l'utente ha acconsentito ai dati di salute). Non entra in nessun calcolo, nemmeno nei tempi di recupero:
 * è un indolenzimento percepito, non una misura della riparazione muscolare.
 */
object DomsInfo {
    const val SHOW_DAYS = 7L

    /** L'ultima risposta su un muscolo, se recente. */
    fun latest(answers: List<DomsAnswer>, muscle: String, nowMs: Long): DomsAnswer? =
        answers.filter { it.muscle == muscle && it.timeMs >= nowMs - SHOW_DAYS * 86_400_000L }.maxByOrNull { it.timeMs }

    /** Un'ultima risposta per muscolo, dalla più recente. */
    fun recent(answers: List<DomsAnswer>, nowMs: Long): List<DomsAnswer> =
        answers.filter { it.timeMs >= nowMs - SHOW_DAYS * 86_400_000L }.groupBy { it.muscle }.map { (_, g) -> g.maxBy { it.timeMs } }.sortedByDescending { it.timeMs }

    fun label(a: DomsAnswer) = "Dolore segnalato: ${a.soreness}/5"
}
