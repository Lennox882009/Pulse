package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IllnessAlertTest {
    private val today = LocalDate.of(2026, 12, 16)

    private fun issue(start: LocalDate, days: Int = 3, closed: LocalDate? = null, type: String = IssueType.ILLNESS) = HealthIssue(
        id = start.toEpochDay(), type = type, title = "Malessere", severity = 3,
        startDate = start.toString(), plannedDays = days, closedDate = closed?.toString(), createdAt = 0, updatedAt = 0,
    )

    /** 20 giorni di valori quasi costanti con un po' di rumore, poi [recent] per gli ultimi giorni. */
    private fun series(base: Double, recent: Map<Int, Double> = emptyMap()): Map<LocalDate, Double> {
        val m = HashMap<LocalDate, Double>()
        for (back in 0..20) m[today.minusDays(back.toLong())] = base + (if (back % 2 == 0) 0.5 else -0.5)
        recent.forEach { (back, v) -> m[today.minusDays(back.toLong())] = v }
        return m
    }

    @Test fun twoGroupsOutOfNormTriggerAlert() {
        val s = mapOf(
            BaselineSignal.HRV to series(60.0, mapOf(0 to 30.0)),
            BaselineSignal.RHR to series(55.0),
            BaselineSignal.SLEEP to series(420.0, mapOf(0 to 200.0)),
        )
        val r = IllnessAlert.evaluate(s, today)
        assertTrue(r.active)
        assertEquals(2, r.out.size)
        assertEquals(1, r.nights)
        assertEquals(today, r.since)
        assertTrue(IllnessAlert.text(r).startsWith("2 segnali su 3 fuori dalla tua norma da stanotte"))
    }

    @Test fun quietSeriesNoAlert() {
        val s = mapOf(BaselineSignal.HRV to series(60.0), BaselineSignal.RHR to series(55.0))
        val r = IllnessAlert.evaluate(s, today)
        assertFalse(r.active)
        assertEquals(0, r.nights)
        assertNull(r.since)
    }

    @Test fun nightWindowOnlyInsideSleep() {
        assertNull(NightWindow.of(null))
        val a = Instant.parse("2026-12-15T22:00:00Z")
        val b = Instant.parse("2026-12-16T06:00:00Z")
        val sleep = SleepSummary(a, b, 420, 480, 80, 100, 240, 20, true, 80)
        assertEquals(a to b, NightWindow.of(sleep))
        assertNull(NightWindow.of(SleepSummary(b, a, 0, 0, 0, 0, 0, 0, false, 0)))
    }

    @Test fun illDaysCoverPlannedOrClosedRangeUpToToday() {
        val open = issue(today.minusDays(1), days = 3)
        assertEquals(setOf(today.minusDays(1), today), IllnessAlert.illDays(listOf(open), today))
        val closed = issue(today.minusDays(5), days = 7, closed = today.minusDays(3))
        assertEquals(3, IllnessAlert.illDays(listOf(closed), today).size)
        assertTrue(IllnessAlert.illDays(listOf(issue(today, type = IssueType.INJURY)), today).isEmpty())
    }

    @Test fun zLimitDefaultsWithoutEvidence() {
        assertEquals(IllnessAlert.Z_DEFAULT, IllnessAlert.zLimit(emptySet(), emptySet(), emptyList()), 0.0)
    }

    @Test fun manyFalseAlarmsLowerSensitivity() {
        val alerts = (1..5).map { today.minusDays(it * 10L) }.toSet()
        assertEquals(IllnessAlert.Z_LESS_SENSITIVE, IllnessAlert.zLimit(alerts, alerts, emptyList()), 0.0)
    }

    @Test fun missedIllnessesRaiseSensitivity() {
        val issues = listOf(issue(today.minusDays(40)), issue(today.minusDays(20)))
        assertEquals(IllnessAlert.Z_MORE_SENSITIVE, IllnessAlert.zLimit(emptySet(), emptySet(), issues), 0.0)
    }

    @Test fun alertBeforeIllnessCountsAsHit() {
        val start = today.minusDays(20)
        val alerts = setOf(start.minusDays(2))
        val issues = listOf(issue(start), issue(today.minusDays(60)))
        // una sola malattia senza avviso: non basta per alzare la sensibilità
        assertEquals(IllnessAlert.Z_DEFAULT, IllnessAlert.zLimit(alerts, emptySet(), issues), 0.0)
    }

    @Test fun datesRoundTrip() {
        val d = setOf(today, today.minusDays(3))
        assertEquals(d, IllnessAlert.parseDates(IllnessAlert.formatDates(d)))
        assertTrue(IllnessAlert.parseDates("").isEmpty())
        assertNotNull(IllnessAlert.formatDates(d))
    }
}
