package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BaselinesTest {
    private val day = LocalDate.of(2026, 6, 30)

    @Test
    fun ignoresTheDayItselfAndFutureDays() {
        val hrv = mapOf(day to 50.0, day.plusDays(1) to 60.0)
        val b = Baselines.forDate(day, hrv, emptyMap(), emptySet())
        assertEquals(0, b.calibrationDays)
        assertNull(b.hrvBase)
    }

    @Test
    fun ignoresDaysOlderThan28() {
        val old = day.minusDays(29)
        val b = Baselines.forDate(day, mapOf(old to 50.0), emptyMap(), setOf(old))
        assertEquals(0, b.calibrationDays)
    }

    @Test
    fun needsFiveValidNightsForTheHrvBaseline() {
        val four = (1L..4L).associate { day.minusDays(it) to 50.0 }
        val b4 = Baselines.forDate(day, four, four, emptySet())
        assertNull(b4.hrvBase)
        assertEquals(4, b4.hrvNights)
        assertEquals(HrvBaselineStatus.BUILDING, b4.hrvStatus)
        val five = (1L..5L).associate { day.minusDays(it) to 50.0 }
        val b = Baselines.forDate(day, five, five, emptySet())
        assertNotNull(b.hrvBase)
        assertEquals(50.0, b.hrvBase!!, 0.001)
        assertEquals(50.0, b.rhrBase!!, 0.001)
        assertEquals(HrvBaselineStatus.PRELIMINARY, b.hrvStatus)
    }

    @Test
    fun stableFromFourteenNights() {
        val n = (1L..14L).associate { day.minusDays(it) to 50.0 }
        assertEquals(HrvBaselineStatus.STABLE, Baselines.forDate(day, n, emptyMap(), emptySet()).hrvStatus)
    }

    @Test
    fun calibrationCountsDistinctDaysAcrossSources() {
        val hrv = mapOf(day.minusDays(1) to 40.0, day.minusDays(2) to 41.0)
        val rhr = mapOf(day.minusDays(2) to 55.0)
        val sleep = setOf(day.minusDays(3))
        assertEquals(3, Baselines.forDate(day, hrv, rhr, sleep).calibrationDays)
    }
}
