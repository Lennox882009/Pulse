package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SickDaysTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val start = LocalDate.of(2026, 12, 10)

    private fun issue(closed: LocalDate? = null, type: String = IssueType.ILLNESS, from: LocalDate = start) = HealthIssue(
        id = 1, type = type, title = "Malessere", severity = 3, startDate = from.toString(), plannedDays = 3,
        closedDate = closed?.toString(), createdAt = 0, updatedAt = 0,
    )

    private fun ms(day: LocalDate) = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun openIllnessCountsFromTheStartOn() {
        val sick = SickDays(listOf(issue()))
        assertFalse(start.minusDays(1) in sick)
        assertTrue(start in sick)
        // Anche oltre la durata prevista: finché non lo chiudi non sei guarito.
        assertTrue(start.plusDays(20) in sick)
    }

    @Test fun closedIllnessAddsTwoDays() {
        val sick = SickDays(listOf(issue(closed = start.plusDays(3))))
        assertTrue(start.plusDays(5) in sick)
        assertFalse(start.plusDays(6) in sick)
    }

    @Test fun phaseIsIllUntilHealedThenRecovering() {
        val sick = SickDays(listOf(issue(closed = start.plusDays(3))))
        assertEquals(SickPhase.ILL, sick.phase(start.plusDays(2)))
        assertEquals(SickPhase.RECOVERING, sick.phase(start.plusDays(3)))
        assertEquals(SickPhase.RECOVERING, sick.phase(start.plusDays(5)))
        assertNull(sick.phase(start.plusDays(6)))
        assertEquals(SickPhase.ILL, SickDays(listOf(issue())).phase(start.plusDays(20)))
    }

    @Test fun injuriesDoNotCount() {
        val sick = SickDays(listOf(issue(type = IssueType.INJURY), issue(type = IssueType.OTHER)))
        assertFalse(start in sick)
        assertEquals("", sick.signature)
    }

    @Test fun signatureChangesWhenTheDaysChange() {
        assertNotEquals(SickDays(listOf(issue())).signature, SickDays(listOf(issue(closed = start))).signature)
    }

    @Test fun baselinesIgnoreSickNights() {
        val day = start.plusDays(10)
        val healthy = (8L..14L).associate { day.minusDays(it) to 50.0 }
        // Quattro notti di febbre: HRV bassa e frequenza alta.
        val sickNights = (4L..7L).associate { day.minusDays(it) to 20.0 }
        val sick = SickDays(listOf(issue(closed = day.minusDays(6), from = day.minusDays(7))))
        val rhr = healthy.mapValues { 55.0 } + sickNights.mapValues { 80.0 }
        val b = Baselines.forDate(day, healthy + sickNights, rhr, emptySet(), sick)
        assertEquals(50.0, b.hrvBase!!, 1e-9)
        assertEquals(55.0, b.rhrBase!!, 1e-9)
        // Il conto dei giorni con dati resta quello vero.
        assertEquals(11, b.calibrationDays)
    }

    @Test fun domsAnswersFromSickDaysAreDropped() {
        val sick = SickDays(listOf(issue(closed = start)))
        val ok = DomsAnswer("CHEST", "a", 3, ms(start.plusDays(5)), ms(start.plusDays(4)))
        val answeredSick = DomsAnswer("CHEST", "b", 3, ms(start.plusDays(1)), ms(start.minusDays(1)))
        val trainedSick = DomsAnswer("CHEST", "c", 3, ms(start.plusDays(3)), ms(start))
        assertEquals(listOf(ok), sick.healthyDoms(listOf(ok, answeredSick, trainedSick), zone))
    }

    @Test fun openQuestionsAboutSickDaysAreRemoved() {
        val sick = SickDays(listOf(issue()))
        val morning = FeedbackQueue.planMorning(start, false, ms(start), zone)!!
        val before = FeedbackQueue.planMorning(start.minusDays(1), false, ms(start.minusDays(1)), zone)!!
        assertTrue(FeedbackQueue.skippedWhenSick(morning, sick, start, zone))
        assertFalse(FeedbackQueue.skippedWhenSick(before, sick, start, zone))
    }

    @Test fun noIllnessMeansNothingIsSkipped() {
        val morning = FeedbackQueue.planMorning(start, false, ms(start), zone)!!
        assertFalse(FeedbackQueue.skippedWhenSick(morning, SickDays(), start, zone))
        assertNull(SickDays().signature.takeIf { it.isNotEmpty() })
    }
}
