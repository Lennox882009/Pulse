package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun fatigueFallsWithTimeAndPersonalFactorExtendsIt() {
        val load = MuscleLoad(now - 30 * h, now - 29 * h, "Gambe", mapOf("quadriceps" to 6.0))
        val normal = MuscleRecovery.compute(listOf(load), now).states.getValue("quadriceps")
        val slower = MuscleRecovery.compute(listOf(load), now, personal = mapOf("quadriceps|" to 1.2)).states.getValue("quadriceps")
        val later = MuscleRecovery.compute(listOf(load), now + 60 * h).states.getValue("quadriceps")
        assertTrue(slower.fatigue > normal.fatigue)
        assertTrue(normal.fatigue > 0.0)
        assertEquals(0.0, later.fatigue, 0.0001)
        assertEquals(0, later.hoursLeft)
    }

    @Test fun harderSetsNeedMoreTimeButCountTheSameInTheWeek() {
        val load = MuscleLoad(now - 30 * h, now - 29 * h, "Gambe", mapOf("quadriceps" to 6.0))
        val plain = MuscleRecovery.compute(listOf(load), now).states.getValue("quadriceps")
        val hard = MuscleRecovery.compute(listOf(load.copy(effort = mapOf("quadriceps" to 7.5))), now).states.getValue("quadriceps")
        assertTrue(hard.hoursLeft > plain.hoursLeft)
        assertEquals(plain.weeklySets, hard.weeklySets, 0.0)
    }

    @Test fun trainingATiredMuscleAddsPartOfWhatWasMissing() {
        val first = MuscleLoad(0, h, "Basket", mapOf("quadriceps" to 4.0)) // 48 h
        val second = MuscleLoad(24 * h, 25 * h, "Gambe", mapOf("quadriceps" to 4.0))
        val w = MuscleRecovery.timeline(listOf(second, first), "quadriceps")
        assertEquals(48.0, w[0].neededHours, 0.001)
        // Alla seconda seduta mancavano 25 ore: se ne aggiungono la metà.
        assertEquals(60.5, w[1].neededHours, 0.001)
        assertEquals(12.5, w[1].carriedHours, 0.001)
        assertEquals(0, w[1].block)
        val rested = MuscleRecovery.timeline(listOf(first, second.copy(startMs = 100 * h, endMs = 101 * h)), "quadriceps")
        assertEquals(1, rested[1].block)
        assertEquals(0.0, rested[1].carriedHours, 0.001)
        assertEquals(13, MuscleRecovery.compute(listOf(first, second), 26 * h).states.getValue("quadriceps").carriedHours)
    }

    @Test fun habitDependsOnHowOftenThatSportWorkedTheMuscle() {
        val day = 24 * h
        fun basket(d: Long) = MuscleLoad(d * day, d * day + h, "Basket", mapOf("quadriceps" to 6.0), sport = "sport:8")
        val weekly = (0L..4L).map { basket(it * 7) }
        assertEquals(1.0, MuscleRecovery.withHabit(weekly, 0).last().habit.getValue("quadriceps"), 0.0001)
        val often = (0L..10L).map { basket(it * 3) }
        assertEquals(0.85, MuscleRecovery.withHabit(often, 0).last().habit.getValue("quadriceps"), 0.0001)
        val gym = MuscleLoad(40 * day, 40 * day + h, "Gambe", mapOf("quadriceps" to 6.0), sport = "palestra")
        assertEquals(1.15, MuscleRecovery.withHabit(often + gym, 0).last().habit.getValue("quadriceps"), 0.0001)
        // Storico troppo corto: non si sa.
        assertTrue(MuscleRecovery.withHabit(listOf(basket(30)), 25 * day).single().habit.isEmpty())
    }

    private fun set(type: String = "normal", reps: Int? = 8, rpe: Double? = null, kg: Double? = 50.0) = HevySet(0, type, kg, reps, null, null, rpe)

    @Test fun setEffortFollowsFailureRpeAndVeryHeavySets() {
        assertEquals(1.0, MuscleRecovery.setEffort(set()), 0.0)
        assertEquals(1.25, MuscleRecovery.setEffort(set("failure", reps = 2)), 0.0)
        assertEquals(1.25, MuscleRecovery.setEffort(set(rpe = 10.0)), 0.0)
        assertEquals(1.0, MuscleRecovery.setEffort(set(rpe = 8.5)), 0.0)
        assertEquals(0.75, MuscleRecovery.setEffort(set(rpe = 7.0)), 0.0)
        assertEquals(0.75, MuscleRecovery.setEffort(set(reps = 3)), 0.0)
        assertEquals(1.0, MuscleRecovery.setEffort(set(reps = 3, kg = null)), 0.0)
    }

    @Test fun sessionVoteCountsOnlyWhenNoSetSaysHowHardItWas() {
        val templates = mapOf("t" to HevyTemplate("t", "Panca", "weight_reps", "chest", listOf("triceps"), "barbell"))
        fun workout(vararg sets: HevySet) = HevyWorkout("w", "Petto", "", 0, h, h, listOf(HevyExercise(0, "Panca", "", "t", null, sets.toList())))
        val plain = workout(set(), set(), set("warmup"))
        assertEquals(2.0, MuscleRecovery.effortSets(plain, templates, null).getValue("chest"), 0.0001)
        assertEquals(1.0, MuscleRecovery.effortSets(plain, templates, 3).getValue("triceps"), 0.0001)
        assertEquals(2.3, MuscleRecovery.effortSets(plain, templates, 5).getValue("chest"), 0.0001)
        assertEquals(1.7, MuscleRecovery.effortSets(plain, templates, 2).getValue("chest"), 0.0001)
        assertEquals(2.25, MuscleRecovery.effortSets(workout(set(), set("failure")), templates, 5).getValue("chest"), 0.0001)
    }

    @Test fun readyListHasRestedMusclesBelowWeeklyGoal() {
        val load = MuscleLoad(now - 100 * h, now - 99 * h, "Petto", mapOf("chest" to 4.0))
        val r = MuscleRecovery.compute(listOf(load), now)
        assertTrue(r.ready.any { it.muscle == "chest" })
        assertTrue(r.resting.isEmpty())
        assertNotNull(r.states.getValue("chest").lastMs)
        assertTrue(MuscleRecovery.compute(emptyList(), now).ready.isEmpty())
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
        val r = MuscleRecovery.compute(listOf(l), now, mapOf("quadriceps" to listOf("Ginocchio dx")))
        assertTrue(r.states.getValue("quadriceps").blocked)
        assertTrue(r.ready.none { it.muscle == "quadriceps" })
        assertTrue(r.ready.any { it.muscle == "chest" })
        assertEquals(listOf("quadriceps"), r.blocked.map { it.muscle })
        assertTrue(MuscleRecovery.statusText(r.states.getValue("quadriceps")).startsWith("Bloccato"))
    }

    @Test fun recoverySessionIsInformativeAndDoesNotChangeFatigue() {
        val l = load.copy(sets = mapOf("quadriceps" to 6.0, "chest" to 6.0))
        val plain = MuscleRecovery.compute(listOf(l), now)
        val withSession = MuscleRecovery.compute(listOf(l), now, sessions = listOf(session(2, 60, "quadriceps")))
        assertEquals(plain.states.getValue("quadriceps").fatigue, withSession.states.getValue("quadriceps").fatigue, 0.0)
        assertEquals(plain.states.getValue("quadriceps").hoursLeft, withSession.states.getValue("quadriceps").hoursLeft)
        assertNotNull(withSession.states.getValue("quadriceps").lastRecovery)
        assertNull(withSession.states.getValue("chest").lastRecovery)
    }

    @Test fun sessionBeforeTheWorkoutIsNotShown() {
        val r = MuscleRecovery.compute(listOf(load), now, sessions = listOf(session(40, 60)))
        assertNull(r.states.getValue("quadriceps").lastRecovery)
    }

    @Test fun lastWorkoutIdIsKept() {
        val r = MuscleRecovery.compute(listOf(load.copy(workoutId = "w1")), now)
        assertEquals("w1", r.states.getValue("quadriceps").lastId)
    }

    @Test fun onlyActiveInjuriesBlockTheirZones() {
        val day = java.time.LocalDate.parse("2026-12-12")
        fun issue(type: String, zones: String, start: String = "2026-12-10") =
            HealthIssue(id = zones.length.toLong() + type.length, type = type, title = "t-$type", zones = zones, severity = 3, startDate = start, plannedDays = 10, createdAt = 0, updatedAt = 0)
        val b = MuscleRecovery.blockedFrom(listOf(issue(IssueType.INJURY, "quadriceps,calves"), issue(IssueType.ILLNESS, "chest"), issue(IssueType.INJURY, "glutes", "2026-12-20")), day)
        assertEquals(setOf("quadriceps", "calves"), b.keys)
    }
}

class RecoveryTimerTest {
    private val names = mapOf("calves" to "Polpacci", "quadriceps" to "Quadricipiti")
    private fun nameOf(id: String) = names[id] ?: id
    private val plan = TimerPlan("Foam roller", listOf(TimerStep("Polpacci", 60, listOf("calves")), TimerStep("Quadricipiti", 120, listOf("quadriceps"))))

    @Test fun parseStepsReadsSecondsAndMinutesAndSkipsInvalid() {
        val s = RecoveryPlans.parseSteps("Polpaccio sinistro 60; Quadricipiti 2 min; Boh 3; ; solo testo", names.keys, ::nameOf)
        assertEquals(listOf("Polpaccio sinistro" to 60, "Quadricipiti" to 120), s.map { it.name to it.seconds })
        assertEquals(listOf("calves"), s[0].zones)
        assertEquals(listOf("quadriceps"), s[1].zones)
    }

    @Test fun parseStepsCapsTheNumberOfSteps() {
        val text = (1..30).joinToString(";") { "Passo $it 30" }
        assertEquals(RecoveryPlans.MAX_STEPS, RecoveryPlans.parseSteps(text, emptyList(), ::nameOf).size)
    }

    @Test fun timerMovesThroughStepsAndFinishes() {
        val r = TimerRun(plan, runningSince = 0L)
        assertEquals(0, r.stepIndex(10_000)); assertEquals(50, r.stepRemainingSec(10_000))
        assertEquals(1, r.stepIndex(60_000)); assertEquals(120, r.stepRemainingSec(60_000))
        assertTrue(!r.finished(179_000)); assertTrue(r.finished(180_000))
    }

    @Test fun pauseStopsTheClockAndResumeContinues() {
        val p = TimerRun(plan, runningSince = 0L).pause(30_000)
        assertEquals(30_000L, p.active(500_000))
        val again = p.resume(500_000)
        assertEquals(40_000L, again.active(510_000))
    }

    @Test fun skipJumpsToNextStepAndDoesNotCountAsDoneTime() {
        val r = TimerRun(plan, runningSince = 0L).skip(20_000)
        assertEquals(1, r.stepIndex(20_000))
        assertEquals(20_000L, r.active(20_000))
        assertEquals(0, TimerRun(plan, runningSince = 0L).skip(20_000).sessionMinutes(20_000))
    }

    @Test fun completedSessionUsesActiveTimeOnly() {
        val skipped = TimerRun(plan, runningSince = 0L).skip(0)
        val done = skipped.completed()
        assertEquals(120_000L, done.activeMs)
        assertEquals(2, done.sessionMinutes(0))
        assertTrue(done.registered)
        assertEquals(listOf("calves", "quadriceps"), TimerRun(plan, runningSince = 0L).completed().doneZones(0))
    }

    @Test fun shortSessionsAreNotRegistered() {
        assertEquals(0, TimerRun(plan, runningSince = 0L).sessionMinutes(20_000))
        assertEquals(1, TimerRun(plan, runningSince = 0L).sessionMinutes(40_000))
    }

    @Test fun tipUsesFavouritesOnRestingZonesOnly() {
        val load = MuscleLoad(0, 3_600_000L, "Gambe", mapOf("quadriceps" to 6.0))
        val report = MuscleRecovery.compute(listOf(load), 4 * 3_600_000L, blocked = mapOf("calves" to listOf("x")))
        assertNull(TodayAdvice.recoveryTip(emptyList(), report, 3))
        val tip = TodayAdvice.recoveryTip(listOf("Stretching", "Yoga / Mobilità"), report, 3)!!
        assertEquals("Yoga / Mobilità", tip.type)
        assertEquals(listOf("quadriceps"), tip.zones)
    }

    @Test fun splitDividesMinutesAcrossZones() {
        val p = RecoveryPlans.split("Stretching", 10, listOf("calves", "quadriceps"), ::nameOf)
        assertEquals(listOf(300, 300), p.steps.map { it.seconds })
        assertEquals(60, RecoveryPlans.split("X", 2, listOf("a", "b", "c"), ::nameOf).steps[0].seconds)
    }
}

class RecoveryNudgesTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private fun w(id: String, endAgoMin: Long, strain: Double = 8.0, type: Int = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_RUNNING) =
        WorkoutItem("x", java.time.Instant.ofEpochMilli(now - (endAgoMin + 30) * min), java.time.Instant.ofEpochMilli(now - endAgoMin * min), null, null, strain, null, id = id, type = type)

    @Test fun afterWorkoutOnlyRecentUnnotifiedRealWorkouts() {
        val E = androidx.health.connect.client.records.ExerciseSessionRecord
        val ws = listOf(w("a", 10), w("old", 200), w("easy", 5, strain = 0.2), w("yoga", 5, type = E.EXERCISE_TYPE_YOGA), w("seen", 5))
        val due = RecoveryNudges.afterWorkoutDue(ws, now, setOf("seen"), emptyList())
        assertEquals(listOf("a"), due.map { it.id })
    }

    @Test fun afterWorkoutSkippedWhenRecoveryAlreadyDone() {
        val s = RecoverySession(1, "Stretching", now - 5 * min, 10)
        assertTrue(RecoveryNudges.afterWorkoutDue(listOf(w("a", 10)), now, emptySet(), listOf(s)).isEmpty())
    }

    @Test fun eveningRules() {
        val today = java.time.LocalDate.parse("2026-12-13")
        assertFalse(RecoveryNudges.eveningDue(21 * 60 + 29, 21 * 60 + 30, null, today, false))
        assertTrue(RecoveryNudges.eveningDue(21 * 60 + 30, 21 * 60 + 30, null, today, false))
        assertFalse(RecoveryNudges.eveningDue(22 * 60, 21 * 60 + 30, today.toString(), today, false))
        assertFalse(RecoveryNudges.eveningDue(22 * 60, 21 * 60 + 30, null, today, true))
        assertFalse(RecoveryNudges.eveningDue(23 * 60 + 45, 21 * 60 + 30, null, today, false))
    }

    @Test fun tipsNeedFavouritesAndEveningFallsBackToTypeOnly() {
        assertNull(RecoveryNudges.afterTip(emptyList(), null, "a", 1))
        assertNull(RecoveryNudges.eveningTip(emptyList(), null, 1))
        val t = RecoveryNudges.eveningTip(listOf("Stretching"), null, 1)!!
        assertEquals(emptyList<String>(), t.zones)
        assertEquals("Se ti va: Stretching, 10 min.", t.text)
    }

    @Test fun afterTipUsesMusclesOfThatWorkoutAndSkipsBlocked() {
        val load = MuscleLoad(0, 3_600_000L, "Gambe", mapOf("quadriceps" to 6.0, "calves" to 6.0), workoutId = "w1")
        val report = MuscleRecovery.compute(listOf(load), 4_000_000L, blocked = mapOf("calves" to listOf("x")))
        val t = RecoveryNudges.afterTip(listOf("Stretching"), report, "w1", 1)!!
        assertEquals(listOf("quadriceps"), t.zones)
        assertEquals(emptyList<String>(), RecoveryNudges.afterTip(listOf("Stretching"), report, "other", 1)!!.zones)
    }

    @Test fun remainingSecCountsDownTheWholeSession() {
        val plan = TimerPlan("X", listOf(TimerStep("a", 60), TimerStep("b", 60)))
        val r = TimerRun(plan, runningSince = 0L)
        assertEquals(120, r.remainingSec(0)); assertEquals(90, r.remainingSec(30_000)); assertEquals(0, r.remainingSec(200_000))
    }
}
