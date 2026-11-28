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
import app.pulse.data.HealthHistoryStore
import app.pulse.data.Prefs
import app.pulse.data.SleepHistoryStore
import java.util.concurrent.TimeUnit
import kotlin.reflect.KClass

private data class ChangesCursor(val key: String, val token: String, val count: Int, val expired: Boolean)

object HealthSyncScheduler {
    private const val WORK_NAME = "pulse-health-connect-periodic-sync"

    suspend fun ensureScheduled(context: Context) {
        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() ?: return
        val supported = runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
        if (!supported) return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrNull() ?: return
        if (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted) return
        val request = PeriodicWorkRequestBuilder<HealthSyncWorker>(6, TimeUnit.HOURS)
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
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

        // Full recent-window read repairs expired cursors and makes updates/deletions idempotent.
        val metrics = repo.load(Prefs(applicationContext))
        SleepHistoryStore(applicationContext).save(metrics.sleepHistory)
        HealthHistoryStore(applicationContext).saveSnapshot(java.time.LocalDate.now(), metrics)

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
            do {
                val response = client.getChanges(token)
                if (response.changesTokenExpired) {
                    expired = true
                    break
                }
                count += response.changes.size
                token = response.nextChangesToken
            } while (response.hasMore)
            ChangesCursor(key, token, count, expired)
        } catch (_: SecurityException) {
            null
        }
    }
}

private fun diagnosticsError(context: Context, error: String) {
    context.getSharedPreferences("pulse_sync", Context.MODE_PRIVATE)
        .edit()
        .putString("last_error", error.take(80))
        .apply()
}
