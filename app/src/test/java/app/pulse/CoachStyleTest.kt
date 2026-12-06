package app.pulse

import app.pulse.data.CoachStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachStyleTest {
    @Test fun namesFollowNearestStop() {
        assertEquals("Dolce", CoachStyle.name(0))
        assertEquals("Gentile", CoachStyle.name(30))
        assertEquals("Equilibrato", CoachStyle.name(50))
        assertEquals("Duro", CoachStyle.name(70))
        assertEquals("Spietato", CoachStyle.name(100))
        assertEquals("Spietato", CoachStyle.name(500))
        assertEquals("Dolce", CoachStyle.name(-5))
    }

    @Test fun promptAlwaysKeepsSafetyLimit() {
        for (v in listOf(0, 25, 50, 75, 100)) {
            val p = CoachStyle.promptBlock(v)
            assertTrue(p.contains("dolore"))
            assertTrue(p.contains("STILE"))
        }
        assertTrue(CoachStyle.promptBlock(100).contains("anche con Recupero basso"))
        assertTrue(CoachStyle.promptBlock(0).contains("consiglia riposo"))
    }

    @Test fun nudgeTextDiffersByLevel() {
        assertTrue(CoachStyle.nudgeText(100, false).first != CoachStyle.nudgeText(70, false).first)
        assertTrue(CoachStyle.nudgeText(70, true).first != CoachStyle.nudgeText(70, false).first)
    }
}
