package app.pulse.data

import androidx.health.connect.client.records.SleepSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SleepSessionsTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val day = LocalDate.of(2026, 12, 14)
    private val target = 480

    private fun at(hour: Int, min: Int = 0, date: LocalDate = day) = LocalDateTime.of(date, java.time.LocalTime.of(hour, min)).atZone(zone).toInstant()

    private fun rec(hour: Int, min: Int, durationMin: Long, id: String = "$hour:$min", vararg stages: Pair<Int, Long>): SleepRec {
        val start = at(hour, min)
        var cursor = start
        val items = stages.map { (stage, minutes) ->
            val end = cursor.plusSeconds(minutes * 60)
            SleepStageItem(id, cursor, end, stage).also { cursor = end }
        }
        return SleepRec(id, start, start.plusSeconds(durationMin * 60), items)
    }

    private val night = rec(
        0, 0, 450, "notte",
        SleepSessionRecord.STAGE_TYPE_LIGHT to 240L, SleepSessionRecord.STAGE_TYPE_DEEP to 90L,
        SleepSessionRecord.STAGE_TYPE_REM to 90L, SleepSessionRecord.STAGE_TYPE_AWAKE to 30L,
    )
    private val nap = rec(13, 0, 90, "pisolino", SleepSessionRecord.STAGE_TYPE_DEEP to 40L, SleepSessionRecord.STAGE_TYPE_REM to 50L)

    private fun days(vararg r: SleepRec) = SleepSessions.byDay(r.toList(), target, zone)

    private fun recovery(score: Int?) = Scores.recovery(60.0, 50.0, 55.0, 60.0, score, hrvLogStdDev = 0.2)

    @Test fun napNoLongerGetsANightScore() {
        // Il problema di partenza: letto come notte, questo pisolino valeva quasi 60/100.
        assertTrue(SleepSessions.summarize(listOf(nap), target).score in 55..62)
        val d = days(nap)
        assertNull(d.nights[day])
        assertEquals(90, d.napMin[day])
        assertEquals(setOf(day), d.napOnly)
    }

    @Test fun nightPlusNapKeepsNightScoreAndRecovery() {
        val alone = days(night)
        val both = days(night, nap)
        assertEquals(alone.nights[day], both.nights[day])
        assertEquals(recovery(alone.nights[day]?.score), recovery(both.nights[day]?.score))
        assertEquals(420, both.nights[day]!!.asleepMin)
        assertEquals(90, both.napMin[day])
        assertTrue(both.napOnly.isEmpty())
    }

    @Test fun onlyNapsBehaveLikeNoNight() {
        val none = days()
        val only = days(nap)
        assertEquals(none.nights, only.nights)
        assertEquals(recovery(null), recovery(only.nights[day]?.score))
    }

    @Test fun restTotalIncludesNapWithoutChangingTheNight() {
        val p = DailyPoint(day, 70, 5.0, 85, 420, null, null, 0, napMin = 45)
        assertEquals(465.0, p.restMin()!!, 0.0)
        assertEquals(420, p.asleepMin)
        // Un giorno di soli pisolini non entra nelle medie.
        assertNull(p.copy(asleepMin = null).restMin())
    }

    @Test fun nightTimeShortSleepIsNotANap() {
        val r = rec(2, 0, 90)
        assertFalse(SleepSessions.isNap(r, zone))
        assertEquals(90, days(r).nights[day]!!.asleepMin)
    }

    @Test fun durationAndHourBoundaries() {
        assertTrue(SleepSessions.isNap(rec(13, 0, 180), zone))
        assertFalse(SleepSessions.isNap(rec(13, 0, 181), zone))
        assertFalse(SleepSessions.isNap(rec(13, 0, 0), zone))
        assertFalse(SleepSessions.isNap(rec(9, 59, 90), zone))
        assertTrue(SleepSessions.isNap(rec(10, 0, 90), zone))
        assertTrue(SleepSessions.isNap(rec(19, 59, 90), zone))
        assertFalse(SleepSessions.isNap(rec(20, 0, 90), zone))
        // Sonno diurno lungo (turnisti): resta come prima.
        assertEquals(420, days(rec(10, 0, 420)).nights[day]!!.asleepMin)
    }

    @Test fun usesLocalTimeNotUtc() {
        // Le 10:30 di Roma in inverno sono le 09:30 UTC.
        assertTrue(SleepSessions.isNap(rec(10, 30, 60), zone))
        assertFalse(SleepSessions.isNap(rec(10, 30, 60), ZoneId.of("UTC")))
    }

    @Test fun sessionsWithoutStagesAndAwakeTime() {
        assertEquals(90, days(rec(14, 0, 90)).napMin[day])
        // 200 minuti a letto ma 170 dormiti: conta il dormito.
        val r = rec(14, 0, 200, "a", SleepSessionRecord.STAGE_TYPE_LIGHT to 170L, SleepSessionRecord.STAGE_TYPE_AWAKE to 30L)
        assertEquals(170, days(r).napMin[day])
    }

    @Test fun severalNapsAreSummedOnceAndNeverChangeRecovery() {
        val later = rec(17, 0, 30)
        val d = days(night, nap, nap.copy(id = "altra-app"), later)
        assertEquals(120, d.napMin[day])
        assertEquals(days(night).nights[day], d.nights[day])
    }

    @Test fun nightWithoutNapsIsUnchanged() {
        val d = days(night)
        assertEquals(SleepSessions.summarize(listOf(night), target), d.nights[day])
        assertTrue(d.napMin.isEmpty())
    }

    @Test fun hrvDuringNapsOrDayIsIgnored() {
        val records = listOf(at(2) to 60.0, at(13, 30) to 120.0, at(16) to 130.0)
        assertEquals(60.0, HrvNights.byDay(records, days(night, nap).nights)[day]!!, 0.0)
        assertTrue(HrvNights.byDay(records, days(nap).nights).isEmpty())
    }

    @Test fun monthlyAverageIncludesNapsAndSaysSo() {
        fun report(napMin: Int) = MonthlyReport.compute(
            (0L..3L).map { DailyPoint(day.minusDays(it), 70, 5.0, 85, 420, null, null, 0, napMin = napMin) },
            emptyList(), emptyList(), emptyList(), emptyList(), java.time.YearMonth.from(day), zone,
        ).metrics.first { it.label.startsWith("Sonno medio") }
        assertEquals("Sonno medio (con riposi)", report(60).label)
        assertEquals(8.0, report(60).value!!, 0.001)
        assertEquals("Sonno medio", report(0).label)
        assertEquals(7.0, report(0).value!!, 0.001)
    }

    private fun piece(fromDay: Long, h: Int, m: Int, durationMin: Long): SleepRec {
        val start = at(h, m, day.plusDays(fromDay))
        return SleepRec("$fromDay-$h:$m", start, start.plusSeconds(durationMin * 60))
    }

    @Test fun shortPauseIsAWakeWithoutAsking() {
        val d = days(piece(-1, 22, 0, 115), piece(0, 0, 25, 395))
        assertTrue(d.doubts.isEmpty())
        val n = d.nights[day]!!
        assertEquals(510, n.asleepMin)
        assertEquals(540, n.inBedMin)
        assertEquals(30, n.awakeMin)
        assertNull(d.nights[day.minusDays(1)])
        assertTrue(d.napMin.isEmpty())
    }

    @Test fun doubtfulPauseIsOneNightUntilAnswered() {
        val first = piece(-1, 22, 0, 115)
        val second = piece(0, 0, 45, 375)
        val open = days(first, second)
        val doubt = open.doubts.single()
        assertEquals(50, doubt.gapMin)
        assertNull(doubt.answer)
        assertEquals(490, open.nights[day]!!.asleepMin)
        assertEquals(50, open.nights[day]!!.awakeMin)
        val split = SleepSessions.byDay(listOf(first, second), target, zone, mapOf(doubt.key to SleepDoubt.SEPARATE))
        assertEquals(375, split.nights[day]!!.asleepMin)
        assertEquals(115, split.nights[day.minusDays(1)]!!.asleepMin)
        val joined = SleepSessions.byDay(listOf(first, second), target, zone, mapOf(doubt.key to SleepDoubt.AWAKE))
        assertEquals(open.nights, joined.nights)
        assertEquals(doubt.copy(answer = null), SleepDoubt.decode(doubt.encode()))
    }

    @Test fun longPauseMeansTwoRestsAndOnlyTheLongerIsTheNight() {
        val d = days(piece(0, 0, 0, 100), piece(0, 4, 0, 240))
        assertTrue(d.doubts.isEmpty())
        assertEquals(240, d.nights[day]!!.asleepMin)
        assertEquals(100, d.napMin[day])
    }

    @Test fun lateMorningSecondSleepIsAskedToo() {
        // Notte fino alle 9:30, poi 10:15–11:30: senza la domanda il secondo pezzo sarebbe un pisolino.
        val d = days(piece(0, 1, 0, 510), piece(0, 10, 15, 75))
        assertEquals(45, d.doubts.single().gapMin)
        assertEquals(585, d.nights[day]!!.asleepMin)
        assertTrue(d.napMin.isEmpty())
        val split = SleepSessions.byDay(listOf(piece(0, 1, 0, 510), piece(0, 10, 15, 75)), target, zone, mapOf(d.doubts.single().key to SleepDoubt.SEPARATE))
        assertEquals(75, split.napMin[day])
    }
}
