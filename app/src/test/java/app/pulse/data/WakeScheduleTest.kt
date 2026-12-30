package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WakeScheduleTest {
    private val thu = LocalDate.of(2026, 12, 31)
    private val every = WakeSchedule(List(7) { 420 })

    @Test fun neverProgrammedUsesTheSetupTimeEveryDay() {
        val s = WakeSchedule.decode(null, null, 405)
        assertEquals(405, s.wakeFor(thu))
        assertEquals("ogni giorno 06:45", s.summary())
    }

    @Test fun encodingSurvivesARoundTrip() {
        val s = WakeSchedule(listOf(420, 420, 420, 420, 420, null, 540)).withOverride(thu, null)
        assertEquals(s, WakeSchedule.decode(s.encodeWeek(), s.encodeOverride(), 0))
        assertEquals("lun–ven 07:00 · dom 09:00", s.summary())
        assertEquals("nessun giorno programmato", WakeSchedule(List(7) { null }).summary())
    }

    @Test fun overrideOnlyCountsOnItsDay() {
        val s = every.withOverride(thu, 360)
        assertEquals(360, s.wakeFor(thu))
        assertEquals(420, s.wakeFor(thu.plusDays(1)))
        assertNull(every.withOverride(thu, null).wakeFor(thu))
        assertEquals(every, s.withOverride(thu, 420))
    }

    @Test fun afterMidnightTheNextMorningIsStillToday() {
        assertEquals(thu, WakeSchedule.nextWakeDate(LocalDateTime.of(2026, 12, 31, 1, 30)))
        assertEquals(thu, WakeSchedule.nextWakeDate(LocalDateTime.of(2026, 12, 30, 22, 0)))
    }

    @Test fun wordsFromTheCoach() {
        assertEquals(390, every.apply("domani", "06:30", thu)!!.wakeFor(thu))
        assertNull(every.apply("domani", "salta", thu)!!.wakeFor(thu))
        assertEquals(every, every.apply("domani", "salta", thu)!!.apply("domani", "normale", thu))
        assertEquals(listOf(420, 420, 420, 420, 420, 540, 540), every.apply("weekend", "9:00", thu)!!.week)
        assertEquals(listOf(null, null, 420, 420, 420, 420, 420), every.apply("lunedì, martedì", "salta", thu)!!.week)
        assertNull(every.apply("quando capita", "07:00", thu))
        assertNull(every.apply("domani", "presto", thu))
    }

    @Test fun aChosenWakeTimeBeatsTheCalendar() {
        val auto = SleepPlanner.plan(0, 7, 480, usualWakeMin = 420, firstEventMin = 420)
        assertEquals(330, auto.wakeMin)
        val set = SleepPlanner.plan(0, 7, 480, usualWakeMin = 420, firstEventMin = 420, setWakeMin = 660)
        assertEquals(660, set.wakeMin)
        assertEquals("programmata", set.wakeReason)
        assertTrue(set.wakeSet)
    }
}
