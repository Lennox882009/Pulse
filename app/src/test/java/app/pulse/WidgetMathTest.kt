package app.pulse

import app.pulse.data.CalendarEvent
import app.pulse.data.FoodEntry
import app.pulse.widget.WidgetMath
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WidgetMathTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val now = LocalDateTime.of(2026, 12, 15, 13, 0)
    private fun ms(d: LocalDateTime) = d.atZone(zone).toInstant().toEpochMilli()

    @Test fun fractionIsClampedAndSafe() {
        assertEquals(0f, WidgetMath.fraction(100, 0), 0f)
        assertEquals(0.5f, WidgetMath.fraction(50, 100), 0f)
        assertEquals(1f, WidgetMath.fraction(300, 100), 0f)
    }

    @Test fun whenLabelsSayTodayTomorrowAndWeekday() {
        assertEquals("Oggi 18:30", WidgetMath.whenLabel(ms(LocalDateTime.of(2026, 12, 15, 18, 30)), false, now, zone))
        assertEquals("Domani 09:00", WidgetMath.whenLabel(ms(LocalDateTime.of(2026, 12, 16, 9, 0)), false, now, zone))
        assertEquals("Mer 23", WidgetMath.whenLabel(ms(LocalDateTime.of(2026, 12, 23, 0, 0)), false, now, zone).substringBefore(" 00"))
    }

    @Test fun allDayEventsShowNoTime() {
        val utcMidnight = LocalDate.of(2026, 12, 15).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals("Oggi, tutto il giorno", WidgetMath.whenLabel(utcMidnight, true, now, zone))
    }

    @Test fun upcomingDropsFinishedEventsAndKeepsOrder() {
        val t = ms(now)
        val past = CalendarEvent("Finito", t - 7_200_000, false, t - 3_600_000)
        val later = CalendarEvent("Dopo", t + 7_200_000, false, t + 9_000_000)
        val soon = CalendarEvent("Ora", t - 600_000, false, t + 600_000)
        val r = WidgetMath.upcoming(listOf(later, past, soon), t, 5)
        assertEquals(listOf("Ora", "Dopo"), r.map { it.title })
        assertEquals(1, WidgetMath.upcoming(listOf(later, soon), t, 1).size)
    }

    @Test fun foodOfTodayOnly() {
        val today = LocalDate.of(2026, 12, 15)
        val a = FoodEntry(1, "Pasta", 400, 12, 80, 4, ms(LocalDateTime.of(2026, 12, 15, 12, 0)))
        val b = FoodEntry(2, "Ieri", 500, 10, 10, 10, ms(LocalDateTime.of(2026, 12, 14, 20, 0)))
        assertEquals(listOf("Pasta"), WidgetMath.foodTotals(listOf(a, b), today, zone).map { it.name })
    }

    @Test fun strainTextHandlesMissing() {
        assertEquals("--", WidgetMath.strainText(null))
        assertEquals("--", WidgetMath.strainText(0.0))
        assertEquals("11,4", WidgetMath.strainText(11.4))
    }
}
