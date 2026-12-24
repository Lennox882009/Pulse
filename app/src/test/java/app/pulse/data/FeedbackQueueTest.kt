package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FeedbackQueueTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 13)
    private val noon = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun workout(id: String, endMs: Long, strain: Double = 8.0) =
        WorkoutItem("Allenamento $id", Instant.ofEpochMilli(endMs - 3_600_000), Instant.ofEpochMilli(endMs), null, null, strain, null, id = id)

    private fun item(id: String, expires: Long, priority: Int = 70, secs: Int = 10, created: Long = 0, snoozed: Long = 0, status: String = FeedbackStatus.OPEN) =
        FeedbackItemEntity(id, FeedbackKind.WORKOUT, "ALLENAMENTO", id, created, 0, expires, status, priority, secs, "k$id", 1, 1, "{}", null, null, null, null, snoozed)

    @Test fun morningQuestionExpiresAtEndOfDay() {
        val m = FeedbackQueue.planMorning(today, false, noon, zone)!!
        assertEquals(today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), m.expiresAt)
        assertEquals("morning:2026-12-13", m.dedupeKey)
        assertEquals(FeedbackStatus.OPEN, m.status)
    }

    @Test fun noMorningQuestionIfRatedOrTooEarly() {
        assertNull(FeedbackQueue.planMorning(today, true, noon, zone))
        val night = today.atTime(3, 0).atZone(zone).toInstant().toEpochMilli()
        assertNull(FeedbackQueue.planMorning(today, false, night, zone))
    }

    @Test fun workoutQuestionWindow() {
        val ten = 10L * 60_000
        assertEquals(0, FeedbackQueue.planWorkouts(listOf(workout("a", noon - ten + 1)), emptySet(), noon).size)
        assertEquals(1, FeedbackQueue.planWorkouts(listOf(workout("a", noon - ten)), emptySet(), noon).size)
        val old = noon - FeedbackQueue.WORKOUT_TTL_MS
        assertEquals(0, FeedbackQueue.planWorkouts(listOf(workout("a", old)), emptySet(), noon).size)
        assertEquals(1, FeedbackQueue.planWorkouts(listOf(workout("a", old + 1)), emptySet(), noon).size)
        assertEquals(24L * 3600 * 1000, FeedbackQueue.WORKOUT_TTL_MS)
    }

    @Test fun ratedOrEasyWorkoutsAreNotAsked() {
        val end = noon - 3_600_000
        assertEquals(0, FeedbackQueue.planWorkouts(listOf(workout("a", end)), setOf("a"), noon).size)
        assertEquals(0, FeedbackQueue.planWorkouts(listOf(workout("b", end, strain = 0.5)), emptySet(), noon).size)
    }

    @Test fun contextEscapesTitle() {
        val w = WorkoutItem("Basket \"Dr2\"", Instant.ofEpochMilli(noon - 7_200_000), Instant.ofEpochMilli(noon - 3_600_000), null, null, 8.0, null, id = "a")
        val i = FeedbackQueue.planWorkouts(listOf(w), emptySet(), noon).single()
        assertTrue(org.json.JSONObject(i.contextJson).getString("title") == "Basket \"Dr2\"")
    }

    @Test fun orderIsSoonestExpiryThenPriority() {
        val list = listOf(item("late", 5000, 90), item("soon-low", 1000, 10), item("soon-high", 1000, 90))
        assertEquals(listOf("soon-high", "soon-low", "late"), FeedbackQueue.visible(list, null, 0).map { it.id })
    }

    @Test fun expiredSnoozedAndClosedAreHidden() {
        val list = listOf(item("expired", 100), item("snoozed", 5000, snoozed = 2000), item("closed", 5000, status = FeedbackStatus.ANSWERED), item("ok", 5000))
        assertEquals(listOf("ok"), FeedbackQueue.visible(list, null, 1000).map { it.id })
    }

    @Test fun dailyCapIsTenItems() {
        val list = (1..15).map { item("i$it", 10_000L + it) }
        assertEquals(10, FeedbackQueue.visible(list, null, 0).size)
        val row = FeedbackDailyBudgetEntity("2026-12-13", 7, 0, 70, 0)
        assertEquals(3, FeedbackQueue.visible(list, row, 0).size)
        assertEquals(0, FeedbackQueue.visible(list, FeedbackDailyBudgetEntity("d", 10, 0, 100, 0), 0).size)
    }

    @Test fun dailyCapIsFiveMinutes() {
        val list = (1..5).map { item("i$it", 10_000L + it, secs = 100) }
        assertEquals(3, FeedbackQueue.visible(list, null, 0).size)
        val row = FeedbackDailyBudgetEntity("d", 2, 0, 250, 0)
        assertEquals(0, FeedbackQueue.visible(list, row, 0).size)
        assertEquals(50, FeedbackQueue.budget(row).remainingSeconds)
    }

    @Test fun minutesText() {
        assertEquals("meno di 1 min", FeedbackQueue.minutesText(30))
        assertEquals("circa 2 min", FeedbackQueue.minutesText(100))
        assertNotNull(FeedbackQueue.budget(null))
    }

    @Test fun questionsSayWhenTheyRefer() {
        assertEquals("Notte tra sab 12 dic e dom 13 dic", FeedbackQueue.nightText(today))
        val start = today.minusDays(1).atTime(23, 40).atZone(zone).toInstant()
        val end = today.atTime(7, 10).atZone(zone).toInstant()
        assertEquals("Notte tra sab 12 dic e dom 13 dic · 23:40–07:10", FeedbackQueue.nightText(start, end, zone))
        assertEquals("dom 13 dic", FeedbackQueue.whenText(FeedbackQueue.planMorning(today, false, noon, zone)!!, zone))
        val w = FeedbackQueue.planWorkouts(listOf(workout("a", noon - 3_600_000)), emptySet(), noon).single()
        assertEquals("Allenamento di dom 13 dic, finito alle 11:00", FeedbackQueue.whenText(w, zone))
        val doms = item("d", 0).copy(kind = FeedbackKind.DOMS, contextJson = "{\"endMs\":$noon}")
        assertEquals("Allenamento di dom 13 dic, finito alle 12:00", FeedbackQueue.whenText(doms, zone))
    }
}
