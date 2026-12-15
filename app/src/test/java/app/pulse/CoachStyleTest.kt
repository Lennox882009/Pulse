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

    @Test fun promptForbidsGymSlangAndHandlesTime() {
        val p = CoachStyle.promptBlock(100)
        assertTrue(p.contains("TONO"))
        assertTrue(p.contains("spingere ghisa"))   // citato solo come esempio da evitare
        assertTrue(p.contains("Dopo le 21:30"))
        assertTrue(CoachStyle.nudgeText(100, false).second.none { it == '!' })
        assertTrue(!CoachStyle.nudgeText(100, false).second.contains("scarpe"))
    }

    @Test fun nowBlockGivesDateTimePartOfDayAndLateWarning() {
        val noon = CoachStyle.nowBlock(java.time.LocalDateTime.of(2026, 12, 15, 12, 34), 23 * 60 + 30)
        assertTrue(noon.contains("martedì 15 dicembre 2026, ore 12:34 (pomeriggio)"))
        assertTrue(!noon.contains("È tardi"))
        assertTrue(noon.contains("23:30"))
        val night = CoachStyle.nowBlock(java.time.LocalDateTime.of(2026, 12, 16, 0, 5))
        assertTrue(night.contains("ore 00:05 (notte)"))
        assertTrue(night.contains("È tardi"))
        assertTrue(CoachStyle.nowBlock(java.time.LocalDateTime.of(2026, 12, 15, 21, 45)).contains("È tardi"))
        assertTrue(CoachStyle.nowBlock(java.time.LocalDateTime.of(2026, 12, 15, 9, 0)).contains("(mattina)"))
    }

    @Test fun explicitRequestsAreNeverPostponedAtNight() {
        val prompt = CoachStyle.promptBlock(75)
        assertTrue(prompt.contains("lo fai subito, a qualsiasi ora"))
        assertTrue(prompt.contains("non rimandarlo a domani"))
        assertTrue(CoachStyle.nowBlock(java.time.LocalDateTime.of(2026, 12, 15, 23, 0)).contains("lo fai comunque subito"))
    }
}
