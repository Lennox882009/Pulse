package app.pulse

import app.pulse.data.ApiKeyEntry
import app.pulse.data.ModelCatalog
import app.pulse.data.ModelEntry
import app.pulse.data.ModelLimits
import app.pulse.data.RequestClass
import app.pulse.data.Router
import app.pulse.data.Tier
import app.pulse.data.UsageEntry
import app.pulse.data.UsageSnapshot
import app.pulse.data.QuotaClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterTest {
    private val now = 1_800_000_000_000L
    private val f1 = ModelEntry("f1", "F1", ModelLimits(15, 250_000, 500), Tier.FAST)
    private val f2 = ModelEntry("f2", "F2", ModelLimits(15, 250_000, 500), Tier.FAST)
    private val n1 = ModelEntry("n1", "N1", ModelLimits(5, 250_000, 20), Tier.NORMAL)
    private val n2 = ModelEntry("n2", "N2", ModelLimits(5, 250_000, 20), Tier.NORMAL)
    private val p1 = ModelEntry("p1", "P1", ModelLimits(5, 250_000, 20), Tier.PRO)
    private val a = ApiKeyEntry("a", "A")
    private val b = ApiKeyEntry("b", "B")
    private val models = listOf(f1, f2, n1, n2, p1)

    private fun ids(p: List<app.pulse.data.Attempt>) = p.map { it.model.id + it.key.id }

    private fun blocked(vararg e: Pair<String, String>) =
        UsageSnapshot(e.associate { (k, m) -> (k to m) to UsageEntry(blockedUntil = now + 60_000) })

    @Test fun veloceTriesFastThenNormalAndNeverPro() {
        val p = ids(Router.plan(models, listOf(a), UsageSnapshot(), now, Tier.FAST))
        assertEquals(listOf("f1a", "f2a", "n1a", "n2a"), p)
    }

    @Test fun normaleTriesNormalThenFast() {
        val p = ids(Router.plan(models, listOf(a), UsageSnapshot(), now, Tier.NORMAL))
        assertEquals(listOf("n1a", "n2a", "f1a", "f2a"), p)
    }

    @Test fun proFallsBackToNormalThenFast() {
        val p = ids(Router.plan(models, listOf(a), UsageSnapshot(), now, Tier.PRO))
        assertEquals(listOf("p1a", "n1a", "n2a", "f1a", "f2a"), p)
    }

    @Test fun otherKeyOfSameModelBeforeNextModel() {
        val u = blocked("a" to "f1")
        assertEquals(listOf("f1b", "f2a", "f2b"), ids(Router.plan(models, listOf(a, b), u, now, Tier.FAST)).take(3))
    }

    @Test fun prefersKeyWithMoreRequestsLeftAsReference() {
        val day = QuotaClock.day(now)
        val u = UsageSnapshot(mapOf(("a" to "f1") to UsageEntry(perDay = mapOf(day to 400)), ("b" to "f1") to UsageEntry(perDay = mapOf(day to 3))))
        assertEquals("b", Router.plan(models, listOf(a, b), u, now, Tier.FAST).first().key.id)
    }

    @Test fun localCountersNeverExcludeAModel() {
        val day = QuotaClock.day(now)
        val over = UsageSnapshot(mapOf(("a" to "n1") to UsageEntry(perDay = mapOf(day to 9999), recent = List(50) { (now - 1000) to 10 })))
        assertTrue(Router.isAvailable(n1, a, over, now))
        assertEquals("n1", Router.plan(models, listOf(a), over, now, Tier.NORMAL).first().model.id)
    }

    @Test fun realBlockSkipsUntilItExpires() {
        val u = blocked("a" to "n1")
        assertFalse(Router.isAvailable(n1, a, u, now))
        assertTrue(Router.isAvailable(n1, a, u, now + 61_000))
        assertEquals("n2", Router.plan(models, listOf(a), u, now, Tier.NORMAL).first().model.id)
    }

    @Test fun allBlockedGivesEmptyPlanAndRetryTime() {
        val u = UsageSnapshot(models.flatMap { m -> listOf(a, b).map { (it.id to m.id) to UsageEntry(blockedUntil = now + 5_000) } }.toMap())
        assertTrue(Router.plan(models, listOf(a, b), u, now, Tier.PRO).isEmpty())
        assertEquals(now + 5_000, Router.earliestRetry(models, listOf(a, b), u, now))
        assertNull(Router.earliestRetry(models, listOf(a, b), UsageSnapshot(), now))
    }

    @Test fun tiersSurviveJsonAndOldListsAreMigrated() {
        val back = ModelCatalog.fromJson(ModelCatalog.toJson(models))!!
        assertEquals(models.map { it.tier }, back.map { it.tier })
        val old = """[{"id":"gemini-4-hydrogen","label":"H","rpm":5,"tpm":1,"rpd":7},{"id":"mio-modello","label":"Mio","rpm":0,"tpm":0,"rpd":0}]"""
        val migrated = ModelCatalog.fromJson(old)!!
        assertEquals(Tier.PRO, migrated.first { it.id == "gemini-4-hydrogen" }.tier)
        assertEquals(7, migrated.first { it.id == "gemini-4-hydrogen" }.limits.rpd)
        assertTrue(migrated.any { it.id == "gemini-3.5-flash-lite" && it.tier == Tier.FAST })
        assertTrue(migrated.any { it.id == "mio-modello" })
        assertEquals(Tier.FAST, Tier.guess("gemini-9-flash-lite"))
        assertEquals(Tier.PRO, Tier.parse("pro"))
    }

    @Test fun requestClassification() {
        assertTrue(RequestClass.isComplex("Come ho dormito questa settimana?"))
        assertTrue(RequestClass.isComplex("ho mangiato una pizza"))
        assertFalse(RequestClass.isComplex("ok grazie"))
        assertFalse(RequestClass.isComplex("ciao!"))
        assertTrue(RequestClass.isComplex("x".repeat(200)))
    }

    @Test fun resetIsAlwaysInTheFuture() {
        assertTrue(QuotaClock.nextReset(now) in (now + 1)..(now + 25 * 3_600_000L))
    }
}
