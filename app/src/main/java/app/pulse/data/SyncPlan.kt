package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Decide quali giorni passati vanno ricalcolati dopo le modifiche lette da Health Connect. */
object SyncPlan {
    /** Giorni ricalcolati quando una modifica non dice a quale giorno appartiene (es. cancellazione). */
    const val UNKNOWN_CHANGE_DAYS = 7L
    const val MAX_PAST_DAYS = 14

    fun daysTouched(start: Instant, end: Instant, zone: ZoneId): Set<LocalDate> {
        val first = start.atZone(zone).toLocalDate()
        val last = end.atZone(zone).toLocalDate().let { if (it.isBefore(first)) first else it }
        return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toSet()
    }

    /** Giorni passati (prima di oggi), dal più recente, da ricalcolare. Oggi si ricalcola sempre a parte. */
    fun pastDaysToRecompute(
        changed: Set<LocalDate>,
        hasUnknownChange: Boolean,
        today: LocalDate,
        floor: LocalDate,
    ): List<LocalDate> {
        val days = changed.toMutableSet()
        if (hasUnknownChange) {
            (1..UNKNOWN_CHANGE_DAYS).forEach { days += today.minusDays(it) }
        }
        return days
            .filter { it.isBefore(today) && !it.isBefore(floor) }
            .sortedDescending()
            .take(MAX_PAST_DAYS)
    }
}
