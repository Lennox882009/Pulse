package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Nei giorni di malessere: ancora malato, oppure guarito da poco (il margine di [SickDays.AFTER_HEALED] giorni). */
enum class SickPhase { ILL, RECOVERING }

/**
 * Giorni di malessere: dall'inizio di un malanno di tipo «malessere» fino a [AFTER_HEALED] giorni dopo la chiusura
 * (finché resta aperto, tutti i giorni dall'inizio). In quei giorni voti e parametri sono alterati: i valori si mostrano
 * com'erano, ma non entrano nella norma personale né nella calibrazione, e i voti non si chiedono.
 * Contano solo i malesseri registrati; gli infortuni no. Il margine di 2 giorni è una scelta, senza dati dietro.
 */
class SickDays(issues: List<HealthIssue> = emptyList()) {
    private val ranges: List<Pair<LocalDate, LocalDate?>> = issues.filter { it.type == IssueType.ILLNESS }.mapNotNull { i ->
        val start = parse(i.startDate) ?: return@mapNotNull null
        start to i.closedDate?.let(::parse)?.plusDays(AFTER_HEALED)
    }.sortedBy { it.first }

    /** Cambia solo quando cambiano i giorni esclusi: serve a sapere quando ricalcolare. */
    val signature: String = ranges.joinToString(",") { "${it.first}..${it.second ?: ""}" }

    operator fun contains(day: LocalDate): Boolean = ranges.any { (from, to) -> !day.isBefore(from) && (to == null || !day.isAfter(to)) }

    /** Per le frasi di consiglio: dal giorno di guarigione in poi è [SickPhase.RECOVERING]. */
    fun phase(day: LocalDate): SickPhase? = when {
        day !in this -> null
        ranges.any { (from, to) -> !day.isBefore(from) && (to == null || day.isBefore(to.minusDays(AFTER_HEALED))) } -> SickPhase.ILL
        else -> SickPhase.RECOVERING
    }

    fun contains(timeMs: Long, zone: ZoneId): Boolean = contains(Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate())

    /** Le risposte sul dolore che possono insegnare qualcosa: né la risposta né l'allenamento in giorni di malessere. */
    fun healthyDoms(answers: List<DomsAnswer>, zone: ZoneId = ZoneId.systemDefault()): List<DomsAnswer> =
        answers.filter { a -> !contains(a.timeMs, zone) && (a.workoutEndMs == null || !contains(a.workoutEndMs, zone)) }

    companion object {
        const val AFTER_HEALED = 2L

        private fun parse(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
    }
}
