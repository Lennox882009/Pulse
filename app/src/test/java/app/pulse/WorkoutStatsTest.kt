package app.pulse

import app.pulse.data.HeartRateZones
import app.pulse.data.WorkoutStats
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class WorkoutStatsTest {
    private val t0 = Instant.parse("2026-12-08T10:00:00Z")

    @Test fun zonesFollowPercentOfMax() {
        assertEquals(0, HeartRateZones.index(99, 200))
        assertEquals(1, HeartRateZones.index(100, 200))
        assertEquals(2, HeartRateZones.index(130, 200))
        assertEquals(3, HeartRateZones.index(150, 200))
        assertEquals(4, HeartRateZones.index(170, 200))
        assertEquals(5, HeartRateZones.index(190, 200))
    }

    @Test fun zoneMinutesAddUp() {
        val s = listOf(t0 to 100, t0.plusSeconds(120) to 150, t0.plusSeconds(240) to 190, t0.plusSeconds(300) to 190)
        assertArrayEquals(intArrayOf(2, 0, 2, 0, 2), WorkoutStats.zoneMinutes(s, 200))
    }

    @Test fun paceAndDistanceText() {
        assertEquals(300, WorkoutStats.paceSecPerKm(1500, 5000.0))
        assertEquals("5:00 /km", WorkoutStats.paceText(300))
        assertNull(WorkoutStats.paceSecPerKm(1500, null))
        assertNull(WorkoutStats.paceSecPerKm(1500, 10.0))
        assertEquals("5.20 km".replace('.', ','), WorkoutStats.distanceText(5200.0).replace('.', ','))
        assertEquals("800 m", WorkoutStats.distanceText(800.0))
    }

    @Test fun routeRoundTripAndDownsample() {
        val pts = (0 until 1000).map { 45.0 + it / 1000.0 to 9.0 + it / 2000.0 }
        val small = WorkoutStats.downsample(pts, 200)
        assertEquals(200, small.size)
        assertEquals(pts.first(), small.first())
        assertEquals(pts.last(), small.last())
        val back = WorkoutStats.decodeRoute(WorkoutStats.encodeRoute(small))
        assertEquals(200, back.size)
        assertEquals(small.first().first, back.first().first, 1e-6)
        assertEquals(emptyList<Pair<Double, Double>>(), WorkoutStats.decodeRoute(""))
        assertArrayEquals(intArrayOf(1, 2, 3, 4, 5), WorkoutStats.decodeZones(WorkoutStats.encodeZones(intArrayOf(1, 2, 3, 4, 5))))
    }
}
