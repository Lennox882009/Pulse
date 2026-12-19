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

    @Test fun scaleGrowsWithTheSmallerSideAndIsClamped() {
        assertEquals(1f, WidgetMath.scale(150f, 100f, 300f, 150f), 0f)
        assertEquals(2f, WidgetMath.scale(600f, 900f, 300f, 300f), 0f)
        assertEquals(2.4f, WidgetMath.scale(2000f, 2000f, 300f, 300f), 0f)
        assertEquals(1.5f, WidgetMath.scale(450f, 900f, 300f, 300f), 0f)
    }

    @Test fun rowsThatFitIsAtLeastOne() {
        assertEquals(1, WidgetMath.rowsThatFit(10f, 46f))
        assertEquals(3, WidgetMath.rowsThatFit(140f, 46f))
    }

    @Test fun textsForRingDetails() {
        assertEquals("7 h 20 min", WidgetMath.durationText(440))
        assertEquals("45 min", WidgetMath.durationText(45))
        assertEquals("8 h", WidgetMath.durationText(480))
        assertEquals("Alto", WidgetMath.recoveryWord(70))
        assertEquals("Medio", WidgetMath.recoveryWord(50))
        assertEquals("Basso", WidgetMath.recoveryWord(20))
        assertEquals(null, WidgetMath.recoveryWord(null))
    }

    @Test fun ringFitLeavesRoomForTexts() {
        val text = WidgetMath.ringTextHeight(1f, true)
        val d = WidgetMath.ringFit(slotDp = 120f, textDp = text, extraDp = 24f, widthLimitDp = 200f)
        assertEquals(true, d + text + 24f <= 120f)
        assertEquals(120f - text - 24f, d, 0.01f)
    }

    @Test fun ringFitNeverExceedsWidthOrMax() {
        assertEquals(60f, WidgetMath.ringFit(500f, 30f, 0f, 60f), 0.01f)
        assertEquals(170f, WidgetMath.ringFit(900f, 30f, 0f, 900f), 0.01f)
        assertEquals(36f, WidgetMath.ringFit(20f, 40f, 0f, 100f), 0.01f)
    }

    @Test fun ringTextHeightGrowsWithDetail() {
        assertEquals(true, WidgetMath.ringTextHeight(1f, true) > WidgetMath.ringTextHeight(1f, false))
        assertEquals(true, WidgetMath.ringTextHeight(2f, false) > WidgetMath.ringTextHeight(1f, false))
    }
}
