package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ScoresTest {
    @Test
    fun sleepScoreIsZeroWhenThereIsNoSleep() {
        assertEquals(0, Scores.sleepScore(0, 0, 0, 0, false, 480))
    }

    @Test
    fun sleepScoreIsBoundedAndRewardsTargetDuration() {
        val shortNight = Scores.sleepScore(240, 250, 0, 0, false, 480)
        val fullNight = Scores.sleepScore(480, 500, 0, 0, false, 480)

        assertTrue(shortNight in 0..100)
        assertTrue(fullNight in 0..100)
        assertTrue(fullNight > shortNight)
    }

    @Test
    fun strainGrowsWithTrimpAndIsBounded() {
        val low = Scores.strain(20.0)
        val high = Scores.strain(200.0)

        assertTrue(low in 0.0..21.0)
        assertTrue(high in 0.0..21.0)
        assertTrue(high > low)
    }

    @Test
    fun recoveryIsUnavailableWithoutComparableSignals() {
        assertNull(Scores.recovery(null, null, null, null, null))
    }

    @Test
    fun recoveryUsesSleepWhenOtherSignalsAreMissing() {
        assertEquals(80, Scores.recovery(null, null, null, null, 80))
    }

    @Test
    fun medianHandlesEvenAndOddSamples() {
        assertEquals(3.0, Scores.median(listOf(5.0, 1.0, 3.0))!!, 0.0)
        assertEquals(2.5, Scores.median(listOf(5.0, 1.0, 3.0, 2.0))!!, 0.0)
    }

    @Test
    fun hrvAtItsPersonalBaselineIsCentered() {
        val score = Scores.recovery(50.0, 50.0, null, null, null, hrvLogStdDev = 0.2)
        assertEquals(50, score)
    }

    @Test
    fun higherLogHrvImprovesRecoveryContribution() {
        val atBaseline = Scores.recovery(50.0, 50.0, null, null, null, hrvLogStdDev = 0.2)
        val aboveBaseline = Scores.recovery(60.0, 50.0, null, null, null, hrvLogStdDev = 0.2)
        assertTrue(aboveBaseline!! > atBaseline!!)
    }

    @Test
    fun tanakaMaxHeartRateEstimateUsesAge() {
        assertEquals(187, Scores.estimatedMaxHr(30))
    }

    @Test
    fun trimpWeightsHigherHeartRateZonesMoreHeavily() {
        val start = Instant.parse("2026-01-01T10:00:00Z")
        val lowZone = Scores.trimp(listOf(start to 110, start.plusSeconds(60) to 110), maxHr = 200)
        val highZone = Scores.trimp(listOf(start to 180, start.plusSeconds(60) to 180), maxHr = 200)

        assertTrue(highZone > lowZone)
    }
}
