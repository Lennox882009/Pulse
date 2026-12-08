package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthWriterTest {
    @Test fun knownSportsMapToTheirType() {
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL, HealthWriter.typeFor("basket"))
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, HealthWriter.typeFor("Corsa leggera"))
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, HealthWriter.typeFor("palestra"))
    }

    @Test fun unknownOrEmptySportIsGenericWorkout() {
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, HealthWriter.typeFor(null))
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, HealthWriter.typeFor("  "))
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, HealthWriter.typeFor("curling"))
    }

    @Test fun everyWriteKindHasItsOwnPermission() {
        val perms = HcKind.entries.map { HealthWriter.permissionFor(it) }.toSet()
        assertEquals(HcKind.entries.size, perms.size)
        assertEquals(HealthWriter.writePermissions, perms)
    }
}
