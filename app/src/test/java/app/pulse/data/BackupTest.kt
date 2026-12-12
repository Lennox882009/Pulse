package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    @Test fun prefsRoundTripKeepsTypes() {
        val all = mapOf("a" to true, "b" to 3, "c" to 5_000_000_000L, "d" to 1.5f, "e" to "ciao", "f" to setOf("x", "y"))
        val back = Backup.decodePrefs(Backup.encodePrefs(all))
        assertEquals(all, back)
        assertEquals(Int::class.javaObjectType, back["b"]!!.javaClass)
        assertEquals(Long::class.javaObjectType, back["c"]!!.javaClass)
    }

    @Test fun manifestChecks() {
        assertNull(Backup.check(Backup.manifest(9, 1L, "1.0"), 9))
        assertNull(Backup.check(Backup.manifest(7, 1L, "1.0"), 9))
        assertNotNull(Backup.check(Backup.manifest(10, 1L, "1.0"), 9))
        assertNotNull(Backup.check(null, 9))
        assertNotNull(Backup.check(org.json.JSONObject("""{"app":"Altro","format":1,"dbVersion":1}"""), 9))
    }

    @Test fun backupVersionFollowsDatabaseVersion() {
        val src = java.io.File("src/main/java/app/pulse/data/NutritionStore.kt").readText()
        val v = Regex("""version\s*=\s*(\d+),\s*exportSchema""").find(src)!!.groupValues[1].toInt()
        assertEquals("Backup.DB_VERSION va allineata alla versione del database", v, Backup.DB_VERSION)
    }
}
