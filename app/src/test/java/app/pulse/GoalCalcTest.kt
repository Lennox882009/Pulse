package app.pulse

import app.pulse.data.GoalCalc
import app.pulse.data.SetupInput
import app.pulse.data.WhoCats
import app.pulse.data.WhoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalCalcTest {
    private val man = SetupInput("male", 30, 180, 80f, "maintain", 80f, "normal", "mid", 3, 7.5f)

    @Test fun bmrMifflin() {
        // 10*80 + 6.25*180 - 5*30 + 5 = 1780
        assertEquals(1780.0, GoalCalc.bmr(man), 0.01)
        assertEquals(1780.0 - 166.0, GoalCalc.bmr(man.copy(sex = "female")), 0.01)
    }

    @Test fun maintainEqualsTdee() {
        val r = GoalCalc.compute(man)
        val tdee = 1780 * 1.35 + 3 * 300 / 7.0
        assertTrue(kotlin.math.abs(tdee - r.tdee) <= 1.0)
        assertTrue(kotlin.math.abs(r.kcal - r.tdee) <= 3)
        assertEquals(80f, r.targetKg, 0.01f)
    }

    @Test fun loseHasDeficitAndMoreProtein() {
        val m = GoalCalc.compute(man)
        val l = GoalCalc.compute(man.copy(direction = "lose", targetKg = 74f))
        assertTrue(l.kcal < m.kcal)
        assertTrue(l.protein > m.protein)
        assertEquals(160, l.protein)
        assertTrue(l.notes.any { it.contains("settimane") })
    }

    @Test fun gainHasSurplus() {
        assertTrue(GoalCalc.compute(man.copy(direction = "gain", targetKg = 84f)).kcal > GoalCalc.compute(man).kcal)
    }

    @Test fun neverBelowSafetyFloor() {
        val small = SetupInput("female", 50, 150, 48f, "lose", 44f, "fast", "low", 0, 8f)
        val r = GoalCalc.compute(small)
        assertTrue(r.kcal >= 1200)
    }

    @Test fun deficitCapped() {
        val r = GoalCalc.compute(man.copy(direction = "lose", targetKg = 70f, pace = "fast", activity = "low", sessionsPerWeek = 0))
        assertTrue(r.kcal >= (r.tdee * 0.80).toInt() - 5)
    }

    @Test fun macrosAddUp() {
        val r = GoalCalc.compute(man.copy(direction = "lose", targetKg = 74f))
        val kcal = r.protein * 4 + r.carbs * 4 + r.fat * 9
        assertTrue(kotlin.math.abs(kcal - r.kcal) <= 40)
    }

    @Test fun sleepAndWater() {
        assertEquals(8f, GoalCalc.sleepTarget(6f), 0f)
        assertEquals(7.5f, GoalCalc.sleepTarget(7.4f), 0f)
        assertEquals(9f, GoalCalc.sleepTarget(10f), 0f)
        assertEquals(2800, GoalCalc.compute(man).waterMl)
    }

    @Test fun whoRoundTripAndResolve() {
        val items = listOf(WhoItem(1, "sport", "Basket, 3 allenamenti a settimana"), WhoItem(2, "impegni", "Lavoro lun-ven 9-18"))
        assertEquals(items, WhoCats.fromJson(WhoCats.toJson(items)))
        assertEquals("quando", WhoCats.resolve("Quando"))
        assertEquals("mezzi", WhoCats.resolve("a disposizione"))
        assertEquals(null, WhoCats.resolve("boh"))
        assertEquals(listOf("a", "b", "c"), WhoCats.split("a; b\nc; "))
        assertTrue(WhoCats.promptBlock(items).contains("[id 1] Basket"))
    }
}
