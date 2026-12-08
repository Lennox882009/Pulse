package app.pulse

import app.pulse.data.HistoryImport
import app.pulse.data.HistoryRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HistoryRangeTest {
    private val today = LocalDate.of(2026, 12, 8)

    @Test fun windowsStepBackBySevenDays() {
        assertEquals(today, HistoryRange.windowEnd(today, 0, 7))
        assertEquals(today.minusDays(14), HistoryRange.windowEnd(today, 2, 7))
    }

    @Test fun cannotGoBeforeFirstData() {
        assertEquals(0, HistoryRange.maxOffset(today, null, 7))
        assertEquals(0, HistoryRange.maxOffset(today, today.minusDays(3), 7))
        assertEquals(1, HistoryRange.maxOffset(today, today.minusDays(7), 7))
        assertEquals(4, HistoryRange.maxOffset(today, today.minusDays(30), 7))
    }

    @Test fun bucketsAverageOrSumAndKeepEmptyGroupsNull() {
        val mon = LocalDate.of(2026, 12, 7)
        val series = listOf(mon.minusDays(7) to null, mon to 4.0, mon.plusDays(1) to 6.0, mon.plusDays(2) to null)
        val avg = HistoryRange.bucket(series, 1)
        assertEquals(listOf(mon.minusDays(7), mon), avg.map { it.first })
        assertNull(avg[0].second)
        assertEquals(5.0, avg[1].second!!, 1e-9)
        assertEquals(10.0, HistoryRange.bucket(series, 1, sum = true)[1].second!!, 1e-9)
        assertEquals(LocalDate.of(2026, 12, 1), HistoryRange.bucket(series, 2).last().first)
        assertEquals(series, HistoryRange.bucket(series, 0))
    }

    @Test fun importStepsAndLabels() {
        assertEquals(30, HistoryImport.steps.first())
        assertEquals(HistoryImport.ALL, HistoryImport.steps.last())
        assertEquals("Tutto lo storico", HistoryImport.label(HistoryImport.ALL))
        assertEquals("Ultimo anno", HistoryImport.label(365))
        assertEquals("Ultimi 2 anni", HistoryImport.label(730))
        assertEquals(HistoryImport.steps.indexOf(180), HistoryImport.indexOf(180))
        assertEquals(HistoryImport.steps.indexOf(90), HistoryImport.indexOf(80))
        assertTrue(HistoryImport.indexOf(HistoryImport.ALL) == HistoryImport.steps.lastIndex)
    }
}
