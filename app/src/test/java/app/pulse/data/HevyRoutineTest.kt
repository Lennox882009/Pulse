package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyRoutineTest {
    private fun t(id: String, title: String, type: String = "weight_reps") = HevyTemplate(id, title, type, "chest", emptyList(), "barbell")
    private val catalog = listOf(t("1", "Bench Press (Barbell)"), t("2", "Squat (Barbell)"), t("3", "Squat"), t("4", "Plank", "duration"), t("5", "Pull Up", "bodyweight_reps"))

    @Test fun parsesLinesWithAndWithoutWeight() {
        val p = HevyRoutine.parse("Panca piana 4x8 @ 60 kg; Croci ai cavi 3×12\nStacco 5x5 82,5kg; roba senza numeri")
        assertEquals(3, p.size)
        assertEquals(PlannedExercise("Panca piana", 4, 8, 60.0), p[0])
        assertEquals(PlannedExercise("Croci ai cavi", 3, 12, null), p[1])
        assertEquals(82.5, p[2].kg!!, 0.001)
    }

    @Test fun rejectsAbsurdSetsAndReps() {
        assertTrue(HevyRoutine.parse("Squat 50x8; Squat 3x500").isEmpty())
    }

    @Test fun matchesExactThenByWordsAndSkipsDurationExercises() {
        assertEquals("3", HevyRoutine.match("squat", catalog)!!.id)
        assertEquals("1", HevyRoutine.match("bench press", catalog)!!.id)
        assertEquals("5", HevyRoutine.match("pull-up", catalog)!!.id)
        assertNull(HevyRoutine.match("plank", catalog))
        assertNull(HevyRoutine.match("stacco", catalog))
    }

    @Test fun bodyHasTheRoutineWrapperAndOneSetEntryPerSet() {
        val b = HevyRoutine.body("Push", "", listOf(PlannedExercise("Bench", 3, 8, 60.0) to catalog[0], PlannedExercise("Pull up", 2, 6, 10.0) to catalog[4]))
        val r = b.getJSONObject("routine")
        assertEquals("Push", r.getString("title"))
        val ex = r.getJSONArray("exercises")
        assertEquals(2, ex.length())
        val sets = ex.getJSONObject(0).getJSONArray("sets")
        assertEquals(3, sets.length())
        assertEquals(60.0, sets.getJSONObject(0).getDouble("weight_kg"), 0.001)
        assertEquals("1", ex.getJSONObject(0).getString("exercise_template_id"))
        assertTrue(ex.getJSONObject(0).isNull("superset_id"))
    }

    @Test fun catalogListsExactNamesByMuscleAndSkipsDuration() {
        val c = listOf(
            HevyTemplate("1", "Lateral Raise (Dumbbell)", "weight_reps", "shoulders", emptyList(), "dumbbell"),
            HevyTemplate("2", "Bench Press (Barbell)", "weight_reps", "chest", emptyList(), "barbell"),
            HevyTemplate("3", "Plank", "duration", "abdominals", emptyList(), "none"),
        )
        val text = HevyRoutine.catalog(c) { it.uppercase() }
        assertTrue(text.contains("CHEST: Bench Press (Barbell)"))
        assertTrue(text.contains("SHOULDERS: Lateral Raise (Dumbbell)"))
        assertTrue(!text.contains("Plank"))
    }

    @Test fun suggestsTheClosestNames() {
        val c = listOf(t("1", "Seated Lateral Raise (Dumbbell)"), t("2", "Lateral Raise (Cable)"), t("3", "Bench Press (Barbell)"))
        val s = HevyRoutine.suggest("Lateral Raise Dumbbell", c)
        assertEquals("Seated Lateral Raise (Dumbbell)", s.first())
        assertTrue("Bench Press (Barbell)" !in s)
        assertTrue(HevyRoutine.suggest("Pallof Press", c).isEmpty())
    }
}
