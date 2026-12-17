package app.pulse.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthMonitorTest {
    private val today = LocalDate.of(2026, 12, 16)

    private fun point(back: Int, hrv: Double? = null, rhr: Double? = null, asleep: Int? = null, resp: Double? = null) = DailyPoint(
        date = today.minusDays(back.toLong()), recovery = null, strain = 0.0, sleepScore = null, asleepMin = asleep,
        hrv = hrv, rhr = rhr, steps = 0, respiratoryRate = resp,
    )

    private fun hrvDays(n: Int) = (1..n).map { point(it, hrv = 60.0 + (if (it % 2 == 0) 2.0 else -2.0)) }

    @Test fun noValueMeansNoData() {
        val s = HealthMonitor.state(MonitorTile.SPO2, null, today, emptyList())
        assertEquals("Nessun dato", s.word)
        assertNull(s.position)
        assertEquals(MonitorTone.NONE, s.tone)
    }

    @Test fun fewDaysMeansBuilding() {
        val s = HealthMonitor.state(MonitorTile.HRV, 50.0, today, hrvDays(5))
        assertEquals("In costruzione", s.word)
        assertNull(s.position)
    }

    @Test fun valueNearMedianIsNormal() {
        val s = HealthMonitor.state(MonitorTile.HRV, 60.5, today, hrvDays(20))
        assertEquals("Normale", s.word)
        assertEquals(MonitorTone.GOOD, s.tone)
        assertNotNull(s.position)
        assertTrue(s.position!! in 0.4f..0.6f)
    }

    @Test fun lowHrvIsWarn() {
        val s = HealthMonitor.state(MonitorTile.HRV, 40.0, today, hrvDays(20))
        assertEquals("Più ridotta", s.word)
        assertEquals(MonitorTone.WARN, s.tone)
        assertTrue(s.position!! < 0.2f)
    }

    @Test fun highHrvIsNeutralNotWarn() {
        val s = HealthMonitor.state(MonitorTile.HRV, 85.0, today, hrvDays(20))
        assertEquals("Più elevata", s.word)
        assertEquals(MonitorTone.NEUTRAL, s.tone)
        assertTrue(s.position!! > 0.8f)
    }

    @Test fun highRestingHrIsWarn() {
        val days = (1..20).map { point(it, rhr = 55.0 + (if (it % 2 == 0) 1.0 else -1.0)) }
        val s = HealthMonitor.state(MonitorTile.RHR, 70.0, today, days)
        assertEquals("Più elevata", s.word)
        assertEquals(MonitorTone.WARN, s.tone)
    }

    @Test fun todayAndFutureDaysDoNotEnterBaseline() {
        val days = hrvDays(20) + point(0, hrv = 500.0) + point(-1, hrv = 500.0)
        assertEquals("Normale", HealthMonitor.state(MonitorTile.HRV, 60.5, today, days).word)
    }

    @Test fun sleepFormatsHoursAndMinutes() {
        assertEquals("7 h 6 min", MonitorTile.SLEEP.format(426.0))
        assertEquals("+0.3", MonitorTile.TEMP.format(0.3).replace(',', '.'))
    }

    @Test fun parseAndFormatKeepOrder() {
        assertEquals(HealthMonitor.DEFAULT_ORDER, HealthMonitor.parse(""))
        assertTrue(HealthMonitor.parse("nessuno").isEmpty())
        val order = listOf(MonitorTile.SLEEP, MonitorTile.HRV)
        assertEquals(order, HealthMonitor.parse(HealthMonitor.format(order)))
        assertEquals("nessuno", HealthMonitor.format(emptyList()))
    }

    @Test fun coachTextUnderstandsLabelsAndSpecials() {
        assertEquals(listOf(MonitorTile.HRV, MonitorTile.RHR, MonitorTile.SLEEP), HealthMonitor.fromCoach("HRV, FC a riposo, sonno"))
        assertEquals(HealthMonitor.DEFAULT_ORDER, HealthMonitor.fromCoach("tutti"))
        assertEquals(emptyList<MonitorTile>(), HealthMonitor.fromCoach("Nessuno"))
        assertNull(HealthMonitor.fromCoach("banane"))
    }
}
