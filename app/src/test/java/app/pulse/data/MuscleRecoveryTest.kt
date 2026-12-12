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

class MuscleHealthTest {
    private val now = 1_800_000_000_000L
    private val h = 3_600_000L
    private val load = MuscleLoad(now - 30 * h, now - 29 * h, "Gambe", mapOf("quadriceps" to 6.0))

    private fun session(startAgoH: Long, min: Int, zones: String = "") =
        RecoverySession(startAgoH, "Stretching", now - startAgoH * h, min, zones)

    @Test fun blockedZoneIsNeitherReadyNorResting() {
        val l = MuscleLoad(now - 100 * h, now - 99 * h, "Gambe", mapOf("quadriceps" to 4.0, "chest" to 4.0))
        val r = MuscleRecovery.compute(listOf(l), now, null, mapOf("quadriceps" to listOf("Ginocchio dx")))
        assertTrue(r.states.getValue("quadriceps").blocked)
        assertTrue(r.ready.none { it.muscle == "quadriceps" })
        assertTrue(r.ready.any { it.muscle == "chest" })
        assertEquals(listOf("quadriceps"), r.blocked.map { it.muscle })
        assertTrue(MuscleRecovery.statusText(r.states.getValue("quadriceps")).startsWith("Bloccato"))
    }

    @Test fun recoverySessionLowersFatigueOnlyOnItsZones() {
        val plain = MuscleRecovery.compute(listOf(load.copy(sets = mapOf("quadriceps" to 6.0, "chest" to 6.0))), now, 50)
        val withSession = MuscleRecovery.compute(listOf(load.copy(sets = mapOf("quadriceps" to 6.0, "chest" to 6.0))), now, 50, sessions = listOf(session(2, 60, "quadriceps")))
        assertTrue(withSession.states.getValue("quadriceps").fatigue < plain.states.getValue("quadriceps").fatigue)
        assertEquals(plain.states.getValue("chest").fatigue, withSession.states.getValue("chest").fatigue, 0.0)
        assertEquals(6, withSession.states.getValue("quadriceps").recoveryBonusH)
        assertEquals(1, withSession.states.getValue("quadriceps").recoverySessions)
    }

    @Test fun sessionWithoutZonesCoversTheWholeBodyAndBonusIsCapped() {
        val many = (1L..5L).map { session(it, 90) }
        val r = MuscleRecovery.compute(listOf(load), now, 50, sessions = many)
        assertEquals(12, r.states.getValue("quadriceps").recoveryBonusH)
    }

    @Test fun sessionBeforeTheWorkoutDoesNothing() {
        val r = MuscleRecovery.compute(listOf(load), now, 50, sessions = listOf(session(40, 60)))
        assertEquals(0, r.states.getValue("quadriceps").recoveryBonusH)
    }

    @Test fun onlyActiveInjuriesBlockTheirZones() {
        val day = java.time.LocalDate.parse("2026-12-12")
        fun issue(type: String, zones: String, start: String = "2026-12-10") =
            HealthIssue(id = zones.length.toLong() + type.length, type = type, title = "t-$type", zones = zones, severity = 3, startDate = start, plannedDays = 10, createdAt = 0, updatedAt = 0)
        val b = MuscleRecovery.blockedFrom(listOf(issue(IssueType.INJURY, "quadriceps,calves"), issue(IssueType.ILLNESS, "chest"), issue(IssueType.INJURY, "glutes", "2026-12-20")), day)
        assertEquals(setOf("quadriceps", "calves"), b.keys)
    }
}
