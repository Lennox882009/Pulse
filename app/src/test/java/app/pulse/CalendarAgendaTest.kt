package app.pulse

import app.pulse.data.CalendarAgenda
import app.pulse.data.CalendarEvent
import app.pulse.data.CoachActions
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarAgendaTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun at(day: String, time: String) = java.time.LocalDateTime.parse("${day}T$time").atZone(zone).toInstant().toEpochMilli()

    @Test fun groupsEventsByDayWithTimesAndCalendar() {
        val text = CalendarAgenda.format(
            listOf(
                CalendarEvent("Basket", at("2026-12-11", "18:00"), false, at("2026-12-11", "19:30"), "Personale"),
                CalendarEvent("Ferie", at("2026-12-12", "00:00"), true, at("2026-12-13", "00:00")),
                CalendarEvent("Riunione", at("2026-12-11", "09:30"), false, at("2026-12-11", "10:00"), "Lavoro"),
            ),
            zone,
        )
        val lines = text.lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("11/12"))
        assertTrue(lines[0].indexOf("Riunione") < lines[0].indexOf("Basket"))
        assertTrue(lines[0].contains("18:00-19:30 Basket (Personale)"))
        assertTrue(lines[1].contains("tutto il giorno Ferie"))
    }

    @Test fun emptyAgendaIsEmptyText() {
        assertEquals("", CalendarAgenda.format(emptyList(), zone))
    }

    @Test fun rangeDefaultsAndLimits() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals(today to today.plusDays(7), CalendarAgenda.range(null, null, today))
        assertEquals(LocalDate.of(2026, 12, 20) to LocalDate.of(2026, 12, 31), CalendarAgenda.range("2026-12-31", "2026-12-20", today))
        assertEquals(today to today.plusDays(120), CalendarAgenda.range("2026-12-07", "2030-01-01", today))
        assertEquals(today to today.plusDays(7), CalendarAgenda.range("boh", "no", today))
    }

    @Test fun findsRequestAndStripsIt() {
        val today = LocalDate.of(2026, 12, 7)
        val r = CalendarAgenda.findRequest("""Guardo un attimo. [[LEGGI_CALENDARIO {"da":"2026-12-20","a":"2026-12-31"}]]""", today)
        assertNotNull(r)
        assertEquals(LocalDate.of(2026, 12, 20), r!!.from)
        assertEquals(LocalDate.of(2026, 12, 31), r.to)
        assertEquals("Guardo un attimo.", r.cleaned)
    }

    @Test fun requestWithoutJsonUsesDefaultWeek() {
        val today = LocalDate.of(2026, 12, 7)
        val r = CalendarAgenda.findRequest("[[LEGGI_CALENDARIO]]", today)!!
        assertEquals(today, r.from)
        assertEquals(today.plusDays(7), r.to)
        assertNull(CalendarAgenda.findRequest("niente di che", today))
    }

    @Test fun calendarsActionIsRegistered() {
        val spec = CoachActions.specs["CALENDARI"]
        assertNotNull(spec)
        assertEquals("Leggi: Lavoro", spec!!.summary(mapOf("leggi" to "Lavoro")))
    }
}
