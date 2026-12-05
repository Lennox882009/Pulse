package app.pulse

import app.pulse.data.Calibration
import app.pulse.data.MorningSample
import app.pulse.data.WorkoutSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationTest {
    @Test
    fun noRatingsKeepsStandardScale() {
        val s = Calibration.state(emptyList(), emptyList())
        assertEquals(1.0, s.strainFactor, 0.0)
        assertEquals(0, s.recoveryShift)
        assertTrue(s.isDefault)
    }

    @Test
    fun fewRatingsMoveTheScaleOnlyALittle() {
        // un solo allenamento da 10 valutato 5 (atteso 18): la correzione piena sarebbe x1,8
        val f = Calibration.strainFactor(listOf(WorkoutSample(10.0, 5)))
        assertTrue("fattore $f", f > 1.0 && f < 1.15)
    }

    @Test
    fun manyConsistentRatingsConvergeTowardsPersonalScale() {
        val samples = List(60) { WorkoutSample(10.0, 5) }
        val f = Calibration.strainFactor(samples)
        assertTrue("fattore $f", f > 1.5)
        assertEquals(18.0, Calibration.personalStrain(10.0, f), 2.0)
    }

    @Test
    fun hardWorkoutsRatedEasyLowerTheFactor() {
        val f = Calibration.strainFactor(List(40) { WorkoutSample(14.0, 2) })
        assertTrue("fattore $f", f < 0.8)
    }

    @Test
    fun factorAndShiftAreBounded() {
        assertEquals(1.6, Calibration.strainFactor(List(500) { WorkoutSample(1.0, 5) }), 0.0)
        assertEquals(15, Calibration.recoveryShift(List(500) { MorningSample(5, 5) }))
        assertEquals(-15, Calibration.recoveryShift(List(500) { MorningSample(99, 1) }))
    }

    @Test
    fun ignoresTinyStrainAndInvalidRatings() {
        val s = Calibration.state(listOf(WorkoutSample(0.2, 5), WorkoutSample(10.0, 9)), listOf(MorningSample(50, 0)))
        assertEquals(0, s.workoutCount)
        assertEquals(0, s.morningCount)
    }

    @Test
    fun personalValuesStayInRange() {
        assertEquals(21.0, Calibration.personalStrain(20.0, 1.6), 0.0)
        assertEquals(100, Calibration.personalRecovery(95, 15))
        assertEquals(0, Calibration.personalRecovery(5, -15))
    }
}
