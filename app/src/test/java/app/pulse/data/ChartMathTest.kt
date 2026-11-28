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
}
