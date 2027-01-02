package app.pulse.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Come è andata una notte, dal suo punteggio. */
enum class NightGrade { GOOD, FAIR, POOR, UNRATED }

/** Una notte nello storico; [date] è il giorno del risveglio, [napMin] i riposi a parte di quel giorno. */
data class SleepNight(
    val date: LocalDate,
    val minutes: Int,
    val napMin: Int = 0,
    val score: Int? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
) {
    /** Il riposo del giorno, notte più pisolini: è il numero delle medie, come nel resto dell'app. */
    val totalMin: Int get() = minutes + napMin
    val grade: NightGrade
        get() = when {
            score == null || score <= 0 -> NightGrade.UNRATED
            score >= SleepHistory.GOOD_FROM -> NightGrade.GOOD
            score >= SleepHistory.FAIR_FROM -> NightGrade.FAIR
            else -> NightGrade.POOR
        }
}

/** I numeri di un periodo. [avgMin] e [avgScore] sono null se non c'è niente da mediare. */
data class SleepTally(
    val nights: Int,
    val avgMin: Int?,
    val avgScore: Int?,
    val good: Int,
    val poor: Int,
    val napped: Boolean,
)

/** Un mese dentro la vista dell'anno. */
data class SleepMonth(val start: LocalDate, val tally: SleepTally, val deltaMin: Int?)

/** Raggruppamenti e confronti dello storico del sonno. Logica pura. */
object SleepHistory {
    const val GOOD_FROM = 80
    const val FAIR_FROM = 65

    private val monthName = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

    fun inPeriod(nights: Map<LocalDate, SleepNight>, p: Period): List<SleepNight> =
        nights.values.filter { it.date in p }.sortedBy { it.date }

    fun tally(nights: List<SleepNight>): SleepTally {
        val scores = nights.filter { it.grade != NightGrade.UNRATED }.mapNotNull { it.score }
        return SleepTally(
            nights = nights.size,
            avgMin = if (nights.isEmpty()) null else nights.map { it.totalMin }.average().roundToInt(),
            avgScore = if (scores.isEmpty()) null else scores.average().roundToInt(),
            good = nights.count { it.grade == NightGrade.GOOD },
            poor = nights.count { it.grade == NightGrade.POOR },
            napped = nights.any { it.napMin > 0 },
        )
    }

    /**
     * Il periodo con cui confrontare [p]. Se [p] è ancora in corso si guardano solo gli stessi giorni di quello
     * prima. Le medie si fanno sulle notti che ci sono, quindi non serve che lo storico copra tutto il periodo.
     */
    fun previousRange(p: Period, today: LocalDate): Period {
        val previous = WorkoutHistory.shift(p, -1)
        if (today !in p) return previous
        val until = minOf(previous.start.plusDays(ChronoUnit.DAYS.between(p.start, today)), previous.end)
        return previous.copy(end = until)
    }

    /** Come si chiama il periodo prima: «novembre», «2025», «la settimana prima». */
    fun previousName(p: Period): String {
        val previous = WorkoutHistory.shift(p, -1)
        return when (p.span) {
            PeriodSpan.WEEK -> "la settimana prima"
            PeriodSpan.MONTH -> monthName.format(previous.start)
            PeriodSpan.YEAR -> previous.start.year.toString()
        }
    }

    /** Etichetta corta di un periodo per le barre del confronto. */
    fun shortName(p: Period): String = when (p.span) {
        PeriodSpan.WEEK -> "${dayMonth.format(p.start)} – ${dayMonth.format(WorkoutHistory.period(PeriodSpan.WEEK, p.start).end)}"
        PeriodSpan.MONTH -> monthName.format(p.start).replaceFirstChar { it.uppercase() }
        PeriodSpan.YEAR -> p.start.year.toString()
    }

    /** «16 min», «1h 5m»: una differenza di durata senza segno. */
    fun span(minutes: Int): String = abs(minutes).let { if (it < 60) "$it min" else "${it / 60}h ${it % 60}m" }

    /** «16 min in più», «8 min in meno», «uguale». */
    fun delta(minutes: Int): String = when {
        minutes > 0 -> "${span(minutes)} in più"
        minutes < 0 -> "${span(minutes)} in meno"
        else -> "uguale"
    }

    /** La frase sotto la media: «16 min in più di novembre». Null se uno dei due periodi è vuoto. */
    fun comparison(current: SleepTally, previous: SleepTally, p: Period, today: LocalDate): String? {
        val now = current.avgMin ?: return null
        val before = previous.avgMin ?: return null
        val diff = now - before
        val name = previousName(p)
        val base = when {
            diff == 0 && p.span == PeriodSpan.YEAR -> "Come il $name"
            diff == 0 -> "Come $name"
            p.span == PeriodSpan.WEEK -> "${delta(diff)} della settimana prima"
            p.span == PeriodSpan.YEAR -> "${delta(diff)} del $name"
            else -> "${delta(diff)} di $name"
        }
        return if (today in p) "$base, fino alla stessa data" else base
    }

    /** I mesi di un anno che hanno almeno una notte, ognuno con la differenza dal mese prima. */
    fun months(nights: Map<LocalDate, SleepNight>, year: Period): List<SleepMonth> = (0L..11L).mapNotNull { i ->
        val month = WorkoutHistory.period(PeriodSpan.MONTH, year.start.plusMonths(i))
        val t = tally(inPeriod(nights, month))
        if (t.nights == 0) return@mapNotNull null
        val before = tally(inPeriod(nights, WorkoutHistory.shift(month, -1))).avgMin
        SleepMonth(month.start, t, before?.let { t.avgMin!! - it })
    }

    /** Legge la richiesta di apertura dello storico: stesse regole di quello degli allenamenti. */
    fun request(span: String?, date: String?, today: LocalDate): Period =
        WorkoutHistory.request(span, date, null, today).period
}
