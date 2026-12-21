package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** Una misura del mese confrontata con il mese prima; [betterWhenHigher] null = né meglio né peggio. */
data class MetricStat(
    val label: String, val value: Double?, val prev: Double?, val unit: String, val decimals: Int, val betterWhenHigher: Boolean?,
) {
    fun text(v: Double?): String = if (v == null) "—" else (if (decimals == 0) "%,.0f".format(v) else "%.${decimals}f".format(v)) + if (unit.isBlank()) "" else " $unit"
    val valueText get() = text(value)
    val deltaText: String? get() {
        if (value == null || prev == null) return null
        val d = value - prev
        if (abs(d) < 0.5 * Math.pow(10.0, -decimals.toDouble())) return "invariato"
        return (if (d > 0) "+" else "−") + (if (decimals == 0) "%,.0f".format(abs(d)) else "%.${decimals}f".format(abs(d))) + (if (unit.isBlank()) "" else " $unit")
    }
    /** 1 meglio, −1 peggio, 0 neutro o invariato. */
    val verdict: Int get() {
        if (value == null || prev == null || betterWhenHigher == null || abs(value - prev) < 0.5 * Math.pow(10.0, -decimals.toDouble())) return 0
        return if ((value > prev) == betterWhenHigher) 1 else -1
    }
}

data class HevyMonth(val sessions: Int, val volumeKg: Double, val prevVolumeKg: Double, val sets: Int, val records: List<String>, val topExercises: List<Pair<String, Double>>)

data class MonthReport(
    val month: YearMonth,
    val metrics: List<MetricStat>,
    val workouts: Int, val workoutMinutes: Int, val topSports: List<Pair<String, Int>>,
    val hevy: HevyMonth?,
    val recoveryByDay: List<Double?>,
    val sleepHoursByDay: List<Double?>,
    val daysWithData: Int,
)

object MonthlyReport {
    private fun avg(l: List<Double>): Double? = if (l.isEmpty()) null else l.average()

    fun compute(
        points: List<DailyPoint>, weights: List<WeightEntry>, food: List<FoodEntry>, workouts: List<WorkoutItem>,
        hevy: List<HevyWorkout>, month: YearMonth, zone: ZoneId = ZoneId.systemDefault(),
    ): MonthReport {
        val prevMonth = month.minusMonths(1)
        fun pts(m: YearMonth) = points.filter { YearMonth.from(it.date) == m }
        val cur = pts(month); val prev = pts(prevMonth)
        fun kcalAvg(m: YearMonth): Double? = food.groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
            .filterKeys { YearMonth.from(it) == m }.values.map { l -> l.sumOf { it.kcal }.toDouble() }.let(::avg)
        fun weightEnd(m: YearMonth) = weights.mapNotNull { runCatching { LocalDate.parse(it.date) to it.kg }.getOrNull() }
            .filter { YearMonth.from(it.first) == m }.maxByOrNull { it.first }?.second
        fun sleepH(l: List<DailyPoint>) = avg(l.mapNotNull { p -> p.restMin()?.let { it / 60.0 } })
        val napped = (cur + prev).any { it.restMin() != null && it.napMin > 0 }
        val metrics = listOf(
            MetricStat("Recupero medio", avg(cur.mapNotNull { it.recovery?.toDouble() }), avg(prev.mapNotNull { it.recovery?.toDouble() }), "%", 0, true),
            MetricStat(if (napped) "Sonno medio (con pisolini)" else "Sonno medio", sleepH(cur), sleepH(prev), "h", 1, true),
            MetricStat("Punteggio del sonno", avg(cur.mapNotNull { it.sleepScore?.toDouble() }), avg(prev.mapNotNull { it.sleepScore?.toDouble() }), "", 0, true),
            MetricStat("HRV", avg(cur.mapNotNull { it.hrv }), avg(prev.mapNotNull { it.hrv }), "ms", 0, true),
            MetricStat("Battito a riposo", avg(cur.mapNotNull { it.rhr }), avg(prev.mapNotNull { it.rhr }), "bpm", 0, false),
            MetricStat("Passi al giorno", avg(cur.filter { it.steps > 0 }.map { it.steps.toDouble() }), avg(prev.filter { it.steps > 0 }.map { it.steps.toDouble() }), "", 0, true),
            MetricStat("Sforzo medio", avg(cur.filter { it.strain > 0 }.map { it.strain }), avg(prev.filter { it.strain > 0 }.map { it.strain }), "", 1, null),
            MetricStat("Calorie al giorno", kcalAvg(month), kcalAvg(prevMonth), "kcal", 0, null),
            MetricStat("Peso a fine mese", weightEnd(month), weightEnd(prevMonth), "kg", 1, null),
        )
        val ws = workouts.filter { w -> YearMonth.from(w.start.atZone(zone).toLocalDate()) == month && w.standardStrain >= 1.0 }
        val sports = ws.groupingBy { it.title }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key to it.value }
        val hw = hevy.filter { YearMonth.from(Instant.ofEpochMilli(it.startMs).atZone(zone).toLocalDate()) == month }
        val hevyMonth = if (hw.isEmpty()) null else {
            val prevVol = hevy.filter { YearMonth.from(Instant.ofEpochMilli(it.startMs).atZone(zone).toLocalDate()) == prevMonth }.sumOf { it.volumeKg }
            val records = LinkedHashSet<String>()
            hw.forEach { w -> HevyStats.recordsIn(w, hevy).forEach { k -> w.exercises.firstOrNull { HevyStats.key(it) == k }?.title?.let { records += it } } }
            val vol = HashMap<String, Double>()
            hw.forEach { w -> w.exercises.forEach { e -> vol[e.title] = (vol[e.title] ?: 0.0) + e.volumeKg } }
            HevyMonth(hw.size, hw.sumOf { it.volumeKg }, prevVol, hw.sumOf { it.workingSets }, records.toList(), vol.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value })
        }
        val days = month.lengthOfMonth()
        val byDate = cur.associateBy { it.date }
        fun series(f: (DailyPoint) -> Double?) = (1..days).map { d -> byDate[month.atDay(d)]?.let(f) }
        return MonthReport(
            month, metrics, ws.size, ws.sumOf { ((it.end.epochSecond - it.start.epochSecond) / 60).toInt() }, sports, hevyMonth,
            series { it.recovery?.toDouble() }, series { p -> p.restMin()?.let { it / 60.0 } }, cur.size,
        )
    }
}
