package app.pulse

import app.pulse.data.TrainingLoad
import app.pulse.data.WorkoutItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class TrainingLoadTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 6)

    private fun w(daysAgo: Long, strain: Double, minutes: Long = 60): WorkoutItem {
        val start = today.minusDays(daysAgo).atTime(10, 0).toInstant(zone)
        return WorkoutItem("W", start, start.plusSeconds(minutes * 60), null, null, strain, null)
    }

    @Test fun sumsPerWindow() {
        val s = TrainingLoad.summarize(listOf(w(0, 10.0), w(6, 5.0), w(7, 8.0), w(24, 4.0)), today, 50, zone)
        assertEquals(15.0, s.current.load, 1e-9)
        assertEquals(2, s.current.sessions)
        assertEquals(120, s.current.minutes)
        assertEquals(8.0, s.weeks[2].load, 1e-9)
        assertEquals(4.0, s.weeks[0].load, 1e-9)
    }

    @Test fun noBaselineNoRatio() {
        val s = TrainingLoad.summarize(listOf(w(1, 12.0)), today, 50, zone)
        assertNull(s.ratio)
        assertFalse(s.warning)
    }

    @Test fun warnsOnlyAboveThreshold() {
        val base = listOf(w(8, 10.0), w(15, 10.0), w(22, 10.0))
        assertTrue(TrainingLoad.summarize(base + w(1, 16.0), today, 50, zone).warning)
        assertFalse(TrainingLoad.summarize(base + w(1, 14.0), today, 50, zone).warning)
        assertFalse(TrainingLoad.summarize(base + w(1, 30.0), today, 0, zone).warning)
    }

    @Test fun tinyLoadNeverWarns() {
        val s = TrainingLoad.summarize(listOf(w(8, 1.0), w(15, 1.0), w(22, 1.0), w(1, 4.0)), today, 50, zone)
        assertFalse(s.warning)
    }
}
