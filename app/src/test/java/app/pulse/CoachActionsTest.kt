package app.pulse

import app.pulse.data.CoachActions
import org.junit.Assert.assertEquals
import org.junit.Test

class CoachActionsTest {
    @Test
    fun extractsMealAndStripsTag() {
        val (text, meals) = CoachActions.parse(
            "Ecco una stima.\n[[PASTO {\"nome\":\"Pasta al pomodoro\",\"kcal\":420,\"proteine\":14,\"carboidrati\":86,\"grassi\":5}]]",
        )
        assertEquals("Ecco una stima.", text)
        assertEquals(1, meals.size)
        assertEquals("Pasta al pomodoro", meals[0].name)
        assertEquals(420, meals[0].kcal)
        assertEquals(86, meals[0].carbs)
    }

    @Test
    fun ignoresMalformedBlock() {
        val (text, meals) = CoachActions.parse("Ok [[PASTO {rotto]] fine")
        assertEquals(0, meals.size)
        assertEquals("Ok [[PASTO {rotto]] fine", text)
    }

    @Test
    fun keepsMultipleMeals() {
        val (_, meals) = CoachActions.parse(
            "[[PASTO {\"nome\":\"A\",\"kcal\":100}]] e [[PASTO {\"nome\":\"B\",\"kcal\":200}]]",
        )
        assertEquals(listOf("A", "B"), meals.map { it.name })
    }
}
