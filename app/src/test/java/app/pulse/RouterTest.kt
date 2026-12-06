package app.pulse

import app.pulse.data.ApiKeyEntry
import app.pulse.data.ModelEntry
import app.pulse.data.ModelLimits
import app.pulse.data.RequestClass
import app.pulse.data.Router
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
    private val m1 = ModelEntry("m1", "M1", ModelLimits(5, 250_000, 20))
    private val m2 = ModelEntry("m2", "M2", ModelLimits(5, 250_000, 20))
    private val m3 = ModelEntry("m3", "M3", ModelLimits(15, 250_000, 500))
    private val a = ApiKeyEntry("a", "A")
    private val b = ApiKeyEntry("b", "B")
    private val models = listOf(m1, m2, m3)

    private fun used(vararg e: Triple<String, String, Int>): UsageSnapshot {
        val day = QuotaClock.day(now)
        return UsageSnapshot(e.associate { (k, m, n) -> (k to m) to UsageEntry(perDay = mapOf(day to n)) })
    }

    private fun ids(p: List<app.pulse.data.Attempt>) = p.map { it.model.id + it.key.id }

    @Test fun complexGoesToBestSimpleToSecond() {
        val u = UsageSnapshot()
        assertEquals("m1", Router.plan(models, listOf(a, b), u, now, complex = true, auto = true).first().model.id)
        assertEquals("m2", Router.plan(models, listOf(a, b), u, now, complex = false, auto = true).first().model.id)
        assertEquals("m1", Router.plan(models, listOf(a, b), u, now, complex = false, auto = false).first().model.id)
    }

    @Test fun otherKeyOfSameModelBeforeNextModel() {
        val u = used(Triple("a", "m1", 20))
        val p = ids(Router.plan(models, listOf(a, b), u, now, complex = true, auto = true))
        assertEquals(listOf("m1b", "m2a", "m2b", "m3a", "m3b"), p)
    }

    @Test fun firstExhaustedEverywhereShiftsTheTwoBest() {
        val u = used(Triple("a", "m1", 20), Triple("b", "m1", 20))
        assertEquals("m2", Router.plan(models, listOf(a, b), u, now, complex = true, auto = true).first().model.id)
        assertEquals("m3", Router.plan(models, listOf(a, b), u, now, complex = false, auto = true).first().model.id)
    }

    @Test fun prefersKeyWithMoreRequestsLeft() {
        val u = used(Triple("a", "m1", 15), Triple("b", "m1", 3))
        assertEquals("b", Router.plan(models, listOf(a, b), u, now, complex = true, auto = true).first().key.id)
    }

    @Test fun blockedAndPerMinuteAreSkipped() {
        val blocked = UsageSnapshot(mapOf(("a" to "m1") to UsageEntry(blockedUntil = now + 1000)))
        assertFalse(Router.isAvailable(m1, a, blocked, now))
        assertTrue(Router.isAvailable(m1, a, blocked, now + 2000))
        val recent = UsageSnapshot(mapOf(("a" to "m1") to UsageEntry(recent = List(5) { (now - 1000) to 10 })))
        assertFalse(Router.isAvailable(m1, a, recent, now))
        assertTrue(Router.isAvailable(m1, a, recent, now + 61_000))
    }

    @Test fun allExhaustedGivesEmptyPlanAndRetryTime() {
        val u = used(*models.flatMap { m -> listOf(a, b).map { Triple(it.id, m.id, m.limits.rpd) } }.toTypedArray())
        assertTrue(Router.plan(models, listOf(a, b), u, now, complex = true, auto = true).isEmpty())
        assertEquals(QuotaClock.nextReset(now), Router.earliestRetry(models, listOf(a, b), u, now))
        assertNull(Router.bestAvailable(models, listOf(a, b), u, now))
    }

    @Test fun unlimitedModelWhenLimitsAreZero() {
        val free = ModelEntry("x", "X", ModelLimits(0, 0, 0))
        val u = used(Triple("a", "x", 9999))
        assertTrue(Router.isAvailable(free, a, u, now))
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
