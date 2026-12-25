package app.pulse.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightSeriesTest {
    private val start = Instant.parse("2026-12-14T21:37:00Z")
    private val end = Instant.parse("2026-12-15T06:02:00Z")

    private fun p(minute: Long, v: Double) = NightPoint(start.plusSeconds(minute * 60), v)

    @Test fun cleanKeepsOnlyNightAndPlausibleValuesInOrder() {
        val raw = listOf(
            p(120, 60.0), p(10, 70.0), p(-5, 65.0), NightPoint(end.plusSeconds(60), 60.0), p(30, 400.0), p(60, 10.0),
        )
        val c = NightSeries.clean(NightSignal.HR, raw, start, end)
        assertEquals(listOf(70.0, 60.0), c.map { it.value })
        assertTrue(c[0].time.isBefore(c[1].time))
    }

    @Test fun spo2RangeIsStricter() {
        val c = NightSeries.clean(NightSignal.SPO2, listOf(p(1, 96.0), p(2, 60.0), p(3, 100.0)), start, end)
        assertEquals(listOf(96.0, 100.0), c.map { it.value })
    }

    @Test fun downsampleKeepsFirstAndLast() {
        val pts = (0 until 1000).map { p(it.toLong(), 60.0 + it % 7) }
        val d = NightSeries.downsample(pts, 100)
        assertTrue(d.size <= 100)
        assertEquals(pts.first(), d.first())
        assertEquals(pts.last(), d.last())
    }

    @Test fun downsampleLeavesShortListsAlone() {
        val pts = (0 until 10).map { p(it.toLong(), 60.0) }
        assertEquals(pts, NightSeries.downsample(pts, 100))
    }

    @Test fun meanOfEmptyIsNull() {
        assertNull(NightSeries.mean(emptyList()))
        assertEquals(65.0, NightSeries.mean(listOf(p(1, 60.0), p(2, 70.0)))!!, 0.0)
    }

    @Test fun missingSignalIsEmpty() {
        assertTrue(NightSeries.EMPTY.of(NightSignal.SPO2).isEmpty())
    }

    @Test fun valueWrittenAtWakeCountsOnlyWhenTheNightHasNone() {
        val start = java.time.Instant.parse("2026-12-23T22:00:00Z")
        val end = java.time.Instant.parse("2026-12-24T07:46:00Z")
        val pick = { times: List<java.time.Instant> -> NightWindow.nightOrWake(times, { it }, start, end) }
        val inside = start.plusSeconds(3600)
        val atWake = end.plusSeconds(20)
        val later = end.plusSeconds(4 * 3600L)
        assertEquals(listOf(atWake), pick(listOf(atWake, later)))
        assertEquals(listOf(inside), pick(listOf(inside, atWake)))
        assertEquals(emptyList<java.time.Instant>(), pick(listOf(later, start.minusSeconds(60))))
    }
}
