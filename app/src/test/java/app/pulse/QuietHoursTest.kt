package app.pulse

import app.pulse.data.QuietHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    @Test fun overnightWindow() {
        val s = 23 * 60
        val e = 7 * 60
        assertTrue(QuietHours.isQuiet(23 * 60 + 30, s, e))
        assertTrue(QuietHours.isQuiet(3 * 60, s, e))
        assertFalse(QuietHours.isQuiet(7 * 60, s, e))
        assertFalse(QuietHours.isQuiet(12 * 60, s, e))
    }

    @Test fun sameDayWindowAndEmpty() {
        assertTrue(QuietHours.isQuiet(13 * 60, 12 * 60, 14 * 60))
        assertFalse(QuietHours.isQuiet(15 * 60, 12 * 60, 14 * 60))
        assertFalse(QuietHours.isQuiet(5, 600, 600))
    }

    @Test fun parseAndFormat() {
        assertEquals(8 * 60 + 5, QuietHours.parse("8:05"))
        assertEquals(23 * 60, QuietHours.parse("23.00"))
        assertNull(QuietHours.parse("24:00"))
        assertNull(QuietHours.parse("abc"))
        assertEquals("07:05", QuietHours.format(7 * 60 + 5))
    }
}
