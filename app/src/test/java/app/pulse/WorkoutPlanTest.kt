package app.pulse

import app.pulse.data.CalendarAgenda
import app.pulse.data.CalendarEvent
import app.pulse.data.WeekPlan
import app.pulse.data.WorkoutFormat
import app.pulse.data.WorkoutFormats
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanTest {
    private val basket = WorkoutFormat("Basket", listOf("basket", "partita"), 90, 30, 0xFFFB8C00.toInt())
    private val gym = WorkoutFormat("Palestra", listOf("palestra", "pesi"), 60, 0, null)
    private val formats = listOf(basket, gym)

    @Test fun matchesByNameOrWholeWord() {
        assertEquals(basket, WorkoutFormats.match(formats, "Basket"))
        assertEquals(basket, WorkoutFormats.match(formats, "partita di basket con gli amici"))
        assertEquals(gym, WorkoutFormats.match(formats, "sessione pesi"))
        assertNull(WorkoutFormats.match(formats, "basketball"))
        assertNull(WorkoutFormats.match(formats, "corsa"))
    }

    @Test fun formatsSurviveJson() {
        assertEquals(formats, WorkoutFormats.fromJson(WorkoutFormats.toJson(formats)))
        assertEquals(WorkoutFormats.default, WorkoutFormats.fromJson(null))
        assertEquals(WorkoutFormats.default, WorkoutFormats.fromJson("rotto"))
    }

    @Test fun colorNames() {
        assertEquals(0xFFFB8C00.toInt(), WorkoutFormats.colorByName("Arancione"))
        assertNull(WorkoutFormats.colorByName("nessuno"))
        assertNull(WorkoutFormats.colorByName("fucsia"))
    }

    @Test fun parsesAWeek() {
        val plan = WeekPlan.parse("2026-12-12 07:30 60 Palestra | 2026-12-10 18:00 90 Basket | 2026-12-11 19:00 corsa leggera", formats)
        assertEquals(3, plan.size)
        assertEquals(LocalDateTime.of(2026, 12, 10, 18, 0), plan[0].start)
        assertEquals("Basket", plan[0].title)
        assertEquals(90, plan[0].minutes)
        assertEquals("corsa leggera", plan[1].title)
        assertEquals(60, plan[1].minutes)
        assertEquals("Palestra", plan[2].title)
    }

    @Test fun durationComesFromFormatWhenMissing() {
        val p = WeekPlan.parse("2026-12-10 18:00 Basket", formats).single()
        assertEquals(90, p.minutes)
        assertEquals(basket, p.format)
    }

    @Test fun invalidLinesAreSkipped() {
        assertTrue(WeekPlan.parse("domani sera | 2026-13-40 18:00 Basket | 2026-12-10 25:00 Basket | ", formats).isEmpty())
    }

    @Test fun durationIsClamped() {
        assertEquals(600, WeekPlan.parse("2026-12-10 18:00 900 Basket", formats).single().minutes)
    }

    @Test fun agendaMarksPulseEvents() {
        val zone = ZoneId.of("Europe/Rome")
        val start = LocalDateTime.of(2026, 12, 10, 18, 0).atZone(zone).toInstant().toEpochMilli()
        val e = CalendarEvent("Basket", start, false, start + 90 * 60_000L, "Personale", id = 42)
        assertTrue(CalendarAgenda.format(listOf(e), zone, setOf(42L)).contains("[evento di Pulse, id 42]"))
        assertTrue(!CalendarAgenda.format(listOf(e), zone, emptySet()).contains("Pulse"))
    }
}
