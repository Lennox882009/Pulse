package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalAdjustTest {
    @Test fun restDayKeepsBaseGoals() {
        val g = GoalAdjust.compute(2200, 150, 250, 70, 0, false, true)
        assertEquals(DayGoals(2200, 150, 250, 70, 0, null), g)
    }

    @Test fun disabledOptionKeepsBaseGoals() {
        assertEquals(0, GoalAdjust.compute(2200, 150, 250, 70, 800, true, false).bonusKcal)
    }

    @Test fun workoutAddsSixtyPercentOfBurnedCalories() {
        val g = GoalAdjust.compute(2200, 150, 250, 70, 500, false, true)
        assertEquals(300, g.bonusKcal)
        assertEquals(2500, g.kcal)
        assertTrue(g.carbs > 250 && g.protein > 150 && g.fat > 70)
        assertTrue(g.note!!.contains("500"))
    }

    @Test fun bonusIsCappedAndSmallWorkoutsIgnored() {
        assertEquals(600, GoalAdjust.compute(2200, 150, 250, 70, 3000, false, true).bonusKcal)
        assertNull(GoalAdjust.compute(2200, 150, 250, 70, 100, false, true).note)
    }

    @Test fun strengthDayAddsFifteenGramsOfProtein() {
        val g = GoalAdjust.compute(2200, 150, 250, 70, 0, true, true)
        assertEquals(165, g.protein)
        assertEquals(2260, g.kcal)
    }
}
