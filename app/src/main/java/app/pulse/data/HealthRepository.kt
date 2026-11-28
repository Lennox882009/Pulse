package app.pulse.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln

class HealthRepository(private val context: Context) {

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    )

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun backgroundReadFeatureAvailable(): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    suspend fun hasAnyPermission(): Boolean =
        client.permissionController.getGrantedPermissions().any { it in permissions }

    suspend fun hasBackgroundReadPermission(): Boolean = runCatching {
        HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in
            client.permissionController.getGrantedPermissions()
    }.getOrDefault(false)

    private suspend inline fun <reified T : Record> readAll(start: Instant, end: Instant): List<T> {
        val out = mutableListOf<T>()
        try {
            var token: String? = null
            do {
                val resp = client.readRecords(
                    ReadRecordsRequest(
                        recordType = T::class,
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        pageSize = 5000,
                        pageToken = token,
                    )
                )
                out.addAll(resp.records)
                token = resp.pageToken
            } while (!token.isNullOrEmpty())
        } catch (e: SecurityException) {
            // permesso non concesso per questo tipo di dato: lo saltiamo
        }
        return out
    }

    private fun summarize(recs: List<SleepSessionRecord>, targetMin: Int): SleepSummary {
        var deep = 0L
        var rem = 0L
        var light = 0L
        var awake = 0L
        var asleep = 0L
        var inBed = 0L
        var staged = false
        val stageItems = mutableListOf<SleepStageItem>()
        for (r in recs) {
            val total = Duration.between(r.startTime, r.endTime).toMinutes()
            inBed += total
            if (r.stages.isEmpty()) {
                asleep += total
            } else {
                staged = true
                for (s in r.stages) {
                    val m = Duration.between(s.startTime, s.endTime).toMinutes()
                    stageItems += SleepStageItem(r.metadata.id, s.startTime, s.endTime, s.stage)
                    when (s.stage) {
                        SleepSessionRecord.STAGE_TYPE_DEEP -> {
                            deep += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_REM -> {
                            rem += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_LIGHT,
                        SleepSessionRecord.STAGE_TYPE_SLEEPING -> {
                            light += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_AWAKE,
                        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> {
                            awake += m
                        }
                        else -> {}
                    }
                }
            }
        }
        if (asleep == 0L) {
            asleep = inBed
            staged = false
        }
        val score = Scores.sleepScore(
            asleepMin = asleep.toInt(),
            inBedMin = inBed.toInt(),
            deepMin = deep.toInt(),
            remMin = rem.toInt(),
            hasStages = staged,
            targetMin = targetMin,
        )
        return SleepSummary(
            start = recs.minOf { it.startTime },
            end = recs.maxOf { it.endTime },
            asleepMin = asleep.toInt(),
            inBedMin = inBed.toInt(),
            deepMin = deep.toInt(),
            remMin = rem.toInt(),
            lightMin = light.toInt(),
            awakeMin = awake.toInt(),
            hasStages = staged,
            score = score,
            stages = stageItems,
        )
    }

    private fun exerciseName(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Corsa"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Camminata"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Ciclismo"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Nuoto"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Pesi"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Escursione"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        else -> "Allenamento"
    }

    private suspend fun activeKcal(start: Instant, end: Instant): Int? = try {
        client.aggregate(
            AggregateRequest(
                setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                TimeRangeFilter.between(start, end),
            )
        )[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.toInt()
    } catch (e: Exception) {
        null
    }

    private suspend fun workoutItem(s: ExerciseSessionRecord, maxHr: Int): WorkoutItem {
        val samples: List<Pair<Instant, Int>> = try {
            readAll<HeartRateRecord>(s.startTime, s.endTime)
                .flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }
                .filter { !it.first.isBefore(s.startTime) && !it.first.isAfter(s.endTime) }
        } catch (e: Exception) {
            emptyList()
        }
        val bpm = samples.map { it.second }
        return WorkoutItem(
            title = s.title ?: exerciseName(s.exerciseType),
            start = s.startTime,
            end = s.endTime,
            avgHr = if (bpm.isNotEmpty()) bpm.average().toInt() else null,
            maxHr = bpm.maxOrNull(),
            strain = Scores.strain(Scores.trimp(samples, maxHr)),
            kcal = activeKcal(s.startTime, s.endTime),
            id = s.metadata.id,
        )
    }

    suspend fun load(prefs: Prefs): DayMetrics {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val startToday = today.atStartOfDay(zone).toInstant()
        val start28 = today.minusDays(28).atStartOfDay(zone).toInstant()
        val targetMin = (prefs.sleepTargetH * 60).toInt()

        // --- Sonno (ultimi 28 giorni, sessioni di almeno 60 minuti) ---
        val sleepRecs = readAll<SleepSessionRecord>(today.minusDays(28).atStartOfDay(zone).toInstant(), now)
            .filter { Duration.between(it.startTime, it.endTime).toMinutes() >= 60 }
        val summaries = sleepRecs
            .groupBy { it.endTime.atZone(zone).toLocalDate() }
            .mapValues { summarize(it.value, targetMin) }
        val sleep = summaries[today]
        val history = (13 downTo 0).map { d ->
            val date = today.minusDays(d.toLong())
            date to (summaries[date]?.asleepMin ?: 0)
        }

        // --- HRV ---
        val hrvRecs = readAll<HeartRateVariabilityRmssdRecord>(start28, now)
        val hrvByDay = hrvRecs
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .mapValues { e -> Scores.median(e.value.map { it.heartRateVariabilityMillis }) ?: 0.0 }
        val hrvLastNight: Double? = if (sleep != null) {
            hrvRecs
                .filter { !it.time.isBefore(sleep.start) && !it.time.isAfter(sleep.end) }
                .map { it.heartRateVariabilityMillis }
                .average()
                .takeIf { !it.isNaN() }
        } else {
            null
        }
        val hrv: Double? = hrvLastNight ?: hrvByDay[today]
        val hrvPast = hrvByDay.filterKeys { it != today }.values.toList()
        val hrvLogHistory = hrvPast.filter { it > 0 }.map { ln(it) }
        val hrvBase: Double? = if (hrvLogHistory.size >= 3) {
            Scores.median(hrvLogHistory)?.let(::exp)
        } else {
            null
        }
        val hrvLogStdDev = Scores.standardDeviation(hrvLogHistory)

        // --- FC a riposo ---
        val rhrRecs = readAll<RestingHeartRateRecord>(start28, now)
        val rhrByDay = rhrRecs
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .mapValues { e -> Scores.median(e.value.map { it.beatsPerMinute.toDouble() }) ?: 0.0 }
        val rhrPast = rhrByDay.filterKeys { it != today }.values.toList()
        val rhrBase: Double? = if (rhrPast.size >= 3) Scores.median(rhrPast) else null
        val calibrationDays = (hrvByDay.keys + rhrByDay.keys + summaries.keys)
            .filter { it.isBefore(today) }
            .toSet()
            .size

        // --- Frequenza cardiaca (da stanotte a ora) ---
        val hrStart = if (sleep != null && sleep.start.isBefore(startToday)) sleep.start else startToday
        val hrSamples: List<Pair<Instant, Int>> = readAll<HeartRateRecord>(hrStart, now)
            .flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }

        var rhr: Double? = rhrByDay[today]
        if (rhr == null && sleep != null) {
            val night = hrSamples
                .filter { !it.first.isBefore(sleep.start) && !it.first.isAfter(sleep.end) }
                .map { it.second }
                .sorted()
            if (night.size >= 10) rhr = night[(night.size * 0.05).toInt()].toDouble()
        }

        // --- Sforzo di oggi ---
        val trimp = Scores.trimp(hrSamples.filter { !it.first.isBefore(startToday) }, prefs.maxHr)
        val strain = Scores.strain(trimp)

        // --- Passi e calorie attive ---
        val steps: Long = try {
            client.aggregate(
                AggregateRequest(
                    setOf(StepsRecord.COUNT_TOTAL),
                    TimeRangeFilter.between(startToday, now),
                )
            )[StepsRecord.COUNT_TOTAL] ?: 0L
        } catch (e: Exception) {
            0L
        }
        val kcal = activeKcal(startToday, now) ?: 0

        // --- Allenamenti (ultimi 30 giorni, max 15) ---
        val sessions = readAll<ExerciseSessionRecord>(today.minusDays(30).atStartOfDay(zone).toInstant(), now)
            .sortedByDescending { it.startTime }
            .take(HealthHistoryStore.MAX_WORKOUTS_READ)
        val workouts = sessions.map { workoutItem(it, prefs.maxHr) }

        val recovery = if (calibrationDays >= 7) {
            Scores.recovery(hrv, hrvBase, rhr, rhrBase, sleep?.score, hrvLogStdDev)
        } else {
            null
        }

        return DayMetrics(
            sleep = sleep,
            sleepHistory = history,
            hrv = hrv,
            hrvBase = hrvBase,
            rhr = rhr,
            rhrBase = rhrBase,
            steps = steps,
            activeKcal = kcal,
            strain = strain,
            recovery = recovery,
            workouts = workouts,
            recoveryCalibrationDays = calibrationDays.coerceAtMost(7),
            sleepHistoryDetails = summaries.values.toList(),
        )
    }
}
