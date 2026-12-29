package app.pulse.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private val today = LocalDate.of(2026, 12, 8)
    private fun pt(back: Int, rec: Int? = 70, sleep: Int? = 480, strain: Double = 8.0, hrv: Double? = 60.0, rhr: Double? = 55.0, steps: Long = 9000) =
        DailyPoint(today.minusDays(back.toLong()), rec, strain, null, sleep, hrv, rhr, steps)
    private fun input(points: List<DailyPoint>, workouts: List<WorkoutDay> = emptyList(), caf: Map<LocalDate, Int> = emptyMap()) =
        InsightInput(today, points, workouts, caffeineMg = caf)

    @Test fun lowRecoveryForThreeDaysRaisesAlert() {
        val r = Insights.compute(input((0..13).map { pt(it, rec = if (it <= 2) 35 else 70) }))
        assertNotNull(r.alerts.firstOrNull { it.id == "rec-low" })
    }

    @Test fun shortSleepStreakRaisesAlert() {
        val r = Insights.compute(input((0..13).map { pt(it, sleep = if (it <= 2) 330 else 480) }))
        assertNotNull(r.alerts.firstOrNull { it.id == "sleep-short" })
    }

    @Test fun fatigueNeedsRestingHrUpAndHrvDown() {
        val pts = (0..16).map { pt(it, rhr = if (it <= 2) 62.0 else 55.0, hrv = if (it <= 2) 45.0 else 60.0) }
        assertNotNull(Insights.alerts(input(pts)).firstOrNull { it.id == "strain-body" })
        assertNull(Insights.alerts(input((0..16).map { pt(it) })).firstOrNull { it.id == "strain-body" })
    }

    private fun fever(from: Int, healed: Int) = SickDays(listOf(HealthIssue(
        id = 1, type = IssueType.ILLNESS, title = "Febbre", severity = 3, startDate = today.minusDays(from.toLong()).toString(),
        plannedDays = 3, closedDate = today.minusDays(healed.toLong()).toString(), createdAt = 0, updatedAt = 0,
    )))

    private fun fatigued(sick: SickDays, pts: List<DailyPoint>) =
        Insights.alerts(input(pts).copy(sick = sick)).any { it.id == "strain-body" }

    @Test fun fatigueWaitsForEnoughHealthyDays() {
        val pts = (0..16).map { pt(it, rhr = if (it <= 2) 62.0 else 55.0, hrv = if (it <= 2) 45.0 else 60.0) }
        // Malato dal giorno -16 al -9 (più 2): nella base restano solo 4 giorni sani.
        assertTrue(!fatigued(fever(16, 9), pts))
        // Guarito due giorni prima: i giorni sani nella base sono 5.
        assertTrue(fatigued(fever(16, 10), pts))
    }

    @Test fun fatigueIgnoresTheValuesOfTheSickDays() {
        // Valori alterati solo nei giorni di malessere, finiti ieri l'altro: oggi è normale, nessun avviso.
        val pts = (0..16).map { pt(it, rhr = if (it in 1..2) 70.0 else 55.0, hrv = if (it in 1..2) 30.0 else 60.0) }
        assertTrue(fatigued(SickDays(), pts))
        assertTrue(!fatigued(fever(4, 3), pts))
    }

    @Test fun noPushWhileSick() {
        val alerts = Insights.alerts(input((0..13).map { pt(it) }).copy(sick = fever(2, 0)))
        assertNull(alerts.firstOrNull { it.id == "all-good" })
    }

    @Test fun healthyWeekGivesGoodNews() {
        val r = Insights.alerts(input((0..13).map { pt(it) }))
        assertEquals(Mood.GOOD, r.first { it.id == "all-good" }.mood)
    }

    @Test fun weekSummaryComparesWithPreviousWeek() {
        val pts = (0..13).map { pt(it, sleep = if (it <= 6) 450 else 420) }
        val sleep = Insights.week(input(pts)).first { it.label == "Sonno medio" }
        assertEquals("7h 30", sleep.value)
        assertEquals("+30 min", sleep.delta)
        assertEquals(Mood.GOOD, sleep.mood)
    }

    @Test fun lateWorkoutsCorrelateWithShorterSleep() {
        val pts = (0..40).map { pt(it, sleep = if (it % 2 == 0) 400 else 480) }
        // allenamento serale il giorno prima di ogni notte corta (back pari -> il giorno prima è back+1, dispari)
        val ws = (0..40).filter { it % 2 == 1 }.map { WorkoutDay("w$it", today.minusDays(it.toLong()), 60, 8.0, 21) } +
            (0..40).filter { it % 2 == 0 }.map { WorkoutDay("e$it", today.minusDays(it.toLong()), 60, 8.0, 9) }
        assertNotNull(Insights.correlations(input(pts, ws)).firstOrNull { it.id == "corr-late" })
    }

    @Test fun compareNeedsEnoughDataAndRealDifference() {
        assertNull(Insights.compare(listOf(true to 1.0, false to 5.0), 3, 1.0))
        assertNull(Insights.compare((1..5).map { true to 10.0 } + (1..5).map { false to 10.5 }, 3, 5.0))
        assertNotNull(Insights.compare((1..5).map { true to 10.0 } + (1..5).map { false to 20.0 }, 3, 5.0))
    }

    @Test fun headlinePrefersWarning() {
        val h = Insights.headline(input((0..13).map { pt(it, rec = if (it <= 2) 30 else 70) }))
        assertTrue(h.startsWith("Recupero basso"))
    }

    @Test fun weightTrendMentionsGoal() {
        val i = input((0..40).map { pt(it) }).copy(weights = listOf(today.minusDays(20) to 80.0, today to 78.5), weightGoalKg = 75.0)
        val w = Insights.trends(i).first { it.id == "trend-weight" }
        assertEquals(Mood.GOOD, w.mood)
        assertTrue(w.text.contains("3.5"))
    }
}

class InsightsCommentTest {
    @Test fun cleanCommentStripsMarkers() {
        assertEquals("Oggi vai piano.", Insights.cleanComment("Oggi vai piano. [[ACQUA {\"ml\":500}]] "))
    }

    @Test fun digestListsWeekAndInsights() {
        val r = InsightResult(
            listOf(WeekLine("Sonno medio", "7h 30", "+30 min", Mood.GOOD)),
            listOf(Insight("x", InsightKind.ALERT, "Tutto bene", "Recupero 80%", Mood.GOOD)),
        )
        val d = Insights.digest(r)
        assertTrue(d.contains("Sonno medio: 7h 30 (+30 min rispetto alla precedente)"))
        assertTrue(d.contains("Tutto bene: Recupero 80%"))
    }
}
