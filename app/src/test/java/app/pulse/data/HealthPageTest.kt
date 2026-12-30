package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HealthPageTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 30)

    private fun session(id: Long, date: LocalDate, min: Int) =
        RecoverySession(id, "Stretching", date.atTime(18, 0).atZone(zone).toInstant().toEpochMilli(), min)

    @Test fun recoveryCountsOnlyTheLastSevenDays() {
        val r = RecoveryRules.recentDays(
            listOf(session(1, today, 10), session(2, today, 5), session(3, today.minusDays(6), 20), session(4, today.minusDays(7), 99), session(5, today.plusDays(1), 99)),
            today, zone,
        )
        assertEquals(35, r.totalMin)
        assertEquals(3, r.sessions)
        assertEquals(7, r.days.size)
        assertEquals(20, r.days.first().second)
        assertEquals(today to 15, r.days.last())
    }

    @Test fun painTrendKeepsTheLastEntryOfEachDay() {
        fun log(id: Long, date: String, pain: Int, time: Long) = PainLog(id, 1L, date, pain, "", time)
        val t = PainTrend.recent(listOf(log(1, "2026-12-29", 4, 1), log(2, "2026-12-29", 2, 2), log(3, "2026-12-28", 5, 1)), 5)
        assertEquals(listOf(today.minusDays(2) to 5, today.minusDays(1) to 2), t)
        assertEquals(listOf(today.minusDays(1) to 2), PainTrend.recent(listOf(log(1, "2026-12-29", 2, 1), log(3, "2026-12-28", 5, 1)), 1))
    }

    @Test fun goalDeltaReadsNaturally() {
        assertEquals("48 minuti sotto il tuo obiettivo di 8 ore", SleepText.goalDelta(432, 480))
        assertEquals("1h 30m sopra il tuo obiettivo di 7h 30m", SleepText.goalDelta(540, 450))
        assertEquals("Hai raggiunto il tuo obiettivo di 8 ore", SleepText.goalDelta(480, 480))
        assertEquals("1 minuto sotto il tuo obiettivo di 8 ore", SleepText.goalDelta(479, 480))
    }
}
