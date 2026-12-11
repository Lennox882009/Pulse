package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayAdviceTest {
    private val now = 1_800_000_000_000L
    private fun report(vararg loads: MuscleLoad) = MuscleRecovery.compute(loads.toList(), now, null)
    private val h = 3_600_000L

    @Test fun nothingWithoutRecoveryOrAfterTraining() {
        assertNull(TodayAdvice.compute(null, 420, null, false))
        assertNull(TodayAdvice.compute(80, 420, null, true))
    }

    @Test fun lowRecoveryAsksForRest() {
        val a = TodayAdvice.compute(20, 420, null, false)!!
        assertEquals("Oggi vai piano", a.title)
        assertTrue(a.text.contains("riposo"))
    }

    @Test fun highRecoveryListsReadyMuscles() {
        val r = report(MuscleLoad(now - 100 * h, now - 99 * h, "Petto", mapOf("chest" to 4.0)))
        val a = TodayAdvice.compute(85, 450, r, false)!!
        assertEquals("Giornata giusta per spingere", a.title)
        assertTrue(a.text.contains("Muscoli pronti"))
    }

    @Test fun tiredMusclesAreSkippedAndShortSleepIsMentioned() {
        val r = report(MuscleLoad(now - 2 * h, now - h, "Gambe", MuscleRecovery.groups.getValue("Gambe").associateWith { 8.0 }))
        val a = TodayAdvice.compute(55, 300, r, false)!!
        assertTrue(a.text.contains("Muscoli pronti"))
        assertTrue(!a.text.contains("quadricipiti"))
        assertTrue(a.text.contains("dormito poco"))
    }
}
