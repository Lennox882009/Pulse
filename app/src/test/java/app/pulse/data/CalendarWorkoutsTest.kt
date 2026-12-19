package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CalendarWorkoutsTest {
    private val kw = CalendarWorkouts.defaultKeywords
    private val now = Instant.parse("2026-12-12T20:00:00Z")
    private fun ev(title: String, startMin: Long, endMin: Long, id: Long = 1, allDay: Boolean = false) =
        CalendarEvent(title, now.plusSeconds(startMin * 60).toEpochMilli(), allDay, now.plusSeconds(endMin * 60).toEpochMilli(), id = id)
    private fun wk(startMin: Long, endMin: Long) =
        WorkoutItem("x", now.plusSeconds(startMin * 60), now.plusSeconds(endMin * 60), null, null, 5.0, null)

    @Test fun matchesTitleKeywords() {
        assertEquals("basket", CalendarWorkouts.match("Basket con Marco", kw))
        assertNull(CalendarWorkouts.match("Dentista", kw))
        assertEquals(kw, CalendarWorkouts.parseKeywords("  "))
        assertEquals(listOf("calcio", "yoga"), CalendarWorkouts.parseKeywords("Calcio, yoga"))
    }

    @Test fun registersFinishedWorkoutOnly() {
        val ended = ev("Basket", -150, -90)
        val running = ev("Palestra", -60, 30, id = 2)
        val r = CalendarWorkouts.toRegister(listOf(ended, running), kw, now, emptySet(), emptyList())
        assertEquals(1, r.size)
        assertEquals("Basket", r[0].title)
    }

    @Test fun waitsTenMinutesAfterEnd() {
        assertEquals(0, CalendarWorkouts.toRegister(listOf(ev("Corsa", -70, -5)), kw, now, emptySet(), emptyList()).size)
        assertEquals(1, CalendarWorkouts.toRegister(listOf(ev("Corsa", -70, -15)), kw, now, emptySet(), emptyList()).size)
    }

    @Test fun skipsDoneAllDayShortAndOld() {
        val e = ev("Yoga", -150, -90)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(e), kw, now, setOf(CalendarWorkouts.key(e)), emptyList()).size)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(ev("Yoga", -150, -90, allDay = true)), kw, now, emptySet(), emptyList()).size)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(ev("Yoga", -100, -95)), kw, now, emptySet(), emptyList()).size)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(ev("Yoga", -1000, -900)), kw, now, emptySet(), emptyList()).size)
    }

    @Test fun skipsWhenFitbitAlreadyHasIt() {
        val e = ev("Basket", -150, -90)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(e), kw, now, emptySet(), listOf(wk(-145, -95))).size)
        assertEquals(1, CalendarWorkouts.toRegister(listOf(e), kw, now, emptySet(), listOf(wk(-400, -300))).size)
    }

    @Test fun excludedWordsSkipEventsRegardlessOfCase() {
        val gym = ev("Palestra gambe", -100, -20)
        val gym2 = ev("palestra", -100, -20)
        val run = ev("Corsa", -100, -20)
        val workout = ev("Allenamento basket", -100, -20)
        val ex = CalendarWorkouts.parseExclude("palestra")
        assertEquals(1, CalendarWorkouts.toRegister(listOf(gym), kw, now, emptySet(), emptyList()).size)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(gym), kw, now, emptySet(), emptyList(), exclude = ex).size)
        assertEquals(0, CalendarWorkouts.toRegister(listOf(gym2), kw, now, emptySet(), emptyList(), exclude = ex).size)
        assertEquals(1, CalendarWorkouts.toRegister(listOf(run), kw, now, emptySet(), emptyList(), exclude = ex).size)
        assertEquals(1, CalendarWorkouts.toRegister(listOf(workout), listOf("allenamento"), now, emptySet(), emptyList(), exclude = ex).size)
    }

    @Test fun parseExcludeHandlesSeparatorsAndBlank() {
        assertEquals(listOf("palestra", "pesi"), CalendarWorkouts.parseExclude(" Palestra, pesi ;PESI"))
        assertEquals(emptyList<String>(), CalendarWorkouts.parseExclude("  "))
    }

    @Test fun durationText() {
        assertEquals("45 min", CalendarWorkouts.durationText(45))
        assertEquals("1 h", CalendarWorkouts.durationText(60))
        assertEquals("1 h 30 min", CalendarWorkouts.durationText(90))
    }
}
