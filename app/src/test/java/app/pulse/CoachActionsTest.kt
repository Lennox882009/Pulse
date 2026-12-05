package app.pulse

import app.pulse.data.CoachActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoachActionsTest {
    @Test
    fun extractsMealAndStripsTag() {
        val (text, actions) = CoachActions.parse(
            "Ecco una stima.\n[[PASTO {\"nome\":\"Pasta al pomodoro\",\"kcal\":420,\"proteine\":14,\"carboidrati\":86,\"grassi\":5}]]",
        )
        assertEquals("Ecco una stima.", text)
        assertEquals(1, actions.size)
        assertEquals("PASTO", actions[0].tag)
        assertEquals("Pasta al pomodoro", actions[0].fields["nome"])
        assertEquals("420", actions[0].fields["kcal"])
        assertEquals("86", actions[0].fields["carboidrati"])
    }

    @Test
    fun ignoresMalformedAndUnknownBlocks() {
        val (text, actions) = CoachActions.parse("Ok [[PASTO {rotto]] e [[BOMBA {\"x\":1}]] fine")
        assertEquals(0, actions.size)
        assertEquals("Ok [[PASTO {rotto]] e [[BOMBA {\"x\":1}]] fine", text)
    }

    @Test
    fun keepsMultipleActionsOfDifferentTypes() {
        val (_, actions) = CoachActions.parse(
            "[[ACQUA {\"ml\":500}]] e [[PESO {\"kg\":72.4}]] [[CAFFEINA {\"nome\":\"Espresso\",\"mg\":80}]]",
        )
        assertEquals(listOf("ACQUA", "PESO", "CAFFEINA"), actions.map { it.tag })
        assertEquals("72.4", actions[1].fields["kg"])
    }

    @Test
    fun dropsUnknownFieldsAndEmptyPartialActions() {
        val (_, actions) = CoachActions.parse("[[OBIETTIVI {\"kcal\":2000,\"chiave\":\"segreta\"}]] [[OBIETTIVI {\"chiave\":\"x\"}]]")
        assertEquals(1, actions.size)
        assertEquals(setOf("kcal"), actions[0].fields.keys)
        assertNull(actions[0].fields["chiave"])
    }
}
