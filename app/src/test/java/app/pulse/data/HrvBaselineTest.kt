package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

class HrvBaselineTest {
    @Test fun ewmaMatchesHandComputation() {
        // 5 notti: 40, 50, 45, 55, 50 ms. Ricalcolo con la ricorsione della specifica.
        val raw = listOf(40.0, 50.0, 45.0, 55.0, 50.0)
        val a = 2.0 / 29.0
        val x = raw.map { ln(it) }
        var mu = x[0]; var v = 0.0
        for (t in 1 until x.size) { val d = x[t] - mu; mu += a * d; v = (1 - a) * (v + a * d * d) }
        val expected = sqrt((4 * v + 7 * 0.15 * 0.15) / (4 + 7))
        val r = HrvBaseline.of(raw)
        assertEquals(exp(mu), r.base!!, 1e-9)
        assertEquals(maxOf(0.06, expected), r.sigma!!, 1e-9)
        assertEquals(5, r.nights)
    }

    @Test fun shrinkageKeepsSigmaAtLeastMinimumEvenForFlatSeries() {
        val r = HrvBaseline.of(List(5) { 50.0 })
        // v = 0: sigma = sqrt(7 * 0,0225 / 11) = 0,1197 (sopra il minimo 0,06)
        assertEquals(sqrt(7 * 0.0225 / 11.0), r.sigma!!, 1e-9)
        assertTrue(r.sigma!! >= HrvBaseline.SIGMA_MIN)
    }

    @Test fun fewerThanFiveNightsHasNoBaseline() {
        val r = HrvBaseline.of(listOf(50.0, 52.0, 48.0, 51.0))
        assertNull(r.base); assertNull(r.sigma)
        assertEquals(4, r.nights)
        assertEquals("Baseline HRV in costruzione (4/5 notti)", HrvBaseline.buildingText(r.nights))
    }

    @Test fun statusFollowsNumberOfNights() {
        assertEquals(HrvBaselineStatus.PRELIMINARY, HrvBaseline.of(List(13) { 50.0 }).status)
        assertEquals(HrvBaselineStatus.STABLE, HrvBaseline.of(List(14) { 50.0 }).status)
    }

    @Test fun theNightOfTheDayDoesNotEnterItsOwnBaseline() {
        val day = LocalDate.of(2026, 12, 14)
        val past = (1L..10L).associate { day.minusDays(it) to 50.0 }
        val without = HrvBaseline.before(day, past)
        val with = HrvBaseline.before(day, past + (day to 5.0) + (day.plusDays(1) to 200.0))
        assertEquals(without.base!!, with.base!!, 0.0)
        assertEquals(without.sigma!!, with.sigma!!, 0.0)
    }

    @Test fun recentNightsWeighMoreThanOldOnes() {
        val up = HrvBaseline.of(List(10) { 40.0 } + List(10) { 60.0 }).base!!
        val down = HrvBaseline.of(List(10) { 60.0 } + List(10) { 40.0 }).base!!
        assertTrue(up > down)
        assertTrue(up in 40.0..60.0)
    }

    @Test fun invalidValuesAreIgnored() {
        val r = HrvBaseline.of(listOf(0.0, -3.0, Double.NaN) + List(5) { 50.0 })
        assertEquals(5, r.nights)
    }
}
