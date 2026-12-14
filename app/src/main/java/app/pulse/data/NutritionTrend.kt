package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tendenza del peso: pendenza della retta sulle pesate degli ultimi giorni, solo se i dati bastano. */
data class WeightTrend(val weighIns: Int, val days: Int, val kgPerWeek: Double?, val outliers: Int) {
    val sufficient get() = kgPerWeek != null
}

/** Giorni di diario completi e fabbisogno osservato (in prova: non cambia gli obiettivi). */
data class TdeeEstimate(val completeDays: Int, val weightTrend: WeightTrend, val observedKcal: Int?, val meanLoggedKcal: Int?) {
    val sufficient get() = observedKcal != null
    fun message(setupKcal: Int?): String = when {
        completeDays < NutritionTrend.MIN_COMPLETE_DAYS ->
            "Dati diario non ancora sufficienti ($completeDays/${NutritionTrend.MIN_COMPLETE_DAYS} giorni completi) — obiettivo standard"
        !weightTrend.sufficient ->
            "Pesate non ancora sufficienti (${weightTrend.weighIns}/${NutritionTrend.MIN_WEIGH_INS}, su ${weightTrend.days}/${NutritionTrend.MIN_WEIGH_DAYS} giorni) — obiettivo standard"
        else -> "Fabbisogno osservato circa $observedKcal kcal" + (setupKcal?.let { " (dal setup: $it)" } ?: "") + ". In prova: non cambia i tuoi obiettivi."
    }
}

object NutritionTrend {
    const val WINDOW_DAYS = 28
    const val MIN_WEIGH_INS = 14
    const val MIN_WEIGH_DAYS = 10
    const val MIN_COMPLETE_DAYS = 21
    const val KCAL_PER_KG = 7700.0

    /**
     * Retta dei minimi quadrati sui [WINDOW_DAYS] giorni che finiscono a [today] (un'ultima pesata per giorno).
     * I valori troppo lontani dalla retta (oltre 3 MAD) si escludono dal secondo calcolo ma si contano e si dichiarano.
     */
    fun weightTrend(weights: List<Pair<LocalDate, Double>>, today: LocalDate): WeightTrend {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        val pts = weights.filter { it.first in from..today && it.second > 0 }.groupBy { it.first }.map { (d, v) -> d to v.last().second }
        val daysCovered = pts.size
        if (pts.size < MIN_WEIGH_INS || daysCovered < MIN_WEIGH_DAYS) return WeightTrend(pts.size, daysCovered, null, 0)
        val xs = pts.map { it.first.toEpochDay().toDouble() }; val ys = pts.map { it.second }
        val first = slope(xs, ys)
        val resid = ys.indices.map { ys[it] - (first.second + first.first * xs[it]) }
        val med = median(resid)
        val mad = median(resid.map { abs(it - med) })
        val keep = if (mad <= 1e-9) ys.indices.toList() else ys.indices.filter { abs(resid[it] - med) <= 3 * 1.4826 * mad }
        val outliers = ys.size - keep.size
        val s = if (outliers == 0 || keep.size < MIN_WEIGH_INS) first.first else slope(keep.map { xs[it] }, keep.map { ys[it] }).first
        val used = if (outliers == 0 || keep.size < MIN_WEIGH_INS) 0 else outliers
        return WeightTrend(pts.size, daysCovered, 7.0 * s, used)
    }

    private fun slope(x: List<Double>, y: List<Double>): Pair<Double, Double> {
        val mx = x.average(); val my = y.average()
        val sxx = x.sumOf { (it - mx) * (it - mx) }
        val b = if (sxx == 0.0) 0.0 else x.indices.sumOf { (x[it] - mx) * (y[it] - my) } / sxx
        return b to (my - b * mx)
    }

    private fun median(v: List<Double>): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }

    /** Un giorno è «completo» se ci sono voci a colazione (prima delle 11), pranzo (11-17) e cena (dalle 17). */
    fun completeDays(food: List<FoodEntry>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Int> {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        val byDay = food.map { Instant.ofEpochMilli(it.time).atZone(zone) to it }.filter { it.first.toLocalDate() in from..today }.groupBy { it.first.toLocalDate() }
        return byDay.filter { (_, v) ->
            val slots = v.map { (t, _) -> when { t.hour < 11 -> 0; t.hour < 17 -> 1; else -> 2 } }.toSet()
            slots.size == 3
        }.mapValues { (_, v) -> v.sumOf { it.second.kcal } }
    }

    /** TDEE osservato = introito medio dei giorni completi − 7700/7 × tendenza (kg/settimana), arrotondato a 50 kcal. */
    fun estimate(food: List<FoodEntry>, weights: List<Pair<LocalDate, Double>>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): TdeeEstimate {
        val complete = completeDays(food, today, zone)
        val trend = weightTrend(weights, today)
        if (complete.size < MIN_COMPLETE_DAYS) return TdeeEstimate(complete.size, trend, null, null)
        val mean = complete.values.average()
        val slope = trend.kgPerWeek ?: return TdeeEstimate(complete.size, trend, null, mean.roundToInt())
        val observed = ((mean - KCAL_PER_KG / 7.0 * slope) / 50).roundToInt() * 50
        return TdeeEstimate(complete.size, trend, observed, mean.roundToInt())
    }
}
