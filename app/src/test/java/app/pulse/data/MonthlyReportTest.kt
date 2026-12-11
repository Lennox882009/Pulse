package app.pulse.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyReportTest {
    private val zone = ZoneOffset.UTC
    private val nov = YearMonth.of(2026, 11)
    private fun p(date: String, rec: Int?, sleep: Int?, rhr: Double? = null) = DailyPoint(LocalDate.parse(date), rec, 5.0, 80, sleep, 50.0, rhr, 8000)

    @Test fun averagesAndDeltasAgainstPreviousMonth() {
        val pts = listOf(p("2026-11-02", 60, 420, 55.0), p("2026-11-03", 80, 480, 55.0), p("2026-10-05", 50, 360, 60.0))
        val r = MonthlyReport.compute(pts, emptyList(), emptyList(), emptyList(), emptyList(), nov, zone)
        val rec = r.metrics.first { it.label == "Recupero medio" }
        assertEquals(70.0, rec.value!!, 0.001)
        assertEquals("+20 %", rec.deltaText)
        assertEquals(1, rec.verdict)
        val rhr = r.metrics.first { it.label == "Battito a riposo" }
        assertEquals(1, rhr.verdict) // più basso è meglio
        assertEquals(2, r.daysWithData)
        assertEquals(30, r.recoveryByDay.size)
        assertEquals(60.0, r.recoveryByDay[1]!!, 0.001)
        assertNull(r.recoveryByDay[0])
    }

    @Test fun missingDataGivesDashesAndNoDelta() {
        val r = MonthlyReport.compute(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), nov, zone)
        val m = r.metrics.first()
        assertEquals("—", m.valueText)
        assertNull(m.deltaText)
        assertNull(r.hevy)
    }

    @Test fun weightAndFoodUseTheMonth() {
        val food = listOf(
            FoodEntry(1, "a", 1000, 0, 0, 0, LocalDate.parse("2026-11-03").atTime(12, 0).toInstant(zone).toEpochMilli()),
            FoodEntry(2, "b", 1000, 0, 0, 0, LocalDate.parse("2026-11-03").atTime(19, 0).toInstant(zone).toEpochMilli()),
            FoodEntry(3, "c", 1500, 0, 0, 0, LocalDate.parse("2026-11-04").atTime(19, 0).toInstant(zone).toEpochMilli()),
        )
        val r = MonthlyReport.compute(emptyList(), listOf(WeightEntry("2026-11-05", 80.0), WeightEntry("2026-11-28", 79.0)), food, emptyList(), emptyList(), nov, zone)
        assertEquals(1750.0, r.metrics.first { it.label == "Calorie al giorno" }.value!!, 0.001)
        assertEquals(79.0, r.metrics.first { it.label == "Peso a fine mese" }.value!!, 0.001)
    }

    @Test fun hevyMonthSummarisesVolumeAndRecords() {
        fun ms(d: String) = LocalDate.parse(d).atTime(10, 0).toInstant(zone).toEpochMilli()
        fun w(id: String, d: String, kg: Double) = HevyWorkout(id, "T", "", ms(d), ms(d) + 3_600_000, ms(d),
            listOf(HevyExercise(0, "Panca", "", "t1", null, listOf(HevySet(0, "normal", kg, 10, null, null, null)))))
        val r = MonthlyReport.compute(emptyList(), emptyList(), emptyList(), emptyList(), listOf(w("a", "2026-10-10", 60.0), w("b", "2026-11-10", 60.0), w("c", "2026-11-20", 70.0)), nov, zone)
        val h = r.hevy!!
        assertEquals(2, h.sessions)
        assertEquals(1300.0, h.volumeKg, 0.001)
        assertEquals(600.0, h.prevVolumeKg, 0.001)
        assertEquals(listOf("Panca"), h.records)
        assertNotNull(h.topExercises.firstOrNull())
        assertTrue(h.topExercises.first().second > 0)
    }
}
