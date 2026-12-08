package app.pulse.data

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSlotTest {
    private val today = LocalDate.of(2026, 12, 8)

    @Test fun parsesTagAndStripsIt() {
        val r = WorkoutSlot.findRequest("Controllo. [[LEGGI_FASCIA {\"data\":\"2026-12-05\",\"da\":\"18:30\",\"a\":\"20:00\"}]]", today)!!
        assertEquals(LocalDateTime.of(2026, 12, 5, 18, 30), r.start)
        assertEquals(LocalDateTime.of(2026, 12, 5, 20, 0), r.end)
        assertEquals("Controllo.", r.cleaned)
    }

    @Test fun missingDateMeansToday() {
        assertEquals(today.atTime(10, 0), WorkoutSlot.parse(null, "10:00", "11:00", today)!!.first)
    }

    @Test fun crossingMidnightEndsNextDay() {
        assertEquals(today.plusDays(1).atTime(0, 30), WorkoutSlot.parse(null, "23:00", "00:30", today)!!.second)
    }

    @Test fun rejectsBadOrTooLongSlots() {
        assertNull(WorkoutSlot.parse(null, "xx", "11:00", today))
        assertNull(WorkoutSlot.parse(null, "08:00", "20:00", today))
        assertNull(WorkoutSlot.findRequest("niente", today))
    }

    @Test fun formatMentionsOverlapAndMissingHeartRate() {
        val req = SlotRequest(today.atTime(18, 0), today.atTime(19, 0), "")
        assertTrue(WorkoutSlot.format(req, SlotStats(null, null, 0, null, null, null), listOf("\"Basket\"")).contains("già"))
        assertNotNull(WorkoutSlot.format(req, SlotStats(130, 170, 50, 400, intArrayOf(1, 2, 3, 4, 5), 9.0), emptyList()).takeIf { "130" in it })
    }
}
