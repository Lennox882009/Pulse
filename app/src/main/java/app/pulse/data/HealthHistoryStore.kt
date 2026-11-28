package app.pulse.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** Persistent Health Connect snapshots, workout sessions and sleep stages. */
class HealthHistoryStore(context: Context) {
    private val database = PulseDatabaseProvider.get(context.applicationContext)
    private val dao = database.healthHistoryDao()

    suspend fun saveSnapshot(date: LocalDate, metrics: DayMetrics) {
        val zone = ZoneId.systemDefault()
        val sleep = metrics.sleep
        val daily = DailyMetricsEntity(
            date = date.toString(),
            recovery = metrics.recovery,
            strain = metrics.strain,
            sleepScore = sleep?.score,
            sleepStartMs = sleep?.start?.toEpochMilli(),
            sleepEndMs = sleep?.end?.toEpochMilli(),
            sleepHasStages = sleep?.hasStages ?: false,
            asleepMin = sleep?.asleepMin,
            inBedMin = sleep?.inBedMin,
            deepMin = sleep?.deepMin,
            remMin = sleep?.remMin,
            lightMin = sleep?.lightMin,
            awakeMin = sleep?.awakeMin,
            hrv = metrics.hrv,
            hrvBase = metrics.hrvBase,
            rhr = metrics.rhr,
            rhrBase = metrics.rhrBase,
            steps = metrics.steps,
            activeKcal = metrics.activeKcal,
            scoreVersion = CURRENT_SCORE_VERSION,
            updatedAt = System.currentTimeMillis(),
            recoveryCalibrationDays = metrics.recoveryCalibrationDays,
        )
        val workouts = metrics.workouts.map { item ->
            WorkoutEntity(
                id = item.id,
                title = item.title,
                startMs = item.start.toEpochMilli(),
                endMs = item.end.toEpochMilli(),
                avgHr = item.avgHr,
                maxHr = item.maxHr,
                strain = item.strain,
                kcal = item.kcal,
            )
        }
        val stages = sleep?.stages.orEmpty().map { item ->
            val dateForStage = item.end.atZone(zone).toLocalDate().toString()
            SleepStageEntity(
                id = "${item.sessionId}:${item.start.toEpochMilli()}",
                sessionId = item.sessionId,
                date = dateForStage,
                startMs = item.start.toEpochMilli(),
                endMs = item.end.toEpochMilli(),
                stage = item.stage,
            )
        }
        database.withTransaction {
            dao.upsertDaily(daily)
            if (workouts.isNotEmpty()) dao.upsertWorkouts(workouts)
            if (stages.isNotEmpty()) dao.upsertSleepStages(stages)
        }
    }

    suspend fun isFresh(date: LocalDate, maxAgeMillis: Long): Boolean {
        val updatedAt = dao.updatedAt(date.toString()) ?: return false
        return System.currentTimeMillis() - updatedAt in 0..maxAgeMillis
    }

    suspend fun loadDay(
        date: LocalDate,
        sleepHistory: List<Pair<LocalDate, Int>>,
    ): DayMetrics? {
        val row = dao.day(date.toString()) ?: return null
        val startOfWindow = date.minusDays(30)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val workouts = dao.workoutsFrom(startOfWindow)
            .sortedByDescending { it.startMs }
            .take(15)
            .map { item ->
                WorkoutItem(
                    id = item.id,
                    title = item.title,
                    start = java.time.Instant.ofEpochMilli(item.startMs),
                    end = java.time.Instant.ofEpochMilli(item.endMs),
                    avgHr = item.avgHr,
                    maxHr = item.maxHr,
                    strain = item.strain,
                    kcal = item.kcal,
                )
            }
        val sleep = row.asleepMin?.let { asleep ->
            val sleepStages = dao.stagesForDate(date.toString()).map { stage ->
                SleepStageItem(
                    sessionId = stage.sessionId,
                    start = java.time.Instant.ofEpochMilli(stage.startMs),
                    end = java.time.Instant.ofEpochMilli(stage.endMs),
                    stage = stage.stage,
                )
            }
            val fallbackStart = date.atStartOfDay(ZoneId.systemDefault()).toInstant()
            SleepSummary(
                start = row.sleepStartMs?.let(java.time.Instant::ofEpochMilli) ?: fallbackStart,
                end = row.sleepEndMs?.let(java.time.Instant::ofEpochMilli) ?: fallbackStart,
                asleepMin = asleep,
                inBedMin = row.inBedMin ?: asleep,
                deepMin = row.deepMin ?: 0,
                remMin = row.remMin ?: 0,
                lightMin = row.lightMin ?: 0,
                awakeMin = row.awakeMin ?: 0,
                hasStages = row.sleepHasStages,
                score = row.sleepScore ?: 0,
                stages = sleepStages,
            )
        }
        return DayMetrics(
            sleep = sleep,
            sleepHistory = sleepHistory,
            hrv = row.hrv,
            hrvBase = row.hrvBase,
            rhr = row.rhr,
            rhrBase = row.rhrBase,
            steps = row.steps,
            activeKcal = row.activeKcal,
            strain = row.strain,
            recovery = row.recovery,
            workouts = workouts,
            recoveryCalibrationDays = row.recoveryCalibrationDays,
        )
    }

    fun observeRecentSleep(days: Int = 14): Flow<List<Pair<LocalDate, Int>>> {
        val today = LocalDate.now()
        val firstDay = today.minusDays((days - 1).toLong())
        return database.sleepHistoryDao().observeFromDate(firstDay.toString()).map { stored ->
            val byDate = stored.associate { LocalDate.parse(it.date) to it.asleepMin }
            (days - 1 downTo 0).map { offset ->
                val date = today.minusDays(offset.toLong())
                date to (byDate[date] ?: 0)
            }
        }
    }

    companion object {
        const val CURRENT_SCORE_VERSION = 2
    }
}
