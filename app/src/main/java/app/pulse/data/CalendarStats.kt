package app.pulse.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** Cosa c'è in un giorno del calendario: allenamenti fatti e allenamenti pianificati nel calendario del telefono. */
data class DayInfo(val workouts: List<WorkoutItem>, val planned: List<CalendarEvent>) {
    /** Intensità del giorno: lo sforzo più alto tra le sessioni (0–21). */
    val strain: Double get() = workouts.maxOfOrNull { it.strain } ?: 0.0
}

data class DateSpan(val from: LocalDate, val to: LocalDate) {
    val days: Long get() = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1
    operator fun contains(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
}

/** Quanti allenamenti di un tipo ("" = senza tipo) in un periodo. */
data class KindCount(val key: String, val label: String, val color: Int?, val count: Int, val minutes: Int)

/** Calcoli della pagina Calendario. Logica pura. */
object CalendarStats {
    fun byDay(workouts: List<WorkoutItem>, planned: List<CalendarEvent>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, DayInfo> {
        val w = workouts.groupBy { it.start.atZone(zone).toLocalDate() }
        val p = planned.groupBy { java.time.Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }
        return (w.keys + p.keys).associateWith { DayInfo(w[it].orEmpty().sortedBy { x -> x.start }, p[it].orEmpty().sortedBy { x -> x.startMillis }) }
    }

    /** Conteggio per tipo nel periodo, dal più frequente; "Senza tipo" in fondo se serve. */
    fun counts(workouts: List<WorkoutItem>, span: DateSpan, kindOf: (WorkoutItem) -> WorkoutKind?, zone: ZoneId = ZoneId.systemDefault()): List<KindCount> {
        val inSpan = workouts.filter { it.start.atZone(zone).toLocalDate() in span }
        val groups = inSpan.groupBy { kindOf(it)?.name ?: "" }
        val named = groups.filterKeys { it.isNotEmpty() }.map { (name, list) ->
            val k = kindOf(list.first())!!
            KindCount(name, k.label, k.color, list.size, list.sumOf { java.time.Duration.between(it.start, it.end).toMinutes().toInt() })
        }.sortedWith(compareByDescending<KindCount> { it.count }.thenBy { it.label })
        val none = groups[""]?.let { list ->
            listOf(KindCount("", "Senza tipo", null, list.size, list.sumOf { java.time.Duration.between(it.start, it.end).toMinutes().toInt() }))
        }.orEmpty()
        return named + none
    }

    /** Il periodo di pari lunghezza che precede [s]. */
    fun previous(s: DateSpan): DateSpan = DateSpan(s.from.minusDays(s.days), s.from.minusDays(1))

    /** Inizio della stagione sportiva (1 settembre) che contiene [today]. */
    fun seasonStart(today: LocalDate): LocalDate =
        LocalDate.of(if (today.monthValue >= 9) today.year else today.year - 1, 9, 1)

    fun week(today: LocalDate) = DateSpan(today.with(DayOfWeek.MONDAY), today.with(DayOfWeek.MONDAY).plusDays(6))
    fun month(today: LocalDate) = DateSpan(today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()))
    /** Stagione sportiva (1 settembre – 31 agosto) che contiene [ref]. */
    fun season(ref: LocalDate) = seasonStart(ref).let { DateSpan(it, it.plusYears(1).minusDays(1)) }

    /** Differenza di conteggio per tipo tra il periodo attuale e quello di confronto (chiave → +/-). */
    fun delta(cur: List<KindCount>, other: List<KindCount>): Map<String, Int> {
        val o = other.associate { it.key to it.count }
        val keys = cur.map { it.key } + other.map { it.key }
        return keys.distinct().associateWith { k -> (cur.firstOrNull { it.key == k }?.count ?: 0) - (o[k] ?: 0) }
    }
}
