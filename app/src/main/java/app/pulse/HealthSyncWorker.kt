package app.pulse

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pulse.data.HealthRepository
import app.pulse.data.HevyRepository
import app.pulse.data.HealthHistoryStore
import app.pulse.data.Prefs
import app.pulse.data.SleepHistoryStore
import androidx.glance.appwidget.updateAll
import app.pulse.data.SyncPlan
import app.pulse.widget.PulseWidget
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.reflect.KClass

private data class ChangesCursor(
    val key: String,
    val token: String,
    val count: Int,
    val expired: Boolean,
    val days: Set<LocalDate> = emptySet(),
    val unknownChange: Boolean = false,
)

object HealthSyncScheduler {
    private const val WORK_NAME = "pulse-health-connect-periodic-sync"

    suspend fun ensureScheduled(context: Context) {
        val prefs = Prefs(context)
        val wantsNotifications = prefs.notifyWorkout || prefs.notifyMorning || (prefs.calendarAuto && prefs.calendarEnabled) || prefs.notifyHealthDiary || prefs.notifyHealthVerify || prefs.notifyDoms || prefs.hevyKey.isNotBlank()
        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
        val hcBackground = client != null && runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE &&
                HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in client.permissionController.getGrantedPermissions()
        }.getOrDefault(false)
        val manager = WorkManager.getInstance(context)
        if (!hcBackground && !wantsNotifications) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        // Controllo ogni ~15 minuti (il minimo di Android) per notificare gli allenamenti poco dopo la fine.
        val request = PeriodicWorkRequestBuilder<HealthSyncWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
        runCatching { app.pulse.notif.Notifier.checkMorning(applicationContext) }
        runCatching { app.pulse.notif.Notifier.checkHealth(applicationContext) }
        runCatching { app.pulse.notif.Notifier.checkWeekly(applicationContext) }
        runCatching { app.pulse.notif.Notifier.checkIllness(applicationContext) }
        runCatching {
            val p = Prefs(applicationContext)
            if (p.hevyKey.isNotBlank()) HevyRepository(applicationContext, p, HealthRepository(applicationContext)).sync()
        }
        runCatching { app.pulse.notif.Notifier.checkDoms(applicationContext) }
        val client = HealthConnectClient.getOrCreate(applicationContext)
        val repo = HealthRepository(applicationContext)
        val granted = client.permissionController.getGrantedPermissions()
        if (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted) {
            return Result.success()
        }

        val syncPrefs = applicationContext.getSharedPreferences("pulse_sync", Context.MODE_PRIVATE)
        val types = listOf(
            "sleep" to SleepSessionRecord::class,
            "hrv" to HeartRateVariabilityRmssdRecord::class,
            "resting_hr" to RestingHeartRateRecord::class,
            "heart_rate" to HeartRateRecord::class,
            "steps" to StepsRecord::class,
            "exercise" to ExerciseSessionRecord::class,
            "active_calories" to ActiveCaloriesBurnedRecord::class,
        )
        val cursors = mutableListOf<ChangesCursor>()
        for ((key, type) in types) {
            readChanges(client, syncPrefs.getString("token_$key", null), key, type)?.let(cursors::add)
        }

        // Oggi si ricalcola sempre; i giorni passati solo se Health Connect segnala modifiche che li riguardano.
        val prefs = Prefs(applicationContext)
        val today = LocalDate.now()
        val metrics = repo.load(prefs)
        SleepHistoryStore(applicationContext).save(metrics.sleepHistory, metrics.napOnlyDays)
        HealthHistoryStore(applicationContext).saveSnapshot(today, metrics)

        val unknown = cursors.any { it.unknownChange || it.expired }
        val past = SyncPlan.pastDaysToRecompute(
            changed = cursors.flatMap { it.days }.toSet(),
            hasUnknownChange = unknown,
            today = today,
            floor = today.minusDays(if (prefs.historyImportDays < 0) 3650L else prefs.historyImportDays.toLong()),
        )
        val history = HealthHistoryStore(applicationContext)
        val sleepStore = SleepHistoryStore(applicationContext)
        for (day in past) {
            for ((date, m) in repo.loadBlock(prefs, day, day)) {
                history.saveSnapshot(date, m, pruneWorkouts = false)
                sleepStore.save(listOfNotNull(m.sleep?.let { date to it.asleepMin }), setOfNotNull(date.takeIf { m.sleep == null && m.napMin > 0 }))
            }
        }

        runCatching { app.pulse.notif.Notifier.checkSleepDoubt(applicationContext) }
        app.pulse.widget.PulseWidgets.updateAll(applicationContext, "sync")
        runCatching { app.pulse.notif.CalendarAuto.run(applicationContext, metrics.workouts) }
        runCatching { app.pulse.notif.Notifier.checkKinds(applicationContext, metrics.workouts) }
        runCatching { app.pulse.notif.Notifier.checkWorkouts(applicationContext, metrics.workouts) }
        runCatching { app.pulse.notif.Notifier.checkRecovery(applicationContext, metrics.workouts, metrics.recovery) }
        runCatching { app.pulse.notif.Notifier.checkAdvice(applicationContext, metrics.workouts, metrics.recovery, metrics.sleep?.asleepMin) }
        runCatching { app.pulse.notif.Notifier.checkBedtime(applicationContext, metrics.sleep?.end) }
        runCatching { app.pulse.notif.Notifier.checkNudge(applicationContext, metrics.workouts, metrics.recovery) }

        val editor = syncPrefs.edit()
        cursors.forEach { cursor ->
            val type = types.first { it.first == cursor.key }.second
            val nextToken = if (cursor.expired) {
                client.getChangesToken(ChangesTokenRequest(recordTypes = setOf(type)))
            } else {
                cursor.token
            }
            editor.putString("token_${cursor.key}", nextToken)
        }
        editor.putLong("last_success_ms", System.currentTimeMillis())
            .putInt("last_change_count", cursors.sumOf { it.count })
            .remove("last_error")
            .apply()
        Result.success()
    } catch (e: SecurityException) {
        diagnosticsError(applicationContext, "Permesso Health Connect non disponibile")
        Result.success()
    } catch (e: Exception) {
        diagnosticsError(applicationContext, e.javaClass.simpleName)
        Result.retry()
        }
    }

    private suspend fun readChanges(
        client: HealthConnectClient,
        savedToken: String?,
        key: String,
        type: KClass<out Record>,
    ): ChangesCursor? {
        return try {
            var token = savedToken ?: client.getChangesToken(ChangesTokenRequest(recordTypes = setOf(type)))
            if (savedToken == null) return ChangesCursor(key, token, 0, false)
            var count = 0
            var expired = false
            val zone = ZoneId.systemDefault()
            val days = mutableSetOf<LocalDate>()
            var unknown = false
            do {
                val response = client.getChanges(token)
                if (response.changesTokenExpired) {
                    expired = true
                    break
                }
                count += response.changes.size
                for (change in response.changes) {
                    when (change) {
                        is UpsertionChange -> days += recordDays(change.record, zone)
                        is DeletionChange -> unknown = true
                        else -> unknown = true
                    }
                }
                token = response.nextChangesToken
            } while (response.hasMore)
            ChangesCursor(key, token, count, expired, days, unknown)
        } catch (_: SecurityException) {
            null
        }
    }
}

private fun recordDays(record: Record, zone: ZoneId): Set<LocalDate> = when (record) {
    is SleepSessionRecord -> setOf(record.endTime.atZone(zone).toLocalDate())
    is HeartRateVariabilityRmssdRecord -> setOf(record.time.atZone(zone).toLocalDate())
    is RestingHeartRateRecord -> setOf(record.time.atZone(zone).toLocalDate())
    is HeartRateRecord -> SyncPlan.daysTouched(record.startTime, record.endTime, zone)
    is StepsRecord -> SyncPlan.daysTouched(record.startTime, record.endTime, zone)
    is ActiveCaloriesBurnedRecord -> SyncPlan.daysTouched(record.startTime, record.endTime, zone)
    is ExerciseSessionRecord -> SyncPlan.daysTouched(record.startTime, record.endTime, zone)
    else -> emptySet()
}

private fun diagnosticsError(context: Context, error: String) {
    context.getSharedPreferences("pulse_sync", Context.MODE_PRIVATE)
        .edit()
        .putString("last_error", error.take(80))
        .apply()
}
