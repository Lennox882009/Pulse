package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChartMathTest {
    @Test
    fun nearestIndexSnapsAndClamps() {
        assertEquals(0, ChartMath.nearestIndex(-20f, 100f, 5))
        assertEquals(2, ChartMath.nearestIndex(49f, 100f, 5))
        assertEquals(4, ChartMath.nearestIndex(500f, 100f, 5))
        assertEquals(0, ChartMath.nearestIndex(10f, 100f, 1))
    }

    @Test
    fun bandNeedsThreeValues() {
        assertNull(ChartMath.band(listOf(1.0, 2.0, null)))
        val b = ChartMath.band(listOf(40.0, 50.0, 60.0, null))
        assertNotNull(b)
        assertTrue(b!!.first < 50.0 && b.second > 50.0)
    }

    @Test
    fun normSkipsSickDaysAndWaitsForHealthyOnes() {
        val today = LocalDate.of(2026, 12, 28)
        val values: List<Pair<LocalDate, Double?>> = (0L..6L).map { today.minusDays(it) to 50.0 + it }
        val open = { back: Long -> SickDays(listOf(HealthIssue(
            id = 1, type = IssueType.ILLNESS, title = "Febbre", severity = 3, startDate = today.minusDays(back).toString(),
            plannedDays = 3, closedDate = null, createdAt = 0, updatedAt = 0,
        ))) }
        assertNotNull(ChartMath.norm(values, SickDays()).band)
        // 3 giorni di malessere: restano 4 sani, niente fascia
        val waiting = ChartMath.norm(values, open(2))
        assertNull(waiting.band)
        assertTrue(waiting.waiting)
        assertEquals(4, waiting.healthy)
        // 2 giorni di malessere: ne restano 5, la fascia torna e non conta quelli
        val back = ChartMath.norm(values, open(1))
        assertEquals(ChartMath.band(values.drop(2).map { it.second }), back.band)
        assertEquals(2, back.excluded)
    }

    @Test
    fun rangeIsNeverFlat() {
        val (lo, hi) = ChartMath.range(listOf(5.0, 5.0), null)
        assertTrue(hi > lo)
        assertEquals(0.0 to 1.0, ChartMath.range(listOf(null, null), null))
    }

    @Test
    fun fillDaysKeepsOrderAndGaps() {
        val today = LocalDate.of(2026, 6, 30)
        val r = ChartMath.fillDays(3, today, mapOf(today to 1.0, today.minusDays(2) to 3.0))
        assertEquals(listOf(today.minusDays(2), today.minusDays(1), today), r.map { it.first })
        assertEquals(listOf(3.0, null, 1.0), r.map { it.second })
    }

    @Test
    fun summaryIgnoresMissingValues() {
        assertNull(ChartMath.summary(listOf(null, null)))
        val s = ChartMath.summary(listOf(10.0, null, 30.0))!!
        assertEquals(10.0, s.min, 0.0)
        assertEquals(30.0, s.max, 0.0)
        assertEquals(20.0, s.avg, 0.0)
    }

    @Test
    fun strainGoalFollowsRecovery() {
        assertEquals("leggera", Scores.strainGoal(20).label)
        assertEquals("moderata", Scores.strainGoal(50).label)
        assertEquals("impegnativa", Scores.strainGoal(90).label)
        assertEquals("moderata", Scores.strainGoal(null).label)
        assertTrue(Scores.strainGoal(90).low > Scores.strainGoal(50).low)
    }
}
