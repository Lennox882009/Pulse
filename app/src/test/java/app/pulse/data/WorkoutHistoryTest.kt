package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WorkoutHistoryTest {
    private val zone = ZoneOffset.UTC

    private fun w(date: LocalDate, id: String = "x-$date", type: Int = 0, strain: Double = 5.0, minutes: Long = 60): WorkoutItem {
        val start = date.atTime(10, 0).toInstant(zone)
        return WorkoutItem("W", start, start.plusSeconds(minutes * 60), null, null, strain, null, id = id, type = type)
    }

    private fun d(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    @Test fun gymIsHevyOrStrengthEverythingElseIsOtherSport() {
        val hevy = w(d(12, 1), id = "hevy-a")
        val weights = w(d(12, 2), type = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING)
        val basket = w(d(12, 3), type = ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL)
        val all = listOf(hevy, weights, basket)
        assertEquals(Tally(2, 1, 180), WorkoutHistory.tally(all))
        assertEquals(listOf(basket), WorkoutHistory.filter(all, WorkoutFilter.OTHER))
        assertEquals(listOf(hevy, weights), WorkoutHistory.filter(all, WorkoutFilter.GYM))
    }

    @Test fun periodsStartOnMondayAndCoverWholeMonthsAndYears() {
        val week = WorkoutHistory.period(PeriodSpan.WEEK, d(12, 31))
        assertEquals(d(12, 28), week.start)
        assertEquals(d(1, 3, 2027), week.end)
        assertEquals("28 dic – 3 gen 2027", WorkoutHistory.title(week))
        val month = WorkoutHistory.period(PeriodSpan.MONTH, d(12, 31))
        assertEquals("Dicembre 2026", WorkoutHistory.title(month))
        assertEquals(d(11, 30), WorkoutHistory.shift(month, -1).end)
        assertEquals("2025", WorkoutHistory.title(WorkoutHistory.shift(WorkoutHistory.period(PeriodSpan.YEAR, d(12, 31)), -1)))
    }

    @Test fun currentMonthIsComparedWithTheSameDaysOfThePreviousOne() {
        val history = listOf(w(d(11, 1)), w(d(11, 9)), w(d(11, 25)), w(d(12, 2)), w(d(12, 3)), w(d(12, 8)))
        val month = WorkoutHistory.period(PeriodSpan.MONTH, d(12, 10))
        assertEquals("1 in più di novembre alla stessa data", WorkoutHistory.comparison(history, history, month, d(12, 10), zone))
        // A mese finito si confronta il mese intero.
        assertEquals("Come novembre", WorkoutHistory.comparison(history, history, month, d(1, 5, 2027), zone))
    }

    @Test fun noComparisonWhenHistoryDoesNotCoverThePreviousPeriod() {
        val history = listOf(w(d(11, 20)), w(d(12, 2)))
        val month = WorkoutHistory.period(PeriodSpan.MONTH, d(12, 10))
        assertNull(WorkoutHistory.comparison(history, history, month, d(12, 10), zone))
        assertNull(WorkoutHistory.comparison(emptyList(), emptyList(), month, d(12, 10), zone))
    }

    @Test fun weeksOfAMonthAreCutAtItsEnds() {
        val month = WorkoutHistory.period(PeriodSpan.MONTH, d(12, 1))
        val weeks = WorkoutHistory.weeks(listOf(w(d(12, 6)), w(d(12, 7)), w(d(12, 31))), month, zone)
        assertEquals(listOf(1 to 6, 7 to 13, 14 to 20, 21 to 27, 28 to 31), weeks.map { it.start.dayOfMonth to it.end.dayOfMonth })
        assertEquals(listOf(1, 1, 0, 0, 1), weeks.map { it.tally.count })
    }

    @Test fun monthsAndDaysKeepEmptyBuckets() {
        val list = listOf(w(d(1, 15)), w(d(12, 30), strain = 3.0), w(d(12, 30), id = "hevy-b", strain = 4.0))
        val months = WorkoutHistory.months(list, WorkoutHistory.period(PeriodSpan.YEAR, d(6, 1)), zone)
        assertEquals(12, months.size)
        assertEquals(1, months.first().tally.count)
        assertEquals(2, months.last().tally.count)
        assertEquals(7, WorkoutHistory.days(list, d(12, 28), d(1, 3, 2027), zone).size)
        val strain = WorkoutHistory.lastSevenStrain(list, d(12, 31), zone)
        assertEquals(d(12, 25), strain.first().first)
        assertEquals(7.0, strain[5].second, 1e-9)
        assertEquals(0.0, strain[6].second, 1e-9)
    }

    @Test fun coachRequestDefaultsToThisMonthAndReadsDatesAndFilters() {
        val today = d(12, 31)
        val default = WorkoutHistory.request(null, null, null, today)
        assertEquals("Dicembre 2026", WorkoutHistory.title(default.period))
        assertEquals(WorkoutFilter.ALL, default.filter)
        assertEquals("Novembre 2026", WorkoutHistory.title(WorkoutHistory.request("mese", "2026-11", "palestra", today).period))
        assertEquals("2025", WorkoutHistory.title(WorkoutHistory.request(null, "2025", "altri sport", today).period))
        assertEquals(WorkoutFilter.OTHER, WorkoutHistory.request(null, "2025", "altri sport", today).filter)
        assertEquals(d(12, 28), WorkoutHistory.request("settimana", "2026-12-30", null, today).period.start)
        // Il futuro non ha niente da mostrare e una data illeggibile non fa danni.
        assertEquals("Dicembre 2026", WorkoutHistory.title(WorkoutHistory.request("mese", "2027-03", null, today).period))
        assertEquals("Dicembre 2026", WorkoutHistory.title(WorkoutHistory.request("mese", "boh", null, today).period))
    }
}
