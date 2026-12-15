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

class CoachActionsFormulaV2Test {
    @Test
    fun feedbackAnswerAndCalibrationActionsAreParsedWithOnlyKnownFields() {
        val (text, actions) = CoachActions.parse(
            "Ok. [[FEEDBACK_RISPOSTA {\"id\":\"fb-doms:x\",\"voto\":0,\"nota\":\"bene\",\"chiave\":\"segreta\"}]] " +
                "[[CALIBRAZIONE_CATEGORIE {\"attiva\":\"si\"}]] [[CALIBRAZIONE_AZZERA {\"categoria\":\"PESI\"}]]",
        )
        assertEquals("Ok.", text.trim().replace(Regex("\\s+"), " ").trim())
        assertEquals(listOf("FEEDBACK_RISPOSTA", "CALIBRAZIONE_CATEGORIE", "CALIBRAZIONE_AZZERA"), actions.map { it.tag })
        assertEquals(setOf("id", "voto", "nota"), actions[0].fields.keys)
        assertEquals("0", actions[0].fields["voto"])
    }

    @Test
    fun resetIsMarkedDestructiveAndNeedsAField() {
        assertEquals(true, CoachActions.specs.getValue("CALIBRAZIONE_AZZERA").destructive)
        val (_, actions) = CoachActions.parse("[[CALIBRAZIONE_AZZERA {\"x\":1}]]")
        assertEquals(0, actions.size)
    }

    @Test
    fun noNewActionAppliesWithoutConfirmation() {
        listOf("FEEDBACK_RISPOSTA", "CALIBRAZIONE_CATEGORIE", "CALIBRAZIONE_AZZERA", "FEEDBACK_SALTA").forEach {
            assertEquals(it, false, CoachActions.specs.getValue(it).auto)
        }
    }
}
