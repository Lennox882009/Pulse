package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleRecoveryTest {
    private val now = 1_800_000_000_000L
    private val h = 3_600_000L

    @Test fun basketballTiresTheLegsAndAsksNothing() {
        val l = MuscleRecovery.loadFor(E.EXERCISE_TYPE_BASKETBALL, "Basket", now - 2 * h, now - h, 12.0, null)!!
        assertTrue(l.sets.getValue("quadriceps") > 0)
        assertNull(l.sets["chest"])
    }

    @Test fun unknownSportNeedsTheUserAndTheirChoiceWins() {
        assertNull(MuscleRecovery.loadFor(E.EXERCISE_TYPE_OTHER_WORKOUT, "Boh", now - 2 * h, now - h, 10.0, null))
        val l = MuscleRecovery.loadFor(E.EXERCISE_TYPE_OTHER_WORKOUT, "Boh", now - 2 * h, now - h, 10.0, listOf("Petto"))!!
        assertEquals(setOf("chest"), l.sets.keys)
    }

    @Test fun fatigueFallsWithTimeAndBadRecoveryExtendsIt() {
        val load = MuscleLoad(now - 30 * h, now - 29 * h, "Gambe", mapOf("quadriceps" to 6.0))
        val normal = MuscleRecovery.compute(listOf(load), now, 50).states.getValue("quadriceps")
        val tired = MuscleRecovery.compute(listOf(load), now, 20).states.getValue("quadriceps")
        val later = MuscleRecovery.compute(listOf(load), now + 60 * h, 50).states.getValue("quadriceps")
        assertTrue(tired.fatigue > normal.fatigue)
        assertTrue(normal.fatigue > 0.0)
        assertEquals(0.0, later.fatigue, 0.0001)
        assertEquals(0, later.hoursLeft)
    }

    @Test fun readyListHasRestedMusclesBelowWeeklyGoal() {
        val load = MuscleLoad(now - 100 * h, now - 99 * h, "Petto", mapOf("chest" to 4.0))
        val r = MuscleRecovery.compute(listOf(load), now, null)
        assertTrue(r.ready.any { it.muscle == "chest" })
        assertTrue(r.resting.isEmpty())
        assertNotNull(r.states.getValue("chest").lastMs)
        assertTrue(MuscleRecovery.compute(emptyList(), now, null).ready.isEmpty())
    }

    @Test fun parsesGroupNamesAndOverridesRoundTrip() {
        assertEquals(listOf("Gambe", "Spalle"), MuscleRecovery.parseGroups("gambe, SPALLE, boh"))
        val m = mapOf("a" to listOf("Gambe"), "b" to emptyList<String>())
        assertEquals(m, MuscleRecovery.overridesFromJson(MuscleRecovery.overridesToJson(m)))
    }
}
