package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MechanicalStrainTest {
    private fun set(type: String = "normal", rpe: Double? = null) = HevySet(0, type, 60.0, 8, null, null, rpe)
    private fun workout(sets: List<HevySet>, minutes: Int = 60) = HevyWorkout(
        "w", "Push", "", 0L, minutes * 60_000L, 0L, listOf(HevyExercise(0, "Panca", "", "t", null, sets)),
    )

    @Test fun setWeightFromRpeAndType() {
        assertEquals(0.5, MechanicalStrain.setWeight(set(rpe = 6.0)), 1e-9)
        assertEquals(1.2, MechanicalStrain.setWeight(set(rpe = 10.0)), 1e-9)
        assertEquals(0.85, MechanicalStrain.setWeight(set(rpe = 5.0)), 1e-9) // RPE fuori scala: tipo di serie
        assertEquals(1.15, MechanicalStrain.setWeight(set("failure")), 1e-9)
        assertEquals(0.90, MechanicalStrain.setWeight(set("dropset")), 1e-9)
        assertEquals(0.85, MechanicalStrain.setWeight(set()), 1e-9)
    }

    @Test fun warmupSetsAreExcluded() {
        val w = workout(listOf(set("warmup"), set("warmup")), 30)
        assertEquals(0.0, MechanicalStrain.trimp(w), 0.0)
    }

    @Test fun trimpIsSetsPlusDuration() {
        // 10 serie normali: S = 8,5; 60 minuti: 6,5 * 8,5 + 0,35 * 60 = 55,25 + 21 = 76,25
        val w = workout(List(10) { set() }, 60)
        assertEquals(76.25, MechanicalStrain.trimp(w), 1e-9)
    }

    @Test fun durationIsClamped() {
        val short = workout(List(4) { set() }, 3)   // 3 min -> 10
        val long = workout(List(4) { set() }, 300)  // 300 min -> 120
        assertEquals(6.5 * 3.4 + 0.35 * 10, MechanicalStrain.trimp(short), 1e-9)
        assertEquals(6.5 * 3.4 + 0.35 * 120, MechanicalStrain.trimp(long), 1e-9)
    }

    @Test fun coverageIgnoresLargeGaps() {
        val start = Instant.ofEpochMilli(0)
        val end = Instant.ofEpochMilli(60 * 60_000L)
        val full = (0..60 step 1).map { Instant.ofEpochMilli(it * 60_000L) }
        assertEquals(1.0, MechanicalStrain.coverage(full, start, end), 1e-9)
        // 0-20 minuti coperti, poi un buco di 40 minuti: copertura 1/3
        val partial = (0..20).map { Instant.ofEpochMilli(it * 60_000L) } + listOf(Instant.ofEpochMilli(60 * 60_000L))
        assertEquals(20.0 / 60.0, MechanicalStrain.coverage(partial, start, end), 1e-9)
        assertEquals(0.0, MechanicalStrain.coverage(emptyList(), start, end), 0.0)
    }

    @Test fun hybridWhenHeartRateCoversHalfOrMore() {
        val r = MechanicalStrain.combine(mech = 80.0, cardioTrimp = 50.0, coverage = 0.5)
        assertEquals(0.6 * 80.0 + 0.4 * 50.0, r.trimp, 1e-9)
        assertEquals(MechanicalStrain.SOURCE_HYBRID, r.source)
    }

    @Test fun mechanicalOnlyWhenHeartRateMissingOrSparse() {
        val none = MechanicalStrain.combine(80.0, null, 0.0)
        assertEquals(80.0, none.trimp, 0.0)
        assertEquals(MechanicalStrain.SOURCE_MECH_ONLY, none.source)
        val sparse = MechanicalStrain.combine(80.0, 50.0, 0.49)
        assertEquals(80.0, sparse.trimp, 0.0)
        assertEquals(MechanicalStrain.SOURCE_MECH_ONLY, sparse.source)
    }

    @Test fun badges() {
        assertEquals(MechanicalStrain.BADGE_MISSING_CARDIO, MechanicalStrain.badge(MechanicalStrain.SOURCE_MECH_ONLY, 5.0, true))
        assertEquals(MechanicalStrain.BADGE_NO_DATA, MechanicalStrain.badge(null, 0.0, true))
        assertNull(MechanicalStrain.badge(null, 0.0, false))
        assertNull(MechanicalStrain.badge(MechanicalStrain.SOURCE_HYBRID, 7.0, true))
    }

    @Test fun mechanicalOnlyWorkoutIsAddedToTheDayNotSubtracted() {
        // Giornata con carico libero 100: l'allenamento solo-serie (carico 60) si somma, il carico libero resta
        val day = StrainSpace.strainOf(100.0)
        val withExtra = StrainSpace.day(day, emptyList(), listOf(StrainSpace.strainOf(60.0) to 1.0))
        assertEquals(StrainSpace.strainOf(160.0), withExtra, 1e-6)
        assertTrue(withExtra > day)
    }
}
