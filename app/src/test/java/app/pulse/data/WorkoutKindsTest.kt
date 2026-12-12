package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WorkoutKindsTest {
    private val z = ZoneId.of("UTC")
    private val gym = WorkoutKind("Palestra", "Palestra", listOf("pesi"), null)
    private val dr2 = WorkoutKind("Dr2", "Basket", listOf("dr2", "serie d"), null)
    private val u17 = WorkoutKind("U17", "Basket", listOf("u17"), null)
    private val kinds = listOf(gym, dr2, u17)
    // martedì 2026-12-08 18:30 UTC
    private fun w(title: String, iso: String = "2026-12-08T18:30:00Z", id: String = iso) =
        WorkoutItem(title, Instant.parse(iso), Instant.parse(iso).plusSeconds(3600), null, null, 5.0, null, id = id)

    @Test fun titleWithWordPicksKind() {
        assertEquals(dr2, WorkoutKinds.infer(w("Basket Dr2"), kinds, emptyList(), emptyMap(), z))
        assertEquals(u17, WorkoutKinds.infer(w("Allenamento U17"), kinds, emptyList(), emptyMap(), z))
    }

    @Test fun singleKindSportMatchesBySportWord() {
        assertEquals(gym, WorkoutKinds.infer(w("Palestra"), kinds, emptyList(), emptyMap(), z))
    }

    @Test fun ambiguousBasketIsUnknownUntilLearned() {
        assertNull(WorkoutKinds.infer(w("Basket"), kinds, emptyList(), emptyMap(), z))
        val rules = WorkoutKinds.learnRule(emptyList(), w("Basket"), dr2, z)
        // stesso giorno e ora → Dr2; un'ora vicina vale ancora; un altro giorno no
        assertEquals(dr2, WorkoutKinds.infer(w("Basket", "2026-12-15T19:00:00Z"), kinds, rules, emptyMap(), z))
        assertNull(WorkoutKinds.infer(w("Basket", "2026-12-16T18:30:00Z"), kinds, rules, emptyMap(), z))
    }

    @Test fun assignmentWinsAndNoneStaysUntyped() {
        val x = w("Basket Dr2")
        assertEquals(u17, WorkoutKinds.infer(x, kinds, emptyList(), mapOf(x.id to "U17"), z))
        assertNull(WorkoutKinds.infer(x, kinds, emptyList(), mapOf(x.id to WorkoutKinds.NONE), z))
    }

    @Test fun hevyIsGymByDefault() {
        assertEquals(gym, WorkoutKinds.infer(w("Push day", id = "hevy-1"), kinds, emptyList(), emptyMap(), z))
    }

    @Test fun learnsTitleOnlyWhenSportHasOneKind() {
        assertEquals("gambe e core", WorkoutKinds.wordToLearn("Gambe e core", gym, kinds))
        assertNull(WorkoutKinds.wordToLearn("Basket", dr2, kinds))
        assertNull(WorkoutKinds.wordToLearn("Allenamento", gym, kinds))
    }

    @Test fun labelAndJsonRoundTrip() {
        assertEquals("Basket · Dr2", dr2.label)
        assertEquals("Palestra", gym.label)
        assertEquals(kinds, WorkoutKinds.kindsFromJson(WorkoutKinds.kindsToJson(kinds)))
        val r = listOf(KindRule("Dr2", 2, 18))
        assertEquals(r, WorkoutKinds.rulesFromJson(WorkoutKinds.rulesToJson(r)))
        assertEquals(mapOf("a" to "Dr2"), WorkoutKinds.assignFromJson(WorkoutKinds.assignToJson(mapOf("a" to "Dr2"))))
    }
}
