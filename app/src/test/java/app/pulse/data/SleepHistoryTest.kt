package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SleepHistoryTest {
    private fun night(date: String, min: Int, score: Int? = null, nap: Int = 0) =
        LocalDate.parse(date).let { it to SleepNight(it, min, nap, score) }

    private val today = LocalDate.parse("2027-01-02")
    private val december = WorkoutHistory.period(PeriodSpan.MONTH, LocalDate.parse("2026-12-10"))

    @Test fun votoDallePunteggio() {
        assertEquals(NightGrade.GOOD, SleepNight(today, 400, score = 80).grade)
        assertEquals(NightGrade.FAIR, SleepNight(today, 400, score = 79).grade)
        assertEquals(NightGrade.FAIR, SleepNight(today, 400, score = 65).grade)
        assertEquals(NightGrade.POOR, SleepNight(today, 400, score = 64).grade)
        assertEquals(NightGrade.UNRATED, SleepNight(today, 400).grade)
        assertEquals(NightGrade.UNRATED, SleepNight(today, 400, score = 0).grade)
    }

    @Test fun medieConRiposiESenzaPunteggiMancanti() {
        val t = SleepHistory.tally(listOf(night("2026-12-01", 400, 90, nap = 40).second, night("2026-12-02", 400).second))
        assertEquals(2, t.nights)
        assertEquals(420, t.avgMin)
        assertEquals(90, t.avgScore)
        assertEquals(1, t.good)
        assertEquals(0, t.poor)
        assertEquals(true, t.napped)
        assertNull(SleepHistory.tally(emptyList()).avgMin)
    }

    @Test fun confrontoConIlMesePrima() {
        val nights = mapOf(night("2026-11-05", 400), night("2026-12-05", 416))
        val now = SleepHistory.tally(SleepHistory.inPeriod(nights, december))
        val before = SleepHistory.tally(SleepHistory.inPeriod(nights, SleepHistory.previousRange(december, today)))
        assertEquals("16 min in più di novembre", SleepHistory.comparison(now, before, december, today))
    }

    @Test fun periodoInCorsoGuardaGliStessiGiorni() {
        val january = WorkoutHistory.period(PeriodSpan.MONTH, today)
        val previous = SleepHistory.previousRange(january, today)
        assertEquals(LocalDate.parse("2026-12-01"), previous.start)
        assertEquals(LocalDate.parse("2026-12-02"), previous.end)
    }

    @Test fun senzaPeriodoPrimaNienteConfronto() {
        val now = SleepHistory.tally(listOf(night("2026-12-05", 416).second))
        assertNull(SleepHistory.comparison(now, SleepHistory.tally(emptyList()), december, today))
    }

    @Test fun differenzeScritteBene() {
        assertEquals("uguale", SleepHistory.delta(0))
        assertEquals("8 min in meno", SleepHistory.delta(-8))
        assertEquals("1h 5m in più", SleepHistory.delta(65))
    }

    @Test fun mesiDellAnnoConDifferenza() {
        val nights = mapOf(night("2026-01-05", 400), night("2026-02-05", 430), night("2026-04-05", 400))
        val months = SleepHistory.months(nights, WorkoutHistory.period(PeriodSpan.YEAR, LocalDate.parse("2026-06-01")))
        assertEquals(listOf(1, 2, 4), months.map { it.start.monthValue })
        assertNull(months[0].deltaMin)
        assertEquals(30, months[1].deltaMin)
        assertNull(months[2].deltaMin)
    }

    @Test fun richiestaDelCoach() {
        val p = SleepHistory.request("anno", "2026", today)
        assertEquals(PeriodSpan.YEAR, p.span)
        assertEquals(LocalDate.parse("2026-01-01"), p.start)
    }
}
