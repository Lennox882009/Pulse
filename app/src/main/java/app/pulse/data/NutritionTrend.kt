package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tendenza del peso: media mobile esponenziale delle pesate; [kgPerWeek] solo se i dati bastano. */
data class WeightTrend(val weighIns: Int, val days: Int, val kgPerWeek: Double?, val outliers: Int = 0) {
    val sufficient get() = kgPerWeek != null
}

enum class TdeeConfidence(val label: String) { HIGH("alta"), MEDIUM("media") }

/** Giorni di diario completi e fabbisogno osservato (non cambia da solo gli obiettivi: serve una conferma). */
data class TdeeEstimate(
    val completeDays: Int, val weightTrend: WeightTrend, val observedKcal: Int?, val meanLoggedKcal: Int?,
    val confidence: TdeeConfidence? = null,
    /** Nella finestra c'è stato un malessere: contano solo i giorni successivi. */
    val afterSickness: Boolean = false,
) {
    val sufficient get() = observedKcal != null
    fun message(setupKcal: Int?): String = base(setupKcal) + if (afterSickness) {
        (if (sufficient) "" else ".") + " Conto solo i giorni dopo il malessere."
    } else ""

    private fun base(setupKcal: Int?): String = when {
        completeDays < NutritionTrend.MIN_COMPLETE_DAYS ->
            "Dati diario non ancora sufficienti ($completeDays/${NutritionTrend.MIN_COMPLETE_DAYS} giorni completi) — obiettivo standard"
        !weightTrend.sufficient ->
            "Pesate non ancora sufficienti (${weightTrend.weighIns}/${NutritionTrend.MIN_WEIGH_INS}, su un arco di ${weightTrend.days}/${NutritionTrend.MIN_WEIGH_SPAN_DAYS} giorni) — obiettivo standard"
        else -> "Fabbisogno osservato circa $observedKcal kcal" + (confidence?.let { ", confidenza ${it.label}" } ?: "") + (setupKcal?.let { " (obiettivo attuale: $it)" } ?: "") + ". Non cambia i tuoi obiettivi senza una tua conferma."
    }
}

/**
 * Fabbisogno osservato da peso e diario. Costanti **[scelta]** della revisione: alfa 0,15, finestra 28 giorni, almeno 10 pesate
 * su 18 giorni di arco e 16 giorni completi; confidenza alta da 22 giorni completi e 12 pesate.
 */
object NutritionTrend {
    const val WINDOW_DAYS = 28
    const val MIN_WEIGH_INS = 10
    const val MIN_WEIGH_SPAN_DAYS = 18
    const val MIN_COMPLETE_DAYS = 16
    const val HIGH_COMPLETE_DAYS = 22
    const val HIGH_WEIGH_INS = 12
    const val ALPHA = 0.15
    const val KCAL_PER_KG = 7700.0
    const val MIN_KCAL_SHARE_OF_BMR = 0.65
    /** Senza profilo (sesso, età, altezza, peso) non si conosce il metabolismo a riposo: soglia minima fissa. */
    const val FALLBACK_MIN_KCAL = 800

    /**
     * Media mobile esponenziale sulle pesate dei [WINDOW_DAYS] giorni che finiscono a [today] (una pesata al giorno, l'ultima).
     * Nei giorni senza pesata la tendenza resta quella dell'ultimo giorno pesato. Pendenza = (tendenza all'ultima pesata −
     * tendenza alla prima) / giorni tra le due. Servono 10 pesate su un arco di almeno 18 giorni.
     */
    fun weightTrend(weights: List<Pair<LocalDate, Double>>, today: LocalDate): WeightTrend {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        val pts = weights.filter { it.first in from..today && it.second > 0 }.groupBy { it.first }.map { (d, v) -> d to v.last().second }.sortedBy { it.first }
        if (pts.isEmpty()) return WeightTrend(0, 0, null)
        val span = (pts.last().first.toEpochDay() - pts.first().first.toEpochDay()).toInt()
        if (pts.size < MIN_WEIGH_INS || span < MIN_WEIGH_SPAN_DAYS) return WeightTrend(pts.size, span, null)
        var trend = pts.first().second
        val firstTrend = trend
        for (i in 1 until pts.size) trend += ALPHA * (pts[i].second - trend)
        return WeightTrend(pts.size, span, 7.0 * (trend - firstTrend) / span)
    }

    /** Metabolismo a riposo (Mifflin-St Jeor) dal profilo, se è completo. */
    fun bmr(sex: String, age: Int, heightCm: Int, weightKg: Double): Int? {
        if (age <= 0 || heightCm <= 0 || weightKg <= 0) return null
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age
        return (base + when (sex) { "male" -> 5.0; "female" -> -161.0; else -> -78.0 }).roundToInt()
    }

    /**
     * Un giorno è completo se: l'utente lo ha segnato completo; oppure (se non lo ha segnato incompleto) le calorie sono almeno
     * 0,65 del metabolismo a riposo **e** ci sono voci in almeno 2 fasce orarie con 4 ore o più tra la prima e l'ultima, oppure
     * almeno 3 alimenti. Le fasce: prima delle 11, 11-17, dalle 17.
     */
    fun isComplete(entries: List<FoodEntry>, flag: String?, bmr: Int?, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (flag == DiaryStatus.INCOMPLETE) return false
        if (flag == DiaryStatus.COMPLETE) return entries.isNotEmpty()
        if (entries.isEmpty()) return false
        val kcal = entries.sumOf { it.kcal }
        val minKcal = bmr?.let { it * MIN_KCAL_SHARE_OF_BMR } ?: FALLBACK_MIN_KCAL.toDouble()
        if (kcal < minKcal) return false
        val times = entries.map { Instant.ofEpochMilli(it.time).atZone(zone) }
        val slots = times.map { t -> when { t.hour < 11 -> 0; t.hour < 17 -> 1; else -> 2 } }.toSet()
        val spanMs = entries.maxOf { it.time } - entries.minOf { it.time }
        return (slots.size >= 2 && spanMs >= 4 * 3_600_000L) || entries.size >= 3
    }

    /** Giorni completi nella finestra, con le calorie del giorno. */
    fun completeDays(
        food: List<FoodEntry>, today: LocalDate, flags: Map<LocalDate, String> = emptyMap(), bmr: Int? = null, zone: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, Int> {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        val byDay = food.groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }.filterKeys { it in from..today }
        // anche un giorno segnato completo senza voci non vale: non si conta zero calorie
        return byDay.filter { (d, v) -> isComplete(v, flags[d], bmr, zone) }.mapValues { (_, v) -> v.sumOf { it.kcal } }
    }

    /**
     * Primo giorno che conta: quello dopo l'ultimo giorno di malessere della finestra. Non basta togliere i giorni di
     * malattia: il peso perso in quei giorni finirebbe attribuito a quanto mangi da sano.
     */
    fun firstDay(today: LocalDate, sick: SickDays): LocalDate {
        val from = today.minusDays(WINDOW_DAYS - 1L)
        var day = today
        while (!day.isBefore(from)) {
            if (day in sick) return day.plusDays(1)
            day = day.minusDays(1)
        }
        return from
    }

    /** TDEE osservato = introito medio dei giorni completi − 7700 × variazione di peso al giorno, arrotondato a 25 kcal. */
    fun estimate(
        food: List<FoodEntry>, weights: List<Pair<LocalDate, Double>>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault(),
        flags: Map<LocalDate, String> = emptyMap(), bmr: Int? = null, sick: SickDays = SickDays(),
    ): TdeeEstimate {
        val first = firstDay(today, sick)
        val restarted = first.isAfter(today.minusDays(WINDOW_DAYS - 1L))
        val complete = completeDays(food, today, flags, bmr, zone).filterKeys { !it.isBefore(first) }
        val trend = weightTrend(weights.filter { !it.first.isBefore(first) }, today)
        if (complete.size < MIN_COMPLETE_DAYS) return TdeeEstimate(complete.size, trend, null, null, afterSickness = restarted)
        val mean = complete.values.average()
        val perWeek = trend.kgPerWeek ?: return TdeeEstimate(complete.size, trend, null, mean.roundToInt(), afterSickness = restarted)
        val observed = ((mean - KCAL_PER_KG / 7.0 * perWeek) / 25).roundToInt() * 25
        val high = complete.size >= HIGH_COMPLETE_DAYS && trend.weighIns >= HIGH_WEIGH_INS
        return TdeeEstimate(complete.size, trend, observed, mean.roundToInt(), if (high) TdeeConfidence.HIGH else TdeeConfidence.MEDIUM, restarted)
    }
}

/**
 * Proposta di aggiornamento del fabbisogno: solo con confidenza alta per almeno 7 giorni di fila e una differenza di almeno
 * 100 kcal dal valore attuale. Ogni aggiornamento cambia al massimo di 100 kcal, e in 28 giorni al massimo di 300 in totale.
 */
object TdeeUpdate {
    const val MIN_HIGH_DAYS = 7
    const val MIN_DIFFERENCE = 100
    const val MAX_STEP = 100
    const val MAX_IN_28_DAYS = 300

    /** Giorni consecutivi, fino a [today], con confidenza alta. */
    fun consecutiveHigh(days: Set<LocalDate>, today: LocalDate): Int {
        var n = 0
        var d = today
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    /** Variazione da proporre in kcal (positiva o negativa), o null se non c'è nulla da proporre. [appliedIn28]: somma degli aggiornamenti dei 28 giorni. */
    fun step(current: Int, observed: Int, highDays: Int, appliedIn28: Int): Int? {
        if (highDays < MIN_HIGH_DAYS) return null
        val diff = observed - current
        if (kotlin.math.abs(diff) < MIN_DIFFERENCE) return null
        var step = diff.coerceIn(-MAX_STEP, MAX_STEP)
        // limite cumulativo: il totale dei 28 giorni resta dentro ±300
        step = step.coerceIn(-MAX_IN_28_DAYS - appliedIn28, MAX_IN_28_DAYS - appliedIn28)
        return step.takeIf { it != 0 }
    }
}
