package app.pulse.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepJudgmentsTest {
    private val start = Instant.parse("2026-12-14T21:37:00Z")
    private val end = Instant.parse("2026-12-15T06:02:00Z")

    private fun sleep(asleep: Int = 426, inBed: Int = 504, deep: Int = 52, rem: Int = 87, awake: Int = 19, stages: Boolean = true) =
        SleepSummary(start, end, asleep, inBed, deep, rem, asleep - deep - rem, awake, stages, 53)

    @Test fun durationLevels() {
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.duration(480, 480))
        assertEquals(SleepLevel.GOOD, SleepJudgments.duration(440, 480))
        assertEquals(SleepLevel.FAIR, SleepJudgments.duration(390, 480))
        assertEquals(SleepLevel.POOR, SleepJudgments.duration(330, 480))
        assertEquals(SleepLevel.BAD, SleepJudgments.duration(200, 480))
    }

    @Test fun efficiencyLevels() {
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.efficiency(460, 500))
        assertEquals(SleepLevel.GOOD, SleepJudgments.efficiency(430, 500))
        assertEquals(SleepLevel.BAD, SleepJudgments.efficiency(300, 500))
        assertNull(SleepJudgments.efficiency(300, 0))
    }

    @Test fun continuityLevels() {
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.continuity(15))
        assertEquals(SleepLevel.FAIR, SleepJudgments.continuity(40))
        assertEquals(SleepLevel.BAD, SleepJudgments.continuity(90))
    }

    @Test fun remBandIsTwoSided() {
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.rem(22.0))
        assertEquals(SleepLevel.GOOD, SleepJudgments.rem(18.0))
        assertEquals(SleepLevel.GOOD, SleepJudgments.rem(27.0))
        assertEquals(SleepLevel.BAD, SleepJudgments.rem(5.0))
        assertEquals(SleepLevel.BAD, SleepJudgments.rem(40.0))
    }

    @Test fun deepAndHeartDipLevels() {
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.deep(14.0))
        assertEquals(SleepLevel.POOR, SleepJudgments.deep(6.0))
        assertEquals(SleepLevel.EXCELLENT, SleepJudgments.heartDip(16.0))
        assertEquals(SleepLevel.POOR, SleepJudgments.heartDip(4.0))
        assertEquals(SleepLevel.BAD, SleepJudgments.heartDip(-2.0))
    }

    @Test fun heartDipFromSamples() {
        val awake = (0 until 60).map { start.minusSeconds(60L * 60 * 3 + it * 600L) to 80 }
        val asleep = (0 until 40).map { start.plusSeconds(it * 600L) to 64 }
        val dip = SleepJudgments.heartDipPct(awake + asleep, start, end)!!
        assertEquals(20.0, dip, 0.01)
    }

    @Test fun heartDipNeedsEnoughSamples() {
        val awake = (0 until 5).map { start.minusSeconds(3600L + it * 60L) to 80 }
        val asleep = (0 until 40).map { start.plusSeconds(it * 600L) to 64 }
        assertNull(SleepJudgments.heartDipPct(awake + asleep, start, end))
    }

    @Test fun withoutStagesOnlyDurationAndEfficiency() {
        val list = SleepJudgments.of(sleep(stages = false), 480, null)
        assertEquals(6, list.size)
        assertEquals(setOf(SleepAspect.DURATION, SleepAspect.EFFICIENCY), list.filter { it.level != null }.map { it.aspect }.toSet())
    }

    @Test fun fullNightHasFourJudgmentsWithoutHeartDip() {
        val list = SleepJudgments.of(sleep(), 480, null)
        assertNull(list.first { it.aspect == SleepAspect.HEART_DIP }.level)
        assertEquals(5, list.count { it.level != null })
        assertEquals("7 h 6 min", list.first { it.aspect == SleepAspect.DURATION }.detail)
    }
}
