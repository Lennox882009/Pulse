package app.pulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyTest {
    private val sample = """
        {"id":"w1","title":"Push","description":"ok","start_time":"2026-12-05T17:00:00+00:00","end_time":"2026-12-05T18:00:00+00:00",
         "updated_at":"2026-12-05T18:05:00+00:00","created_at":"2026-12-05T18:05:00+00:00",
         "exercises":[{"index":0,"title":"Panca piana","notes":"","exercise_template_id":"t1","supersets_id":null,
           "sets":[{"index":0,"type":"warmup","weight_kg":40,"reps":10,"distance_meters":null,"duration_seconds":null,"rpe":null},
                   {"index":1,"type":"normal","weight_kg":80,"reps":8,"distance_meters":null,"duration_seconds":null,"rpe":8.5},
                   {"index":2,"type":"normal","weight_kg":80,"reps":6,"distance_meters":null,"duration_seconds":null,"rpe":null}]}]}
    """.trimIndent()

    @Test fun parsesWorkoutAndComputesVolumeWithoutWarmups() {
        val w = Hevy.parseWorkout(JSONObject(sample))!!
        assertEquals("Push", w.title)
        assertEquals(3_600_000L, w.endMs - w.startMs)
        assertEquals(80.0 * 8 + 80.0 * 6, w.volumeKg, 0.001)
        assertEquals(2, w.workingSets)
        assertEquals(14, w.reps)
    }

    @Test fun estimatedOneRepMaxUsesEpley() {
        val s = Hevy.parseSet(JSONObject("""{"index":0,"type":"normal","weight_kg":100,"reps":5}"""))
        assertEquals(100 * (1 + 5 / 30.0), s.e1rm!!, 0.001)
        assertNull(Hevy.parseSet(JSONObject("""{"index":0,"type":"warmup","weight_kg":100,"reps":5}""")).e1rm)
        assertNull(Hevy.parseSet(JSONObject("""{"index":0,"type":"normal","weight_kg":100,"reps":30}""")).e1rm)
    }

    @Test fun rejectsBrokenWorkouts() {
        assertNull(Hevy.parseWorkout(JSONObject("""{"id":"x","start_time":"2026-12-05T17:00:00+00:00","end_time":"2026-12-05T16:00:00+00:00"}""")))
        assertNull(Hevy.parseWorkout(JSONObject("""{"title":"no id"}""")))
    }

    @Test fun parsesTemplateAndNamesMuscles() {
        val t = Hevy.parseTemplate(JSONObject("""{"id":"t1","title":"Panca","type":"weight_reps","primary_muscle_group":"chest","secondary_muscle_groups":["triceps","shoulders"],"equipment":"barbell"}"""))!!
        assertEquals(listOf("triceps", "shoulders"), t.secondary)
        assertEquals("Petto", Hevy.muscleName(t.primary))
        assertEquals("Upper arm", Hevy.muscleName("upper_arm"))
    }

    @Test fun describesSets() {
        assertEquals("80 kg × 8", Hevy.describe(HevySet(0, "normal", 80.0, 8, null, null, null)))
        assertEquals("12 rip.", Hevy.describe(HevySet(0, "normal", null, 12, null, null, null)))
        assertEquals("30 s", Hevy.describe(HevySet(0, "normal", null, null, null, 30, null)))
        assertEquals("82.5 kg × 5", Hevy.describe(HevySet(0, "normal", 82.5, 5, null, null, null)))
    }

    @Test fun overlapIsRelativeToTheShorterSession() {
        assertEquals(1.0, HevyRepository.overlap(0, 100, 10, 60), 0.001)
        assertEquals(0.0, HevyRepository.overlap(0, 100, 200, 300), 0.001)
        assertTrue(HevyRepository.overlap(0, 100, 50, 150) in 0.49..0.51)
        assertNotNull(HevyRepository.entryId("a"))
    }
}
