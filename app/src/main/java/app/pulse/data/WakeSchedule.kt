package app.pulse.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * A che ora ci si vuole svegliare: un orario per giorno della settimana e, volendo, un'eccezione per una sola data.
 * Non suona nessuna sveglia: serve a calcolare quando andare a letto.
 */
data class WakeSchedule(
    /** Da lunedì a domenica, in minuti dalla mezzanotte; null = quel giorno non è programmato. */
    val week: List<Int?>,
    val overrideDate: LocalDate? = null,
    /** Con [overrideDate] impostata, null vuol dire "quel giorno salta". */
    val overrideMin: Int? = null,
) {
    fun weekly(date: LocalDate): Int? = week.getOrNull(date.dayOfWeek.value - 1)

    fun isOverridden(date: LocalDate): Boolean = date == overrideDate

    /** L'orario che vale in [date]; null se non è programmata o è saltata. */
    fun wakeFor(date: LocalDate): Int? = if (isOverridden(date)) overrideMin else weekly(date)

    /** Eccezione per [date]; se coincide con la programmazione non serve tenerla. */
    fun withOverride(date: LocalDate, min: Int?): WakeSchedule =
        if (min == weekly(date)) withoutOverride() else copy(overrideDate = date, overrideMin = min)

    fun withoutOverride(): WakeSchedule = copy(overrideDate = null, overrideMin = null)

    fun withDays(days: Collection<DayOfWeek>, min: Int?): WakeSchedule =
        copy(week = week.mapIndexed { i, old -> if (days.any { it.value == i + 1 }) min else old })

    /** "lun–ven 07:00 · sab–dom 09:00". */
    fun summary(): String {
        val groups = mutableListOf<Triple<Int, Int, Int>>() // primo giorno, ultimo giorno, orario
        week.forEachIndexed { i, min ->
            if (min == null) return@forEachIndexed
            val last = groups.lastOrNull()
            if (last != null && last.second == i - 1 && last.third == min) groups[groups.size - 1] = Triple(last.first, i, min)
            else groups.add(Triple(i, i, min))
        }
        if (groups.isEmpty()) return "nessun giorno programmato"
        if (groups.size == 1 && groups[0].first == 0 && groups[0].second == 6) return "ogni giorno ${SleepPlanner.fmt(groups[0].third)}"
        return groups.joinToString(" · ") { (a, b, min) -> (if (a == b) SHORT[a] else "${SHORT[a]}–${SHORT[b]}") + " " + SleepPlanner.fmt(min) }
    }

    fun encodeWeek(): String = week.joinToString(",") { it?.toString().orEmpty() }

    fun encodeOverride(): String = overrideDate?.let { "$it|${overrideMin?.toString().orEmpty()}" }.orEmpty()

    /**
     * Applica una richiesta scritta a parole (dal Coach). [quando]: "domani", "tutti", "feriali", "weekend" o giorni
     * separati da virgola; [ora]: "HH:MM", "salta" oppure "normale" (solo per domani). Null se non si capisce.
     */
    fun apply(quando: String?, ora: String?, next: LocalDate): WakeSchedule? {
        val whenText = quando?.trim()?.lowercase().orEmpty()
        val timeText = ora?.trim()?.lowercase().orEmpty()
        val min = QuietHours.parse(timeText)
        val skip = timeText.startsWith("salt") || timeText == "nessuna"
        if (whenText == "domani" || whenText == "oggi") return when {
            min != null -> withOverride(next, min)
            skip -> withOverride(next, null)
            timeText.startsWith("norm") -> withoutOverride()
            else -> null
        }
        val days = parseDays(whenText) ?: return null
        return when {
            min != null -> withDays(days, min)
            skip -> withDays(days, null)
            else -> null
        }
    }

    companion object {
        /** Prima di quest'ora la mattina "di domani" è ancora quella che sta arrivando. */
        private const val NIGHT_END_HOUR = 4
        val SHORT = listOf("lun", "mar", "mer", "gio", "ven", "sab", "dom")

        /** La mattina a cui si riferisce "stanotte". */
        fun nextWakeDate(now: LocalDateTime): LocalDate =
            if (now.hour < NIGHT_END_HOUR) now.toLocalDate() else now.toLocalDate().plusDays(1)

        fun parseDays(text: String): List<DayOfWeek>? {
            val t = text.trim().lowercase()
            if (t == "tutti") return DayOfWeek.values().toList()
            if (t == "feriali") return DayOfWeek.values().take(5)
            if (t == "weekend") return DayOfWeek.values().drop(5)
            val parts = t.split(',', ' ', ';').filter { it.isNotBlank() && it != "e" }
            val days = parts.map { p -> SHORT.indexOfFirst { p.startsWith(it) }.takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1) } }
            return if (days.isEmpty() || days.any { it == null }) null else days.filterNotNull()
        }

        /** [week] null = mai programmata: ogni giorno all'orario scelto alla configurazione ([defaultMin]). */
        fun decode(week: String?, override: String?, defaultMin: Int): WakeSchedule {
            val days = week?.split(',')?.takeIf { it.size == 7 }?.map { it.toIntOrNull()?.takeIf { m -> m in 0..1439 } }
                ?: List(7) { defaultMin }
            val parts = override?.split('|')
            val date = parts?.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return WakeSchedule(days, date, date?.let { parts.getOrNull(1)?.toIntOrNull()?.takeIf { m -> m in 0..1439 } })
        }
    }
}
