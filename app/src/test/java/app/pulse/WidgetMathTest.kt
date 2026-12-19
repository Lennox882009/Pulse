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

    @Test fun ringPlanKeepsTextsInsideTheSlot() {
        for (slot in listOf(60f, 90f, 120f, 160f, 240f)) {
            val p = WidgetMath.ringPlan(slot, 4f, 1f, 200f)
            val text = when (p.level) { 2 -> WidgetMath.ringTextHeight(1f, true); 1 -> WidgetMath.ringTextHeight(1f, false); else -> 0f }
            assertEquals("slot $slot", true, p.dp + text + 4f <= slot + 0.01f || p.dp == 24f)
        }
    }

    @Test fun ringPlanDropsTextBeforeShrinkingTheRing() {
        assertEquals(2, WidgetMath.ringPlan(200f, 4f, 1f, 200f).level)
        assertEquals(1, WidgetMath.ringPlan(80f, 4f, 1f, 200f).level)
        assertEquals(0, WidgetMath.ringPlan(60f, 4f, 1f, 200f).level)
    }

    @Test fun ringPlanWithoutRoomForLabelsInWidthShowsOnlyTheRing() {
        assertEquals(0, WidgetMath.ringPlan(300f, 4f, 1f, 200f, labelsFit = false).level)
    }

    @Test fun ringPlanRespectsWidthAndMax() {
        assertEquals(60f, WidgetMath.ringPlan(500f, 0f, 1f, 60f).dp, 0.01f)
        assertEquals(170f, WidgetMath.ringPlan(900f, 0f, 1f, 900f).dp, 0.01f)
        assertEquals(24f, WidgetMath.ringPlan(10f, 0f, 1f, 100f).dp, 0.01f)
    }

    @Test fun allocateHidesLowPriorityBlocksFirst() {
        val h = WidgetMath.allocate(150f, listOf(40f, 50f, 40f, 70f), listOf(100f, 100f, 100f, 100f))
        assertEquals(true, h[0] > 0f && h[1] > 0f && h[2] > 0f)
        assertEquals(0f, h[3], 0.01f)
        assertEquals(150f, h.sum(), 0.01f)
        assertEquals(true, h[0] >= 40f && h[1] >= 50f && h[2] >= 40f)
    }

    @Test fun allocateFillsAllTheSpaceAndRespectsMinimums() {
        val h = WidgetMath.allocate(600f, listOf(50f, 60f), listOf(100f, 100f))
        assertEquals(600f, h.sum(), 0.01f)
        assertEquals(true, h.all { it >= 50f })
        val tight = WidgetMath.allocate(110f, listOf(50f, 60f), listOf(100f, 100f))
        assertEquals(50f, tight[0], 0.01f)
        assertEquals(60f, tight[1], 0.01f)
    }

    @Test fun allocateWithNoRoomShowsNothing() {
        assertEquals(listOf(0f, 0f), WidgetMath.allocate(10f, listOf(50f, 60f), listOf(100f, 100f)))
    }

    @Test fun macroRowsGrowWithHeight() {
        assertEquals(0, WidgetMath.macroRows(10f, 1f))
        assertEquals(1, WidgetMath.macroRows(30f, 1f))
        assertEquals(2, WidgetMath.macroRows(70f, 1f))
        assertEquals(3, WidgetMath.macroRows(300f, 1f))
    }

    @Test fun listRowsKeepsRoomForTheMoreLine() {
        assertEquals(3, WidgetMath.listRows(100f, 24f, 18f, 3))
        assertEquals(3, WidgetMath.listRows(100f, 24f, 18f, 9))
        assertEquals(1, WidgetMath.listRows(40f, 24f, 18f, 9))
        assertEquals(0, WidgetMath.listRows(100f, 24f, 18f, 0))
    }

    @Test fun moreTextUsesTheRightForm() {
        assertEquals("e un altro", WidgetMath.moreText(1))
        assertEquals("e altri 3", WidgetMath.moreText(3))
    }

    @Test fun ringTextHeightGrowsWithDetail() {
        assertEquals(true, WidgetMath.ringTextHeight(1f, true) > WidgetMath.ringTextHeight(1f, false))
        assertEquals(true, WidgetMath.ringTextHeight(2f, false) > WidgetMath.ringTextHeight(1f, false))
    }

    @Test fun ringValueSizeShrinksWithMoreDigits() {
        assertEquals(true, WidgetMath.ringValueSp(80f, 5) < WidgetMath.ringValueSp(80f, 2))
        assertEquals(true, WidgetMath.ringValueSp(120f, 2) > WidgetMath.ringValueSp(60f, 2))
        assertEquals(10, WidgetMath.ringValueSp(20f, 4))
    }
}
