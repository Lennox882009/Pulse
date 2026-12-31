package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Quali allenamenti mostrare. */
enum class WorkoutFilter { ALL, GYM, OTHER }

/** Ampiezza di un periodo dello storico. */
enum class PeriodSpan { WEEK, MONTH, YEAR }

/** Un periodo dello storico; [end] è compreso. */
data class Period(val span: PeriodSpan, val start: LocalDate, val end: LocalDate) {
    operator fun contains(d: LocalDate): Boolean = !d.isBefore(start) && !d.isAfter(end)
}

/** Quanti allenamenti, divisi tra palestra e altri sport, e per quanti minuti. */
data class Tally(val gym: Int, val other: Int, val minutes: Int) {
    val count: Int get() = gym + other
}

/** Una barra di un grafico: un giorno, una settimana o un mese. */
data class Bucket(val start: LocalDate, val end: LocalDate, val tally: Tally)

/** Con quale periodo e filtro aprire lo Storico (per il Coach). */
data class HistoryRequest(val period: Period, val filter: WorkoutFilter)

/** Raggruppamenti e confronti dello storico degli allenamenti. Logica pura. */
object WorkoutHistory {
    private val monthName = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

    /** Palestra: le sedute di Hevy e i pesi registrati da altre app. Tutto il resto è «altri sport». */
    fun isGym(w: WorkoutItem): Boolean = w.id.startsWith("hevy-") ||
        w.type == ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING ||
        w.type == ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING

    fun filter(workouts: List<WorkoutItem>, filter: WorkoutFilter): List<WorkoutItem> = when (filter) {
        WorkoutFilter.ALL -> workouts
        WorkoutFilter.GYM -> workouts.filter(::isGym)
        WorkoutFilter.OTHER -> workouts.filterNot(::isGym)
    }

    fun day(w: WorkoutItem, zone: ZoneId): LocalDate = w.start.atZone(zone).toLocalDate()

    fun inPeriod(workouts: List<WorkoutItem>, p: Period, zone: ZoneId): List<WorkoutItem> = workouts.filter { day(it, zone) in p }

    fun tally(workouts: List<WorkoutItem>): Tally {
        val gym = workouts.count(::isGym)
        return Tally(gym, workouts.size - gym, workouts.sumOf { Duration.between(it.start, it.end).toMinutes().toInt().coerceAtLeast(0) })
    }

    fun period(span: PeriodSpan, date: LocalDate): Period = when (span) {
        PeriodSpan.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { Period(span, it, it.plusDays(6)) }
        PeriodSpan.MONTH -> Period(span, date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()))
        PeriodSpan.YEAR -> Period(span, date.withDayOfYear(1), date.with(TemporalAdjusters.lastDayOfYear()))
    }

    fun shift(p: Period, steps: Long): Period = period(
        p.span,
        when (p.span) {
            PeriodSpan.WEEK -> p.start.plusWeeks(steps)
            PeriodSpan.MONTH -> p.start.plusMonths(steps)
            PeriodSpan.YEAR -> p.start.plusYears(steps)
        },
    )

    fun title(p: Period): String = when (p.span) {
        PeriodSpan.WEEK -> "${dayMonth.format(p.start)} – ${dayMonth.format(p.end)} ${p.end.year}"
        PeriodSpan.MONTH -> "${monthName.format(p.start).replaceFirstChar { it.uppercase() }} ${p.start.year}"
        PeriodSpan.YEAR -> p.start.year.toString()
    }

    /**
     * Confronto del numero di allenamenti con il periodo precedente. Se il periodo è ancora in corso si guardano
     * solo gli stessi giorni di quello prima. Null se lo storico non copre il periodo precedente fin dall'inizio.
     * [history] sono tutti gli allenamenti (dicono da quando ci sono dati), [shown] quelli del filtro scelto.
     */
    fun comparison(history: List<WorkoutItem>, shown: List<WorkoutItem>, p: Period, today: LocalDate, zone: ZoneId): String? {
        val previous = shift(p, -1)
        val first = history.minOfOrNull { day(it, zone) } ?: return null
        if (first.isAfter(previous.start.plusDays(6))) return null
        val until = if (today in p) minOf(previous.start.plusDays(ChronoUnit.DAYS.between(p.start, today)), previous.end) else previous.end
        val partial = until.isBefore(previous.end)
        val diff = inPeriod(shown, p, zone).size - inPeriod(shown, Period(p.span, previous.start, until), zone).size
        val suffix = if (!partial) "" else if (p.span == PeriodSpan.WEEK) " allo stesso giorno" else " alla stessa data"
        val base = when (p.span) {
            PeriodSpan.WEEK -> if (diff == 0) "come la settimana prima" else "della settimana prima"
            PeriodSpan.MONTH -> monthName.format(previous.start).let { if (diff == 0) "come $it" else "di $it" }
            PeriodSpan.YEAR -> if (diff == 0) "come il ${previous.start.year}" else "del ${previous.start.year}"
        }
        return when {
            diff > 0 -> "$diff in più $base$suffix"
            diff < 0 -> "${-diff} in meno $base$suffix"
            else -> "$base$suffix".replaceFirstChar { it.uppercase() }
        }
    }

    /**
     * Legge la richiesta di apertura dello Storico: [span] «settimana», «mese» o «anno»; [date] AAAA-MM-GG, AAAA-MM
     * o AAAA; [filter] «palestra» o «altri sport». Quello che manca o non si capisce vale mese corrente e tutti.
     */
    fun request(span: String?, date: String?, filter: String?, today: LocalDate): HistoryRequest {
        val text = date?.trim().orEmpty()
        val parsed = runCatching {
            when (text.length) {
                4 -> LocalDate.of(text.toInt(), 1, 1)
                7 -> LocalDate.parse("$text-01")
                else -> LocalDate.parse(text)
            }
        }.getOrNull()
        val chosen = when (span?.trim()?.lowercase()) {
            "settimana" -> PeriodSpan.WEEK
            "mese" -> PeriodSpan.MONTH
            "anno" -> PeriodSpan.YEAR
            else -> if (parsed != null && text.length == 4) PeriodSpan.YEAR else PeriodSpan.MONTH
        }
        // Un periodo tutto nel futuro non ha niente da mostrare: si apre quello di oggi.
        val day = parsed?.takeUnless { period(chosen, it).start.isAfter(today) } ?: today
        val f = filter?.trim()?.lowercase().orEmpty()
        return HistoryRequest(
            period(chosen, day),
            when {
                f.startsWith("palestra") -> WorkoutFilter.GYM
                f.startsWith("altr") -> WorkoutFilter.OTHER
                else -> WorkoutFilter.ALL
            },
        )
    }

    private fun bucket(workouts: List<WorkoutItem>, start: LocalDate, end: LocalDate, zone: ZoneId) =
        Bucket(start, end, tally(workouts.filter { day(it, zone).let { d -> !d.isBefore(start) && !d.isAfter(end) } }))

    /** Un giorno per barra, da [from] a [to] compresi. */
    fun days(workouts: List<WorkoutItem>, from: LocalDate, to: LocalDate, zone: ZoneId): List<Bucket> =
        (0..ChronoUnit.DAYS.between(from, to)).map { from.plusDays(it).let { d -> bucket(workouts, d, d, zone) } }

    /** Le settimane (da lunedì) di un mese, tagliate ai giorni del mese. */
    fun weeks(workouts: List<WorkoutItem>, month: Period, zone: ZoneId): List<Bucket> {
        val out = ArrayList<Bucket>()
        var start = month.start
        while (!start.isAfter(month.end)) {
            val end = minOf(start.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)), month.end)
            out += bucket(workouts, start, end, zone)
            start = end.plusDays(1)
        }
        return out
    }

    /** I dodici mesi di un anno. */
    fun months(workouts: List<WorkoutItem>, year: Period, zone: ZoneId): List<Bucket> = (0L..11L).map { i ->
        val start = year.start.plusMonths(i)
        bucket(workouts, start, start.with(TemporalAdjusters.lastDayOfMonth()), zone)
    }

    /** Sforzo totale di ognuno degli ultimi 7 giorni, dal più vecchio a oggi. */
    fun lastSevenStrain(workouts: List<WorkoutItem>, today: LocalDate, zone: ZoneId): List<Pair<LocalDate, Double>> {
        val perDay = workouts.groupBy { day(it, zone) }
        return (6L downTo 0L).map { back -> today.minusDays(back).let { d -> d to (perDay[d]?.sumOf { it.strain } ?: 0.0) } }
    }
}
