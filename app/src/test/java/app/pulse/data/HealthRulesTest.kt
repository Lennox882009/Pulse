package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HealthRulesTest {
    private fun issue(
        start: String = "2026-12-10",
        days: Int = 10,
        status: String = IssueStatus.ACTIVE,
        closed: String? = null,
        type: String = IssueType.INJURY,
    ) = HealthIssue(
        id = 1, type = type, title = "Ginocchio", severity = 3, startDate = start,
        plannedDays = days, status = status, closedDate = closed, createdAt = 0, updatedAt = 0,
    )

    @Test fun scaleIsClampedToOneFive() {
        assertEquals(1, HealthRules.clampScale(0))
        assertEquals(5, HealthRules.clampScale(9))
        assertEquals(3, HealthRules.clampScale(3))
    }

    @Test fun expectedEndAddsPlannedDays() {
        assertEquals("2026-12-20", issue().expectedEnd())
    }

    @Test fun dueOnlyWhenActiveAndPeriodOver() {
        assertFalse(HealthRules.isDue(issue(), LocalDate.of(2026, 12, 19)))
        assertTrue(HealthRules.isDue(issue(), LocalDate.of(2026, 12, 20)))
        assertFalse(HealthRules.isDue(issue(status = IssueStatus.PENDING), LocalDate.of(2026, 12, 25)))
        assertFalse(HealthRules.isDue(issue(status = IssueStatus.CLOSED), LocalDate.of(2026, 12, 25)))
    }

    @Test fun dayNumberStartsAtOneAndStopsAtPlanned() {
        assertEquals(1, HealthRules.dayNumber(issue(), LocalDate.of(2026, 12, 10)))
        assertEquals(4, HealthRules.dayNumber(issue(), LocalDate.of(2026, 12, 13)))
        assertEquals(10, HealthRules.dayNumber(issue(), LocalDate.of(2027, 1, 30)))
    }

    @Test fun activeOnRespectsStartAndClose() {
        val i = issue(closed = "2026-12-15", status = IssueStatus.CLOSED)
        assertFalse(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 9)))
        assertTrue(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 14)))
        assertFalse(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 15)))
    }

    @Test fun sideIsBilateralUnlessInjury() {
        assertEquals(BodySide.LEFT, HealthRules.normalizedSide(IssueType.INJURY, BodySide.LEFT))
        assertEquals(BodySide.BOTH, HealthRules.normalizedSide(IssueType.ILLNESS, BodySide.LEFT))
        assertEquals(BodySide.BOTH, HealthRules.normalizedSide(IssueType.INJURY, "boh"))
    }

    @Test fun zoneListSplitsAndTrims() {
        val i = issue().copy(zones = "ginocchio, quadricipite ,")
        assertEquals(listOf("ginocchio", "quadricipite"), i.zoneList())
    }
}
