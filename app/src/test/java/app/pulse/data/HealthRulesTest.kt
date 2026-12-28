package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HealthRulesTest {
    private fun issue(
        start: String = "2026-12-10",
        days: Int = 10,
        status: String = IssueStatus.ACTIVE,
        closed: String? = null,
        type: String = IssueType.INJURY,
    ) = HealthIssue(
        id = 1, type = type, title = "Ginocchio", severity = 3, startDate = start,
        plannedDays = days, status = status, closedDate = closed, createdAt = 0, updatedAt = 0,
    )

    @Test fun scaleIsClampedToOneFive() {
        assertEquals(1, HealthRules.clampScale(0))
        assertEquals(5, HealthRules.clampScale(9))
        assertEquals(3, HealthRules.clampScale(3))
    }

    @Test fun expectedEndAddsPlannedDays() {
        assertEquals("2026-12-20", issue().expectedEnd())
    }

    @Test fun dueOnlyWhenActiveAndPeriodOver() {
        assertFalse(HealthRules.isDue(issue(), LocalDate.of(2026, 12, 19)))
        assertTrue(HealthRules.isDue(issue(), LocalDate.of(2026, 12, 20)))
        assertFalse(HealthRules.isDue(issue(status = IssueStatus.PENDING), LocalDate.of(2026, 12, 25)))
        assertFalse(HealthRules.isDue(issue(status = IssueStatus.CLOSED), LocalDate.of(2026, 12, 25)))
    }

    @Test fun dayNumberStartsAtOneAndStopsAtPlanned() {
        assertEquals(1, HealthRules.dayNumber(issue(), LocalDate.of(2026, 12, 10)))
        assertEquals(4, HealthRules.dayNumber(issue(), LocalDate.of(2026, 12, 13)))
        assertEquals(10, HealthRules.dayNumber(issue(), LocalDate.of(2027, 1, 30)))
    }

    @Test fun activeOnRespectsStartAndClose() {
        val i = issue(closed = "2026-12-15", status = IssueStatus.CLOSED)
        assertFalse(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 9)))
        assertTrue(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 14)))
        assertFalse(HealthRules.isActiveOn(i, LocalDate.of(2026, 12, 15)))
    }

    @Test fun sideIsBilateralUnlessInjury() {
        assertEquals(BodySide.LEFT, HealthRules.normalizedSide(IssueType.INJURY, BodySide.LEFT))
        assertEquals(BodySide.BOTH, HealthRules.normalizedSide(IssueType.ILLNESS, BodySide.LEFT))
        assertEquals(BodySide.BOTH, HealthRules.normalizedSide(IssueType.INJURY, "boh"))
    }

    @Test fun zoneListSplitsAndTrims() {
        val i = issue().copy(zones = "ginocchio, quadricipite ,")
        assertEquals(listOf("ginocchio", "quadricipite"), i.zoneList())
    }
}

class HealthRulesActionsTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun issue(status: String = IssueStatus.ACTIVE) = HealthIssue(
        id = 1, type = IssueType.INJURY, title = "Ginocchio", severity = 3, startDate = "2026-12-10",
        plannedDays = 10, status = status, createdAt = 0, updatedAt = 0,
    )

    @Test fun extendAddsDaysAndReactivates() {
        val e = HealthRules.extend(issue(IssueStatus.PENDING), 3, 5L)
        assertEquals(13, e.plannedDays)
        assertEquals(IssueStatus.ACTIVE, e.status)
        assertEquals("2026-12-23", e.expectedEnd())
    }

    @Test fun closeSetsDateAndStatus() {
        val c = HealthRules.close(issue(), today, 5L)
        assertEquals(IssueStatus.CLOSED, c.status)
        assertEquals("2026-12-14", c.closedDate)
    }

    @Test fun healingCanBeInThePast() {
        val c = HealthRules.close(issue(), today, 5L, today.minusDays(2))
        assertEquals("2026-12-12", c.closedDate)
        // Correggere la data su un malanno già concluso la sostituisce.
        assertEquals("2026-12-13", HealthRules.close(c, today, 6L, today.minusDays(1)).closedDate)
    }

    @Test fun healingStaysBetweenStartAndToday() {
        val start = java.time.LocalDate.parse(issue().startDate)
        assertEquals(true, HealthRules.healedAllowed(issue(), start, today))
        assertEquals(true, HealthRules.healedAllowed(issue(), today, today))
        assertEquals(false, HealthRules.healedAllowed(issue(), start.minusDays(1), today))
        assertEquals(false, HealthRules.healedAllowed(issue(), today.plusDays(1), today))
    }

    @Test fun reopenCountsFromToday() {
        val c = HealthRules.close(issue(), today, 5L)
        val r = HealthRules.reopen(c, 5, today, 6L)
        assertEquals(IssueStatus.ACTIVE, r.status)
        assertEquals(1, r.reopenedCount)
        assertEquals(null, r.closedDate)
        // iniziato il 10, oggi il 14 (4 giorni trascorsi) + 5 = finisce il 19
        assertEquals("2026-12-19", r.expectedEnd())
    }

    @Test fun daysLeftNeverNegative() {
        assertEquals(6, HealthRules.daysLeft(issue(), today))
        assertEquals(0, HealthRules.daysLeft(issue(), LocalDate.of(2027, 1, 30)))
    }

    @Test fun parseZonesAcceptsNamesIdsAndPrefixes() {
        val ids = listOf("quadriceps", "calves", "chest")
        val name = { id: String -> when (id) { "quadriceps" -> "Quadricipiti"; "calves" -> "Polpacci"; else -> "Petto" } }
        assertEquals(listOf("quadriceps", "calves"), HealthRules.parseZones("quadricipiti, polpacci", ids, name))
        assertEquals(listOf("chest"), HealthRules.parseZones("chest, petto", ids, name))
        assertEquals(listOf("calves"), HealthRules.parseZones("polp", ids, name))
        assertEquals(emptyList<String>(), HealthRules.parseZones("boh", ids, name))
    }
}

class HealthRemindersTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun issue(id: Long, status: String = IssueStatus.ACTIVE, start: String = "2026-12-10", days: Int = 10) = HealthIssue(
        id = id, type = IssueType.INJURY, title = "M$id", severity = 3, startDate = start, plannedDays = days, status = status, createdAt = 0, updatedAt = 0,
    )

    @Test fun onlyExpiredActiveIssuesGoToVerification() {
        val a = issue(1, days = 10)            // finisce il 20
        val b = issue(2, days = 3)             // finito il 13
        val c = issue(3, IssueStatus.PENDING, days = 3)
        val d = issue(4, IssueStatus.CLOSED, days = 3)
        assertEquals(listOf(2L), HealthRules.toVerify(listOf(a, b, c, d), today).map { it.id })
    }

    @Test fun verificationRepeatsEveryInterval() {
        val p = listOf(issue(1, IssueStatus.PENDING))
        val h = 3_600_000L
        assertEquals(true, HealthRules.shouldRemindVerify(p, 0L, 2 * h, 2))
        assertEquals(false, HealthRules.shouldRemindVerify(p, 0L, 2 * h - 1, 2))
        assertEquals(false, HealthRules.shouldRemindVerify(emptyList(), 0L, 10 * h, 2))
    }

    @Test fun diaryAsksOncePerDayAfterTheChosenTime() {
        val open = listOf(issue(1), issue(2), issue(3, IssueStatus.CLOSED))
        // prima dell'ora scelta: niente
        assertEquals(emptyList<Long>(), HealthRules.diaryTargets(open, emptySet(), 19 * 60, 20 * 60, null, today).map { it.id })
        // dopo l'ora: i malanni aperti senza voce oggi
        assertEquals(listOf(1L, 2L), HealthRules.diaryTargets(open, emptySet(), 20 * 60 + 5, 20 * 60, null, today).map { it.id })
        assertEquals(listOf(2L), HealthRules.diaryTargets(open, setOf(1L), 21 * 60, 20 * 60, null, today).map { it.id })
        // già mandato oggi: niente
        assertEquals(emptyList<Long>(), HealthRules.diaryTargets(open, emptySet(), 21 * 60, 20 * 60, today.toString(), today).map { it.id })
    }
}

class HealthCoachRulesTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun issue(id: Long, type: String = IssueType.INJURY, status: String = IssueStatus.ACTIVE, closed: String? = null) = HealthIssue(
        id = id, type = type, title = "M$id", severity = 3, startDate = "2026-12-10", plannedDays = 10, status = status, closedDate = closed, createdAt = 0, updatedAt = 0,
    )

    @Test fun estimateIsOnlyAnAddition() {
        val i = HealthRules.withEstimate(issue(1), 14, 1L)
        assertEquals(10, i.plannedDays)
        assertEquals(14, i.coachEstimateDays)
        val used = HealthRules.useEstimate(i, 2L)
        assertEquals(14, used.plannedDays)
        assertEquals(DurationSource.COACH, used.durationSource)
        val kept = HealthRules.discardEstimate(i, 3L)
        assertEquals(10, kept.plannedDays)
        assertEquals(null, kept.coachEstimateDays)
        assertEquals(DurationSource.USER, kept.durationSource)
        // senza stima non cambia nulla
        assertEquals(issue(1), HealthRules.useEstimate(issue(1), 4L))
    }

    @Test fun injuriesOnTheDayOnly() {
        val a = issue(1)
        val b = issue(2, IssueType.ILLNESS)
        val c = issue(3, closed = "2026-12-12", status = IssueStatus.CLOSED)
        assertEquals(listOf(1L), HealthRules.injuriesOn(listOf(a, b, c), today).map { it.id })
        assertEquals(listOf(1L, 3L), HealthRules.injuriesOn(listOf(a, b, c), LocalDate.of(2026, 12, 11)).map { it.id })
    }

    @Test fun recoveryNoteListsOpenIssues() {
        assertEquals(null, HealthRules.recoveryNote(emptyList(), today))
        assertEquals("malessere (M2)", HealthRules.recoveryNote(listOf(issue(2, IssueType.ILLNESS)), today))
        assertEquals(null, HealthRules.recoveryNote(listOf(issue(3, closed = "2026-12-12", status = IssueStatus.CLOSED)), today))
    }
}

class RecoveryRulesTest {
    private fun s(id: Long, start: Long, min: Int, ext: String? = null, type: String = RecoveryRules.STRETCHING) =
        RecoverySession(id, type, start, min, externalId = ext)

    private fun w(type: Int, startMin: Long, min: Long, id: String = "w$startMin") =
        WorkoutItem("x", java.time.Instant.ofEpochSecond(startMin * 60), java.time.Instant.ofEpochSecond((startMin + min) * 60), null, null, 3.0, null, id = id, type = type)

    @org.junit.Test fun stretchingYogaPilatesAreRecoveryOthersAreNot() {
        org.junit.Assert.assertEquals(RecoveryRules.STRETCHING, RecoveryRules.typeForExercise(androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING))
        org.junit.Assert.assertEquals(RecoveryRules.YOGA, RecoveryRules.typeForExercise(androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_PILATES))
        org.junit.Assert.assertNull(RecoveryRules.typeForExercise(androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
    }

    @org.junit.Test fun customTypesAreAddedWithoutDuplicates() {
        val all = RecoveryRules.allTypes(listOf("sauna", " Sauna ", "stretching", ""))
        org.junit.Assert.assertEquals(RecoveryRules.defaultTypes + "sauna", all)
    }

    @org.junit.Test fun favouritesKeepOnlyExistingTypes() {
        val all = RecoveryRules.allTypes(emptyList())
        org.junit.Assert.assertEquals(listOf(RecoveryRules.YOGA), RecoveryRules.cleanFavourites(listOf("yoga / mobilità", "boh", "YOGA / MOBILITÀ"), all))
    }

    @org.junit.Test fun resolveTypeMatchesPartialNames() {
        val all = RecoveryRules.allTypes(emptyList())
        org.junit.Assert.assertEquals(RecoveryRules.FOAM, RecoveryRules.resolveType("foam roller", all))
        org.junit.Assert.assertEquals(RecoveryRules.YOGA, RecoveryRules.resolveType("yoga", all))
        org.junit.Assert.assertNull(RecoveryRules.resolveType("", all))
    }

    @org.junit.Test fun overlapDetectsDuplicates() {
        val a = s(1, 0, 30)
        org.junit.Assert.assertTrue(RecoveryRules.isDuplicate(a, s(2, 10 * 60_000L, 30)))
        org.junit.Assert.assertFalse(RecoveryRules.isDuplicate(a, s(3, 25 * 60_000L, 30)))
        org.junit.Assert.assertFalse(RecoveryRules.isDuplicate(a, a))
        org.junit.Assert.assertTrue(RecoveryRules.isDuplicate(s(4, 0, 5, "x"), s(5, 99 * 60_000L, 5, "x")))
    }

    @org.junit.Test fun importSkipsKnownAndOverlappingAndNonRecovery() {
        val E = androidx.health.connect.client.records.ExerciseSessionRecord
        val ws = listOf(w(E.EXERCISE_TYPE_YOGA, 100, 30), w(E.EXERCISE_TYPE_RUNNING, 200, 30), w(E.EXERCISE_TYPE_STRETCHING, 300, 20))
        val manual = s(9, 300 * 60_000L, 15)
        var n = 0L
        val out = RecoveryRules.toImport(ws, listOf(manual), { ++n })
        org.junit.Assert.assertEquals(1, out.size)
        org.junit.Assert.assertEquals(RecoveryRules.YOGA, out[0].type)
        org.junit.Assert.assertEquals(RecoverySource.HEALTH_CONNECT, out[0].source)
        val again = RecoveryRules.toImport(ws, listOf(manual) + out, { ++n })
        org.junit.Assert.assertTrue(again.isEmpty())
    }

    @org.junit.Test fun manualConflictIgnoresItself() {
        val a = s(1, 0, 30)
        org.junit.Assert.assertNull(RecoveryRules.conflictWith(a, listOf(a)))
        org.junit.Assert.assertNotNull(RecoveryRules.conflictWith(s(2, 5 * 60_000L, 30), listOf(a)))
    }
}

class IssueStartTest {
    private val today = java.time.LocalDate.parse("2026-12-12")

    @org.junit.Test fun startCannotBeInTheFuture() {
        org.junit.Assert.assertTrue(HealthRules.startAllowed(today, today))
        org.junit.Assert.assertTrue(HealthRules.startAllowed(today.minusDays(3), today))
        org.junit.Assert.assertFalse(HealthRules.startAllowed(today.plusDays(1), today))
    }
}
