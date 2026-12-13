package app.pulse.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HeartRateZonesTest {
    private val t0 = Instant.parse("2026-12-08T10:00:00Z")

    @Test fun boundariesAreInclusiveOnTheLowerEdge() {
        val expected = mapOf(99 to 0, 100 to 1, 119 to 1, 120 to 2, 139 to 2, 140 to 3, 159 to 3, 160 to 4, 179 to 4, 180 to 5, 220 to 5)
        expected.forEach { (bpm, z) -> assertEquals("bpm $bpm", z, HeartRateZones.index(bpm, 200)) }
    }

    @Test fun duplicateInstantsAreCountedOnce() {
        val s = listOf(t0 to 150, t0 to 150, t0.plusSeconds(60) to 150)
        // 3 minuti di dati contati come 2: 1 minuto fino al campione dopo + 1 minuto per l'ultimo, peso 3
        assertEquals(6.0, Scores.trimp(s, 200), 0.0)
        assertArrayEquals(intArrayOf(0, 0, 2, 0, 0), WorkoutStats.zoneMinutes(s, 200))
    }

    @Test fun trimpAndZoneMinutesUseTheSameZones() {
        val s = listOf(t0 to 110, t0.plusSeconds(60) to 130, t0.plusSeconds(120) to 150, t0.plusSeconds(180) to 170, t0.plusSeconds(240) to 190, t0.plusSeconds(300) to 80)
        assertArrayEquals(intArrayOf(1, 1, 1, 1, 1), WorkoutStats.zoneMinutes(s, 200))
        assertEquals(1.0 + 2 + 3 + 4 + 5, Scores.trimp(s, 200), 0.0)
    }

    @Test fun belowHalfOfMaxDoesNotCount() {
        val s = listOf(t0 to 90, t0.plusSeconds(60) to 90)
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 0), WorkoutStats.zoneMinutes(s, 200))
        assertEquals(0.0, Scores.trimp(s, 200), 0.0)
    }
}
