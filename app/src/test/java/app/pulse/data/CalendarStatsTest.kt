package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalendarStatsTest {
    private val z = ZoneId.of("UTC")
    private val dr2 = WorkoutKind("Dr2", "Basket", listOf("dr2"), null)
    private val gym = WorkoutKind("Palestra", "Palestra", emptyList(), null)
    private fun w(title: String, iso: String, strain: Double = 5.0, minutes: Long = 60) =
        WorkoutItem(title, Instant.parse(iso), Instant.parse(iso).plusSeconds(minutes * 60), null, null, strain, null, id = title + iso)
    private val kindOf = { x: WorkoutItem -> when { x.title.contains("dr2") -> dr2; x.title == "Palestra" -> gym; else -> null } }

    @Test fun byDayTakesMaxStrain() {
        val m = CalendarStats.byDay(listOf(w("a", "2026-12-08T10:00:00Z", 4.0), w("b", "2026-12-08T18:00:00Z", 9.5)), emptyList(), z)
        assertEquals(9.5, m[LocalDate.of(2026, 12, 8)]!!.strain, 0.0)
    }

    @Test fun countsPerKindWithHoursAndUntyped() {
        val list = listOf(
            w("dr2", "2026-12-01T18:00:00Z"), w("dr2", "2026-12-08T18:00:00Z", minutes = 90),
            w("Palestra", "2026-12-03T10:00:00Z"), w("Corsa", "2026-12-04T10:00:00Z"), w("dr2", "2026-11-20T18:00:00Z"),
        )
        val c = CalendarStats.counts(list, DateSpan(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)), kindOf, z)
        assertEquals(listOf("Dr2", "Palestra", ""), c.map { it.key })
        assertEquals(2, c[0].count); assertEquals(150, c[0].minutes)
        assertEquals("Senza tipo", c[2].label)
    }

    @Test fun previousSpanAndDelta() {
        val s = DateSpan(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        val p = CalendarStats.previous(s)
        assertEquals(LocalDate.of(2026, 10, 31), p.from); assertEquals(LocalDate.of(2026, 11, 30), p.to)
        val cur = listOf(KindCount("Dr2", "Dr2", null, 5, 0))
        val old = listOf(KindCount("Dr2", "Dr2", null, 3, 0), KindCount("Palestra", "Palestra", null, 2, 0))
        val d = CalendarStats.delta(cur, old)
        assertEquals(2, d["Dr2"]); assertEquals(-2, d["Palestra"])
    }

    @Test fun seasonStartsInSeptember() {
        assertEquals(LocalDate.of(2026, 9, 1), CalendarStats.seasonStart(LocalDate.of(2026, 12, 12)))
        assertEquals(LocalDate.of(2025, 9, 1), CalendarStats.seasonStart(LocalDate.of(2026, 3, 1)))
        assertEquals(LocalDate.of(2026, 12, 7), CalendarStats.week(LocalDate.of(2026, 12, 12)).from)
    }
}
