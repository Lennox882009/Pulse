package app.pulse

import app.pulse.data.CoachActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionSummaryTest {
    @Test fun mealCardPutsNameOnItsOwnLine() {
        val s = CoachActions.specs.getValue("PASTO").summary(mapOf("nome" to "Latte e panettone", "kcal" to "520", "proteine" to "14", "carboidrati" to "78", "grassi" to "16"))
        val lines = s.split("\n")
        assertEquals("Latte e panettone", lines[0])
        assertEquals("520 kcal · P 14 · C 78 · G 16", lines[1])
    }

    @Test fun mealEditShowsOnlyChangedValuesUnderTheName() {
        val spec = CoachActions.specs.getValue("PASTO_MODIFICA")
        assertEquals("Pizza\n800 kcal", spec.summary(mapOf("nome" to "Pizza", "kcal" to "800")))
        assertEquals("800 kcal", spec.summary(mapOf("kcal" to "800")))
        assertTrue(spec.summary(mapOf("nome" to "Pizza")) == "Pizza")
    }
}
