package app.pulse.data

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyStatsTest {
    private val utc = ZoneOffset.UTC
    private fun ms(d: String) = LocalDate.parse(d).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun w(id: String, date: String, vararg ex: HevyExercise) = HevyWorkout(id, "T", "", ms(date), ms(date) + 3_600_000, ms(date), ex.toList())
    private fun e(tpl: String, vararg sets: Pair<Double, Int>) =
        HevyExercise(0, "Panca", "", tpl, null, sets.mapIndexed { i, (kg, r) -> HevySet(i, "normal", kg, r, null, null, null) })

    @Test fun historiesGroupByExerciseAndOrderByRecency() {
        val h = HevyStats.histories(listOf(w("a", "2026-12-01", e("t1", 80.0 to 5), e("t2", 20.0 to 10)), w("b", "2026-12-08", e("t1", 85.0 to 5))), utc)
        assertEquals(listOf("t1", "t2").sorted(), h.map { it.key }.sorted())
        assertEquals("t1", h.first().key)
        val t1 = h.first()
        assertEquals(2, t1.sessions.size)
        assertEquals(85.0, t1.heaviest!!.value, 0.001)
        assertEquals(LocalDate.parse("2026-12-08"), t1.bestE1rm!!.date)
    }

    @Test fun recordsDetectOnlyImprovements() {
        val a = w("a", "2026-12-01", e("t1", 80.0 to 5))
        val b = w("b", "2026-12-08", e("t1", 85.0 to 5))
        val c = w("c", "2026-12-15", e("t1", 80.0 to 5))
        val all = listOf(a, b, c)
        assertFalse("t1" in HevyStats.recordsIn(a, all))
        assertTrue("t1" in HevyStats.recordsIn(b, all))
        assertFalse("t1" in HevyStats.recordsIn(c, all))
    }

    @Test fun muscleSetsCountSecondaryAsHalfAndRespectRange() {
        val tpl = mapOf("t1" to HevyTemplate("t1", "Panca", "weight_reps", "chest", listOf("triceps"), "barbell"))
        val ws = listOf(w("a", "2026-12-01", e("t1", 80.0 to 5, 80.0 to 5)), w("b", "2026-11-01", e("t1", 80.0 to 5)))
        val m = HevyStats.muscleSets(ws, tpl, LocalDate.parse("2026-11-25"), LocalDate.parse("2026-12-10"), utc)
        assertEquals(2.0, m["chest"]!!, 0.001)
        assertEquals(1.0, m["triceps"]!!, 0.001)
    }
}
