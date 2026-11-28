package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SyncPlanTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 6, 30)
    private val floor = today.minusDays(90)

    @Test
    fun recordAcrossMidnightTouchesBothDays() {
        val start = LocalDate.of(2026, 6, 29).atTime(23, 0).atZone(zone).toInstant()
        val end = LocalDate.of(2026, 6, 30).atTime(7, 0).atZone(zone).toInstant()
        assertEquals(
            setOf(LocalDate.of(2026, 6, 29), LocalDate.of(2026, 6, 30)),
            SyncPlan.daysTouched(start, end, zone),
        )
    }

    @Test
    fun endBeforeStartStillReturnsStartDay() {
        val t = Instant.parse("2026-06-30T10:00:00Z")
        assertEquals(1, SyncPlan.daysTouched(t, t.minusSeconds(60), zone).size)
    }

    @Test
    fun todayIsNeverInThePastList() {
        val r = SyncPlan.pastDaysToRecompute(setOf(today, today.minusDays(2)), false, today, floor)
        assertEquals(listOf(today.minusDays(2)), r)
    }

    @Test
    fun unknownChangeAddsLastSevenDays() {
        val r = SyncPlan.pastDaysToRecompute(emptySet(), true, today, floor)
        assertEquals(7, r.size)
        assertEquals(today.minusDays(1), r.first())
    }

    @Test
    fun ignoresDaysBeforeFloorAndCapsCount() {
        val many = (1L..40L).map { today.minusDays(it) }.toSet() + today.minusDays(200)
        val r = SyncPlan.pastDaysToRecompute(many, false, today, floor)
        assertEquals(SyncPlan.MAX_PAST_DAYS, r.size)
        assertTrue(r.none { it.isBefore(floor) })
        assertEquals(today.minusDays(1), r.first())
    }
}
