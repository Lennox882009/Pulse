package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardioStatsTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 17)

    private fun workout(day: LocalDate, minutes: Long, kcal: Int?) = WorkoutItem(
        title = "Corsa", start = day.atTime(8, 0).atZone(zone).toInstant(), end = day.atTime(8, 0).plusMinutes(minutes).atZone(zone).toInstant(),
        avgHr = 140, maxHr = 170, strain = 5.0, kcal = kcal,
    )

    @Test fun cumulativeDurationThisAndPreviousMonth() {
        val ws = listOf(
            workout(LocalDate.of(2026, 12, 2), 30, 200), workout(LocalDate.of(2026, 12, 10), 60, 500),
            workout(LocalDate.of(2026, 11, 5), 45, 300), workout(LocalDate.of(2026, 11, 25), 90, 700),
        )
        val c = CardioStats.cumulative(ws, CardioStats.Kind.DURATION, today, zone)
        assertEquals(17, c.current.size)
        assertEquals(90.0, c.total, 0.001)
        assertEquals(30, c.previous.size)
        assertEquals(45.0, c.prevAtSameDay, 0.001)
        assertEquals(135.0, c.previous.last(), 0.001)
    }

    @Test fun cumulativeEnergyUsesKcalAndIgnoresMissing() {
        val ws = listOf(workout(LocalDate.of(2026, 12, 3), 30, 200), workout(LocalDate.of(2026, 12, 4), 30, null))
        val c = CardioStats.cumulative(ws, CardioStats.Kind.ENERGY, today, zone)
        assertEquals(200.0, c.total, 0.001)
        assertEquals(0.0, c.prevAtSameDay, 0.001)
    }

    @Test fun firstDayOfMonthWorks() {
        val c = CardioStats.cumulative(emptyList(), CardioStats.Kind.DURATION, LocalDate.of(2026, 12, 1), zone)
        assertEquals(1, c.current.size)
        assertEquals(0.0, c.total, 0.0)
    }

    private val end = Instant.parse("2026-12-17T08:00:00Z")

    @Test fun heartRecoveryIsDropInFirstMinute() {
        val s = listOf(end.minusSeconds(20) to 160, end.minusSeconds(5) to 158, end.plusSeconds(45) to 130, end.plusSeconds(70) to 134)
        assertEquals(27, CardioStats.heartRecovery(s, end))
    }

    @Test fun heartRecoveryNeedsHighEndHrAndSamplesAfter() {
        assertNull(CardioStats.heartRecovery(listOf(end.minusSeconds(5) to 100, end.plusSeconds(60) to 80), end))
        assertNull(CardioStats.heartRecovery(listOf(end.minusSeconds(5) to 150), end))
        assertNull(CardioStats.heartRecovery(listOf(end.plusSeconds(60) to 90), end))
    }

    @Test fun recoveryLevels() {
        assertEquals(SleepLevel.EXCELLENT, CardioStats.recoveryLevel(30))
        assertEquals(SleepLevel.FAIR, CardioStats.recoveryLevel(14))
        assertEquals(SleepLevel.BAD, CardioStats.recoveryLevel(5))
    }
}
