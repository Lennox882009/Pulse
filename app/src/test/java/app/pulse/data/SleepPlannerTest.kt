package app.pulse.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepPlannerTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val target = 480

    @Test fun debtIsNetAndNeverNegative() {
        val short = (0..2).associate { today.minusDays(it.toLong()) to 360 } // 3 notti da 6 h → 6 h di debito
        assertEquals(360 to 3, SleepPlanner.debt(short, today, target))
        val long = mapOf(today to 600, today.minusDays(1) to 540)
        assertEquals(0 to 2, SleepPlanner.debt(long, today, target))
        assertEquals(0 to 0, SleepPlanner.debt(emptyMap(), today, target))
    }

    @Test fun debtIgnoresOlderThanAWeek() {
        assertEquals(0 to 0, SleepPlanner.debt(mapOf(today.minusDays(10) to 300), today, target))
    }

    @Test fun noDebtMeansTargetPlusFallingAsleep() {
        val p = SleepPlanner.plan(0, 5, target, 7 * 60, null)
        assertEquals(7 * 60, p.wakeMin)
        assertEquals(23 * 60 + 45, p.bedtimeMin) // 7:00 - 8 h - 15 min
        assertEquals(0, p.extraMin)
    }

    @Test fun debtAddsUpToFortyFiveMinutes() {
        assertEquals(45, SleepPlanner.plan(600, 5, target, 7 * 60, null).extraMin)
        assertEquals(30, SleepPlanner.plan(120, 5, target, 7 * 60, null).extraMin)
    }

    @Test fun earlyEventMovesTheAlarm() {
        val p = SleepPlanner.plan(0, 5, target, 7 * 60, 7 * 60 + 30)
        assertEquals(6 * 60, p.wakeMin)
        assertTrue(p.wakeReason.contains("07:30"))
        assertEquals(7 * 60, SleepPlanner.plan(0, 5, target, 7 * 60, 10 * 60).wakeMin)
    }

    @Test fun firstEventIgnoresAllDay() {
        val zone = java.time.ZoneOffset.UTC
        fun ev(h: Int, allDay: Boolean) = CalendarEvent("x", LocalDate.of(2026, 12, 12).atTime(h, 0).toInstant(zone).toEpochMilli(), allDay)
        assertEquals(9 * 60, SleepPlanner.firstEventMinute(listOf(ev(0, true), ev(9, false), ev(14, false)), zone))
        assertEquals(null, SleepPlanner.firstEventMinute(listOf(ev(0, true)), zone))
    }
}
