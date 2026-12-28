package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class HealthyNormTest {
    private val day = LocalDate.of(2026, 12, 28)

    private fun days(range: IntRange) = range.map { day.minusDays(it.toLong()) }.toSet()

    /** Malessere da [from] a [closed] giorni fa: esclusi fino a due giorni dopo la chiusura. */
    private fun sick(from: Int, closed: Int) = SickDays(
        listOf(
            HealthIssue(
                id = 1, type = IssueType.ILLNESS, title = "Febbre", severity = 3, startDate = day.minusDays(from.toLong()).toString(),
                plannedDays = 3, closedDate = day.minusDays(closed.toLong()).toString(), createdAt = 0, updatedAt = 0,
            ),
        ),
    )

    @Test fun withoutSickDaysNothingChanges() {
        assertNull(HealthyNorm.waiting(day, days(1..2), days(1..2), SickDays()))
    }

    @Test fun aWeekOfFeverLeavesNoNormToCompareWith() {
        // Sette giorni di dati, febbre da cinque giorni fa a ieri: restano due notti sane.
        val w = HealthyNorm.waiting(day, days(1..7), days(1..7), sick(5, 1))
        assertEquals(HealthyNorm.Waiting(2, 5), w)
        assertEquals("In calibrazione dopo il malessere: 2/5 notti sane", w!!.text)
    }

    @Test fun enoughHealthyNightsGiveTheRecoveryBack() {
        assertNull(HealthyNorm.waiting(day, days(1..12), days(1..12), sick(5, 3)))
    }

    @Test fun restingHeartRateNeedsThreeHealthyDays() {
        assertEquals(HealthyNorm.Waiting(2, 3), HealthyNorm.waiting(day, emptySet(), days(1..7), sick(5, 1)))
    }

    @Test fun aMissingSignalIsNotRequired() {
        // Senza HRV basta la frequenza a riposo.
        assertNull(HealthyNorm.waiting(day, emptySet(), days(1..10), sick(3, 3)))
    }

    @Test fun oldSickDaysOutsideTheWindowDoNotCount() {
        assertNull(HealthyNorm.waiting(day, days(1..3), days(1..3), sick(60, 50)))
    }
}
