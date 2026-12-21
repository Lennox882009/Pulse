package app.pulse.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Quanto storico importare da Health Connect: tappe fisse, l'ultima è "tutto". */
object HistoryImport {
    const val ALL = -1
    const val EMPTY_STREAK_STOP = 60
    val steps: List<Int> = listOf(30, 60, 90, 180, 365, 730, 1825, ALL)

    fun indexOf(days: Int): Int = steps.indexOf(days).takeIf { it >= 0 } ?: steps.indexOfFirst { it != ALL && it >= days }.takeIf { it >= 0 } ?: steps.lastIndex

    fun label(days: Int): String = when {
        days == ALL -> "Tutto lo storico"
        days < 365 -> "Ultimi $days giorni"
        days == 365 -> "Ultimo anno"
        days % 365 == 0 -> "Ultimi ${days / 365} anni"
        else -> "Ultimi $days giorni"
    }

    /** Un giorno senza nessun dato: serve a capire quando si è risaliti oltre l'inizio dei dati. */
    fun isEmptyDay(m: DayMetrics): Boolean =
        m.sleep == null && m.napMin == 0 && m.hrv == null && m.rhr == null && m.steps <= 0L && m.workouts.isEmpty()
}

/** Scorrimento a finestre (settimana, mese…) dei grafici storici. */
object HistoryRange {
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

    /** Ultimo giorno della finestra [offset] (0 = quella che finisce oggi, 1 = la precedente…). */
    fun windowEnd(today: LocalDate, offset: Int, windowDays: Int): LocalDate = today.minusDays(offset.toLong() * windowDays)

    /** Quante finestre indietro si può andare finché c'è qualche dato (la più vecchia contiene [oldest]). */
    fun maxOffset(today: LocalDate, oldest: LocalDate?, windowDays: Int): Int {
        if (oldest == null || windowDays <= 0) return 0
        val span = ChronoUnit.DAYS.between(oldest, today).coerceAtLeast(0)
        return (span / windowDays).toInt()
    }

    fun label(end: LocalDate, windowDays: Int, today: LocalDate): String {
        val start = end.minusDays((windowDays - 1).toLong())
        val sameYear = start.year == today.year && end.year == today.year
        val f = if (sameYear) dayMonth else dayMonthYear
        return if (windowDays == 1) end.format(f) else "${start.format(f)} – ${end.format(f)}"
    }

    /** Scala del grafico a tutto schermo: 0 giorni, 1 settimane, 2 mesi. */
    fun bucketStart(date: LocalDate, scale: Int): LocalDate = when (scale) {
        1 -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        2 -> date.withDayOfMonth(1)
        else -> date
    }

    /** Raggruppa una serie giornaliera: media dei valori presenti, oppure somma con [sum]; null se il gruppo non ha dati. */
    fun bucket(series: List<Pair<LocalDate, Double?>>, scale: Int, sum: Boolean = false): List<Pair<LocalDate, Double?>> {
        if (scale == 0) return series
        val groups = LinkedHashMap<LocalDate, MutableList<Double>>()
        for ((d, v) in series) {
            val list = groups.getOrPut(bucketStart(d, scale)) { mutableListOf() }
            if (v != null) list += v
        }
        return groups.map { (start, vals) -> start to if (vals.isEmpty()) null else if (sum) vals.sum() else vals.average() }
    }
}
