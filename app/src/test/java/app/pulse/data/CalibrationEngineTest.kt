package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationEngineTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun votes(n: Int, standard: Double, rating: Int, age: Long = 0, prefix: String = "w") =
        (1..n).map { CalVote("$prefix$it", now - age * day, standard, rating) }

    @Test fun fewerThanFiveEffectiveVotesChangesNothing() {
        val e = CalibrationEngine.strain("PESI", votes(4, 10.0, 5), now)
        assertFalse(e.active)
        assertEquals(1.0, e.applied, 0.0)
        assertEquals(0.0, e.ramp, 0.0)
        val r = CalibrationEngine.recovery(votes(4, 50.0, 1, prefix = "d"), now)
        assertEquals(0.0, r.applied, 0.0)
    }

    @Test fun noVotesIsNeutral() {
        val e = CalibrationEngine.strain("PESI", emptyList(), now)
        assertEquals(1.0, e.applied, 0.0)
        assertEquals(0, e.sampleCount)
        assertEquals(0, CalibrationEngine.recovery(emptyList(), now).applied.toInt())
    }

    @Test fun eightConsistentVotesGoldenValues() {
        val e = CalibrationEngine.strain("PESI", votes(8, 10.0, 4), now)
        assertEquals(8.0, e.effectiveVotes, 1e-9)
        assertEquals(0.5, e.ramp, 1e-9)
        assertEquals(0.2002, e.posteriorMean, 0.0005)
        assertEquals(1.1053, e.applied, 0.0005)
        val r = CalibrationEngine.recovery(votes(8, 50.0, 4, prefix = "d"), now)
        assertEquals(9.41, r.posteriorMean, 0.01)
        assertEquals(4.71, r.applied, 0.01)
    }

    @Test fun correctionIsLimited() {
        val e = CalibrationEngine.strain("PESI", votes(40, 5.0, 5), now)
        assertTrue(e.applied <= 1.25 + 1e-9)
        val r = CalibrationEngine.recovery(votes(40, 90.0, 1, prefix = "d"), now)
        assertTrue(r.applied >= -10.0 - 1e-9)
    }

    @Test fun oldVotesCountLess() {
        val fresh = CalibrationEngine.strain("PESI", votes(8, 10.0, 4), now)
        val old = CalibrationEngine.strain("PESI", votes(8, 10.0, 4, age = 180), now)
        assertTrue(old.effectiveVotes <= 8.0)
        assertEquals(8.0, old.effectiveVotes, 1e-9) // pesi uguali tra loro: ESS invariato
        assertTrue(Math.abs(old.posteriorMean) < Math.abs(fresh.posteriorMean))
    }

    @Test fun effectiveVotesDropWithUnevenAges() {
        val mixed = votes(4, 10.0, 4) + votes(4, 10.0, 4, age = 270, prefix = "o")
        val e = CalibrationEngine.strain("PESI", mixed, now)
        assertTrue(e.effectiveVotes < 8.0)
        assertTrue(e.effectiveVotes > 4.0)
    }

    @Test fun duplicateIdsCountOnce() {
        val v = votes(5, 10.0, 4) + CalVote("w1", now, 10.0, 4)
        assertEquals(5, CalibrationEngine.strain("PESI", v, now).sampleCount)
    }

    @Test fun outlierIsWinsorized() {
        val base = votes(9, 10.0, 3)
        val without = CalibrationEngine.strain("PESI", base, now)
        val with = CalibrationEngine.strain("PESI", base + CalVote("x", now, 1.0, 5), now)
        // il voto anomalo sposta la stima molto meno di quanto farebbe senza limite
        assertTrue(Math.abs(with.posteriorMean - without.posteriorMean) < 0.1)
    }

    @Test fun orderOfVotesDoesNotMatter() {
        val v = (1..9).map { CalVote("w$it", now - it * day, 6.0 + it, 1 + it % 5) }
        val a = CalibrationEngine.strain("PESI", v, now)
        val b = CalibrationEngine.strain("PESI", v.reversed(), now)
        assertEquals(a.sampleCount, b.sampleCount)
        assertEquals(a.effectiveVotes, b.effectiveVotes, 1e-9)
        assertEquals(a.posteriorMean, b.posteriorMean, 1e-9)
        assertEquals(a.applied, b.applied, 1e-9)
    }

    @Test fun easyWorkoutsAreIgnored() {
        assertEquals(0, CalibrationEngine.strain("PESI", votes(8, 0.5, 3), now).sampleCount)
    }

    @Test fun categoriesDoNotShareVotes() {
        val w = votes(8, 10.0, 4).map { CalibrationCategory.PESI to it }
        val s = CalibrationEngine.compute(w, emptyList(), now)
        assertEquals(8, s.strain.getValue(CalibrationCategory.PESI).sampleCount)
        assertEquals(0, s.strain.getValue(CalibrationCategory.CARDIO).sampleCount)
        assertEquals(1.0, s.strainFactor(CalibrationCategory.CARDIO), 0.0)
        assertEquals(8, s.totalVotes)
        assertEquals(0, s.recoveryShift)
        assertFalse(CalibrationCategory.all.contains("GIORNATA"))
    }

    @Test fun resetExcludesOlderVotes() {
        val w = votes(8, 10.0, 4).map { CalibrationCategory.PESI to it }
        val s = CalibrationEngine.compute(w, emptyList(), now, mapOf(CalibrationCategory.PESI to now))
        assertEquals(0, s.strain.getValue(CalibrationCategory.PESI).sampleCount)
        assertEquals(1.0, s.strainFactor(CalibrationCategory.PESI), 0.0)
        // l'azzeramento di una categoria non tocca le altre
        assertEquals(0, s.totalVotes)
    }

    @Test fun dayStrainIsTheSumOfCalibratedLoads() {
        // un solo allenamento e niente altro: lo sforzo del giorno coincide con quello dell'allenamento calibrato
        val w = StrainSpace.workout(10.0, 1.2)
        assertEquals(w, StrainSpace.day(10.0, listOf(10.0 to 1.2)), 1e-9)
        // fattore 1: nessun cambiamento
        assertEquals(12.0, StrainSpace.day(12.0, listOf(8.0 to 1.0, 5.0 to 1.0)), 1e-9)
        // il carico fuori dagli allenamenti non si scala
        val noWorkouts = StrainSpace.day(6.0, emptyList())
        assertEquals(6.0, noWorkouts, 1e-9)
        // due allenamenti con fattori diversi + giornata normale
        val trimp = StrainSpace.trimpOf(14.0)
        val free = trimp - StrainSpace.trimpOf(8.0) - StrainSpace.trimpOf(5.0)
        val expected = StrainSpace.strainOf(free + StrainSpace.trimpOf(8.0) * 1.25 + StrainSpace.trimpOf(5.0) * 0.8)
        assertEquals(expected, StrainSpace.day(14.0, listOf(8.0 to 1.25, 5.0 to 0.8)), 1e-9)
        // restano nei limiti della scala
        assertTrue(StrainSpace.day(20.9, listOf(20.9 to 1.25)) <= 21.0)
    }

    @Test fun categoryFromTypeSourceAndTitle() {
        assertEquals("PESI", WorkoutCategory.of(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, "Qualcosa"))
        assertEquals("CARDIO", WorkoutCategory.of(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, "Qualcosa"))
        assertEquals("PESI", WorkoutCategory.of(0, "Allenamento", source = "com.hevy"))
        assertEquals("PESI", WorkoutCategory.of(0, "Gambe e spalle"))
        assertEquals("CARDIO", WorkoutCategory.of(0, "Corsa lenta"))
        assertEquals("ALTRO", WorkoutCategory.of(0, "Basket · Dr2"))
    }
}
