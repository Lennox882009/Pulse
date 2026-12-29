package app.pulse.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SleepStageItem(
    val sessionId: String,
    val start: Instant,
    val end: Instant,
    val stage: Int,
)

data class SleepSummary(
    val start: Instant,
    val end: Instant,
    val asleepMin: Int,
    val inBedMin: Int,
    val deepMin: Int,
    val remMin: Int,
    val lightMin: Int,
    val awakeMin: Int,
    val hasStages: Boolean,
    val score: Int,
    val stages: List<SleepStageItem> = emptyList(),
)

data class WorkoutItem(
    val title: String,
    val start: Instant,
    val end: Instant,
    val avgHr: Int?,
    val maxHr: Int?,
    val strain: Double,
    val kcal: Int?,
    val id: String = start.toString(),
    /** Sforzo calcolato con la scala standard, prima della calibrazione personale. */
    val standardStrain: Double = strain,
    /** Tipo di esercizio di Health Connect (0 se non noto) e app che l'ha registrato. */
    val type: Int = 0,
    val source: String = "",
    val distanceM: Double? = null,
    val elevGainM: Double? = null,
    /** Minuti nelle 5 zone cardio. */
    val zones: IntArray? = null,
    /** Percorso GPS (lat, lon), già ridotto; vuoto se non c'è o non è ancora stato concesso. */
    val route: List<Pair<Double, Double>> = emptyList(),
    /** Health Connect ha un percorso per questa sessione ma serve il consenso per leggerlo. */
    val routeNeedsConsent: Boolean = false,
    /** Fonte dello sforzo dei pesi di Hevy (MechanicalStrain); nulla per gli altri. */
    val strainSource: String? = null,
)

data class DayMetrics(
    val sleep: SleepSummary?,
    val sleepHistory: List<Pair<LocalDate, Int>>,
    val hrv: Double?,
    val hrvBase: Double?,
    val rhr: Double?,
    val rhrBase: Double?,
    val steps: Long,
    val activeKcal: Int,
    val strain: Double,
    val recovery: Int?,
    val workouts: List<WorkoutItem>,
    val recoveryCalibrationDays: Int = 0,
    val sleepHistoryDetails: List<SleepSummary> = emptyList(),
    /** Valori con la scala standard, prima della calibrazione personale. */
    val standardStrain: Double = strain,
    val standardRecovery: Int? = recovery,
    /** Segnali secondari del giorno (nulli se il dispositivo non li esporta). Temperatura: scostamento in °C dalla tua norma. */
    val respiratoryRate: Double? = null,
    val skinTempDelta: Double? = null,
    val spo2: Double? = null,
    /** Minuti dormiti nei pisolini del giorno: separati da [sleep], non entrano in punteggi né debito. */
    val napMin: Int = 0,
    /** Giorni recenti con soli pisolini (solo per i dati letti ora): la loro vecchia durata salvata va tolta. */
    val napOnlyDays: Set<LocalDate> = emptySet(),
    /** Riduzione percentuale della FC mediana nel sonno rispetto alla FC da sveglio; nulla se i battiti non bastano. */
    val sleepHrDip: Double? = null,
    /** Notti valide di HRV prima di oggi e stato della baseline (solo per i dati letti ora; nullo se non noto). */
    val hrvNights: Int? = null,
    val hrvBaselineStatus: HrvBaselineStatus? = null,
)

/** Obiettivo di sforzo del giorno sulla scala 0-21, in base al recupero. Intervalli di partenza da calibrare. */
data class StrainGoal(val low: Float, val high: Float, val label: String)

object Scores {
    private fun clamp01(v: Double): Double = max(0.0, min(1.0, v))

    /** Punteggio sonno 0-100: durata (vs obiettivo), efficienza e quota di sonno profondo + REM. */
    fun sleepScore(
        asleepMin: Int,
        inBedMin: Int,
        deepMin: Int,
        remMin: Int,
        hasStages: Boolean,
        targetMin: Int,
    ): Int {
        if (asleepMin <= 0) return 0
        val duration = clamp01(asleepMin.toDouble() / max(targetMin, 1))
        val efficiency = if (inBedMin > 0) asleepMin.toDouble() / inBedMin else 1.0
        val effScore = clamp01((efficiency - 0.6) / 0.3)
        val score = if (hasStages) {
            val restorative = clamp01((deepMin + remMin).toDouble() / (0.4 * asleepMin))
            0.5 * duration + 0.2 * effScore + 0.3 * restorative
        } else {
            0.75 * duration + 0.25 * effScore
        }
        return (score * 100).roundToInt().coerceIn(0, 100)
    }

    /** Recupero 0-100: HRV in scala logaritmica, FC a riposo e punteggio del sonno. */
    fun recovery(
        hrv: Double?,
        hrvBase: Double?,
        rhr: Double?,
        rhrBase: Double?,
        sleepScore: Int?,
        hrvLogStdDev: Double? = null,
    ): Int? {
        var weights = 0.0
        var sum = 0.0
        if (hrv != null && hrv > 0 && hrvBase != null && hrvBase > 0) {
            weights += 0.5
            val hrvContribution = if (hrvLogStdDev != null && hrvLogStdDev > 0) {
                clamp01(0.5 + (ln(hrv) - ln(hrvBase)) / (4.0 * hrvLogStdDev))
            } else {
                clamp01(0.5 + (hrv / hrvBase - 1.0) * 1.67)
            }
            sum += 0.5 * hrvContribution
        }
        if (rhr != null && rhrBase != null && rhrBase > 0) {
            weights += 0.25
            sum += 0.25 * clamp01(0.5 + (rhrBase - rhr) / rhrBase * 5.0)
        }
        if (sleepScore != null && sleepScore > 0) {
            weights += 0.25
            sum += 0.25 * (sleepScore / 100.0)
        }
        if (weights == 0.0) return null
        return (100 * sum / weights).roundToInt().coerceIn(0, 100)
    }

    /** Mediana robusta; ignora valori NaN e infiniti. */
    fun median(values: List<Double>): Double? {
        val sorted = values.filter { it.isFinite() }.sorted()
        if (sorted.isEmpty()) return null
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }

    /** Deviazione standard della popolazione per una baseline di misure giornaliere. */
    fun standardDeviation(values: List<Double>): Double? {
        val finite = values.filter { it.isFinite() }
        if (finite.size < 2) return null
        val mean = finite.average()
        return sqrt(finite.sumOf { (it - mean) * (it - mean) } / finite.size)
    }

    /** Basso recupero: giornata leggera; medio: moderata; alto: impegnativa. Senza recupero: moderata. */
    fun strainGoal(recovery: Int?): StrainGoal = when {
        recovery == null -> StrainGoal(8f, 13f, "moderata")
        else -> when (PulseThresholds.band(recovery)) {
            RecoveryBand.LOW -> StrainGoal(4f, 8f, "leggera")
            RecoveryBand.FAIR -> StrainGoal(8f, 13f, "moderata")
            RecoveryBand.GOOD -> StrainGoal(13f, 18f, "impegnativa")
        }
    }

    /** Con un malessere in corso non c'è un obiettivo (null); appena guariti è sempre leggero. */
    fun strainGoal(recovery: Int?, phase: SickPhase?): StrainGoal? = when (phase) {
        SickPhase.ILL -> null
        SickPhase.RECOVERING -> StrainGoal(4f, 8f, "leggera")
        null -> strainGoal(recovery)
    }

    /** Stima di Tanaka per la frequenza cardiaca massima. */
    fun estimatedMaxHr(age: Int): Int =
        (208.0 - 0.7 * age.coerceIn(10, 100)).roundToInt()

    /** TRIMP di Edwards: minuti nelle zone cardio pesati 1-5. */
    fun trimp(samples: List<Pair<Instant, Int>>, maxHr: Int): Double {
        if (samples.isEmpty()) return 0.0
        val s = HeartRateZones.dedupe(samples)
        var total = 0.0
        for (i in s.indices) {
            val dtMin = if (i < s.lastIndex) {
                min(Duration.between(s[i].first, s[i + 1].first).seconds / 60.0, 5.0)
            } else {
                1.0
            }
            total += HeartRateZones.weight(HeartRateZones.index(s[i].second, maxHr)) * max(dtMin, 0.0)
        }
        return total
    }

    /** Sforzo su scala 0-21 (curva logaritmica sul TRIMP). */
    fun strain(trimp: Double): Double = 21.0 * (1.0 - exp(-trimp / 200.0))

    fun recoveryLabel(r: Int): String = PulseThresholds.label(r)
}
