package app.pulse.data

import java.time.LocalDate

/** Il dolore degli ultimi giorni annotati: l'ultima voce di ogni giorno, dal più vecchio al più recente. */
object PainTrend {
    fun recent(logs: List<PainLog>, days: Int = 5): List<Pair<LocalDate, Int>> =
        logs.groupBy { it.date }
            .mapNotNull { (date, list) ->
                val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
                d to list.maxBy { it.time }.pain
            }
            .sortedBy { it.first }
            .takeLast(days)
}
