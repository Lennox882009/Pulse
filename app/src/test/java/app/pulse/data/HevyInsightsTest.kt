package app.pulse.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyInsightsTest {
    private val today = LocalDate.of(2026, 12, 10)
    private fun ms(back: Int) = today.minusDays(back.toLong()).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun w(back: Int, kg: Double, tpl: String = "t1") = HevyWorkout(
        "w$back", "Push", "", ms(back), ms(back) + 3_600_000, ms(back),
        listOf(HevyExercise(0, "Panca", "", tpl, null, listOf(HevySet(0, "normal", kg, 10, null, null, null)))),
    )
    private fun input(hevy: List<HevyWorkout>, tpl: Map<String, HevyTemplate> = emptyMap()) =
        InsightInput(today, emptyList(), emptyList(), hevy = hevy, templates = tpl)

    @Test fun weekShowsVolumeComparedWithPreviousWeek() {
        val r = Insights.compute(input(listOf(w(1, 100.0), w(8, 50.0))))
        val line = r.week.first { it.label == "Volume pesi" }
        assertNotNull(line.delta)
    }

    @Test fun bigVolumeJumpRaisesAlert() {
        val ws = listOf(w(1, 300.0), w(9, 100.0), w(16, 100.0), w(23, 100.0))
        assertTrue(Insights.compute(input(ws)).alerts.any { it.id == "hevy-load" })
        assertTrue(Insights.compute(input(listOf(w(1, 105.0), w(9, 100.0), w(16, 100.0), w(23, 100.0)))).alerts.none { it.id == "hevy-load" })
    }

    @Test fun newRecordIsCelebrated() {
        val ws = listOf(w(20, 80.0), w(10, 80.0), w(2, 90.0))
        assertTrue(Insights.compute(input(ws)).insights.any { it.id == "hevy-pr" && it.mood == Mood.GOOD })
    }

    @Test fun neglectedMuscleIsReported() {
        val tpl = mapOf(
            "legs" to HevyTemplate("legs", "Squat", "weight_reps", "quadriceps", emptyList(), "barbell"),
            "chest" to HevyTemplate("chest", "Panca", "weight_reps", "chest", emptyList(), "barbell"),
        )
        fun many(back: Int, t: String) = HevyWorkout("x$back$t", "T", "", ms(back), ms(back) + 3_600_000, ms(back),
            listOf(HevyExercise(0, t, "", t, null, (0 until 5).map { HevySet(it, "normal", 60.0, 8, null, null, null) })))
        val r = Insights.compute(input(listOf(many(30, "legs"), many(5, "chest")), tpl))
        val ins = r.insights.first { it.id == "hevy-skipped" }
        assertTrue(ins.text.contains("Quadricipiti"))
    }

    @Test fun noHevyDataAddsNothing() {
        val r = Insights.compute(input(emptyList()))
        assertTrue(r.week.none { it.label == "Volume pesi" } && r.insights.none { it.id.startsWith("hevy") })
    }
}
