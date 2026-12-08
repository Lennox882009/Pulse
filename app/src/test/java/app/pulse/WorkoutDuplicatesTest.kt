package app.pulse

import app.pulse.data.WorkoutDuplicates
import app.pulse.data.WorkoutItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorkoutDuplicatesTest {
    private val t = Instant.parse("2026-12-08T10:00:00Z")
    private fun w(id: String, startMin: Long, endMin: Long, distance: Double? = null) =
        WorkoutItem("Corsa", t.plusSeconds(startMin * 60), t.plusSeconds(endMin * 60), 140, 170, 8.0, 300, id = id, distanceM = distance)

    @Test fun overlappingSessionsAreSuspected() {
        val pairs = WorkoutDuplicates.find(listOf(w("a", 0, 60), w("b", 2, 58), w("c", 120, 150)))
        assertEquals(1, pairs.size)
        assertEquals(setOf("a", "b"), setOf(pairs[0].first.id, pairs[0].second.id))
    }

    @Test fun backToBackSessionsAreNot() {
        assertTrue(WorkoutDuplicates.find(listOf(w("a", 0, 30), w("b", 30, 60), w("c", 25, 40).copy(id = "c"))).none { setOf(it.first.id, it.second.id) == setOf("a", "b") })
    }

    @Test fun decidedPairsAreSkippedInAnyOrder() {
        val list = listOf(w("a", 0, 60), w("b", 0, 60))
        assertEquals(1, WorkoutDuplicates.find(list).size)
        assertTrue(WorkoutDuplicates.find(list, setOf(WorkoutDuplicates.pairKey("b", "a"))).isEmpty())
    }

    @Test fun richerSessionAndNames() {
        assertTrue(WorkoutDuplicates.richness(w("a", 0, 60, 5000.0)) > WorkoutDuplicates.richness(w("b", 0, 60)))
        assertEquals("Fitbit", WorkoutDuplicates.sourceName("com.fitbit.FitbitMobile"))
        assertEquals("Pulse", WorkoutDuplicates.sourceName("app.pulse"))
    }
}
