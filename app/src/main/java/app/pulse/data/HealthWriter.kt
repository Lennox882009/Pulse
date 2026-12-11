package app.pulse.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

/** Cosa Pulse può scrivere su Health Connect, uno per uno. */
enum class HcKind(val label: String) { WORKOUT("Allenamenti aggiunti da Pulse"), WEIGHT("Peso"), WATER("Acqua"), FOOD("Pasti") }

/**
 * Scrive su Health Connect ciò che registri in Pulse e può toglierlo o rinominarlo: Health Connect permette di
 * modificare e cancellare solo i dati scritti dalla stessa app, riconosciuti da un identificatore di Pulse.
 */
class HealthWriter(private val context: Context) {
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    companion object {
        val writePermissions: Set<String> = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(WeightRecord::class),
            HealthPermission.getWritePermission(HydrationRecord::class),
            HealthPermission.getWritePermission(NutritionRecord::class),
        )

        fun permissionFor(kind: HcKind): String = when (kind) {
            HcKind.WORKOUT -> HealthPermission.getWritePermission(ExerciseSessionRecord::class)
            HcKind.WEIGHT -> HealthPermission.getWritePermission(WeightRecord::class)
            HcKind.WATER -> HealthPermission.getWritePermission(HydrationRecord::class)
            HcKind.FOOD -> HealthPermission.getWritePermission(NutritionRecord::class)
        }

        /** Sport che si possono scegliere quando si registra un allenamento a mano, in ordine di probabilità. */
        val sportTypes: List<Pair<String, Int>> = listOf(
            "Basket" to ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL,
            "Corsa" to ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            "Camminata" to ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            "Ciclismo" to ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            "Pesi" to ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            "Calcio" to ExerciseSessionRecord.EXERCISE_TYPE_SOCCER,
            "Tennis" to ExerciseSessionRecord.EXERCISE_TYPE_TENNIS,
            "Pallavolo" to ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL,
            "Nuoto" to ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            "Yoga" to ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
            "HIIT" to ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
        )

        /** Tipo di esercizio dalla parola che usa l'utente ("basket", "corsa"…); allenamento generico se non lo conosco. */
        fun typeFor(word: String?): Int {
            val w = word?.trim()?.lowercase().orEmpty()
            if (w.isEmpty()) return ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
            return sportTypes.firstOrNull { w.contains(it.first.lowercase()) }?.second
                ?: if (w.contains("palestra") || w.contains("pesi")) ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING
                else ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
        }
    }

    suspend fun hasPermission(kind: HcKind): Boolean =
        runCatching { permissionFor(kind) in client.permissionController.getGrantedPermissions() }.getOrDefault(false)

    private fun meta(clientId: String, version: Long = System.currentTimeMillis()) =
        Metadata.manualEntry(clientRecordId = clientId, clientRecordVersion = version)

    private fun offset(t: Instant) = ZoneId.systemDefault().rules.getOffset(t)

    private suspend fun delete(type: KClass<out Record>, clientId: String) {
        client.deleteRecords(type, emptyList(), listOf(clientId))
    }

    // ---- Allenamenti ----

    /** Registra un allenamento; ritorna l'identificatore Pulse usato (serve a rinominarlo o toglierlo). */
    suspend fun writeWorkout(title: String, type: Int, start: Instant, end: Instant, notes: String? = null): String {
        val clientId = "pulse-workout-" + java.util.UUID.randomUUID()
        client.insertRecords(
            listOf(
                ExerciseSessionRecord(
                    startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end),
                    metadata = meta(clientId), exerciseType = type, title = title.ifBlank { null }, notes = notes,
                ),
            ),
        )
        return clientId
    }

    /** Cambia il nome di un allenamento scritto da Pulse; false se non è suo o non esiste più. */
    suspend fun renameWorkout(recordId: String, title: String): Boolean {
        val r = client.readRecord(ExerciseSessionRecord::class, recordId).record
        val clientId = r.metadata.clientRecordId ?: return false
        if (r.metadata.dataOrigin.packageName != context.packageName) return false
        client.insertRecords(
            listOf(
                ExerciseSessionRecord(
                    startTime = r.startTime, startZoneOffset = r.startZoneOffset, endTime = r.endTime, endZoneOffset = r.endZoneOffset,
                    metadata = meta(clientId, maxOf(System.currentTimeMillis(), r.metadata.clientRecordVersion + 1)),
                    exerciseType = r.exerciseType, title = title.ifBlank { null }, notes = r.notes,
                ),
            ),
        )
        return true
    }

    /** Toglie un allenamento scritto da Pulse (Health Connect non lascia toccare quelli delle altre app). */
    suspend fun deleteWorkout(recordId: String): Boolean {
        val r = client.readRecord(ExerciseSessionRecord::class, recordId).record
        if (r.metadata.dataOrigin.packageName != context.packageName) return false
        client.deleteRecords(ExerciseSessionRecord::class, listOf(recordId), emptyList())
        return true
    }

    /** Toglie un allenamento scritto da Pulse partendo dall'identificatore che ha restituito [writeWorkout]. */
    suspend fun deleteWorkoutByClientId(clientId: String) {
        client.deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf(clientId))
    }

    /** Toglie da Health Connect tutto ciò che Pulse ha scritto (Health Connect cancella solo i dati della stessa app). */
    suspend fun deleteEverything() {
        val all = androidx.health.connect.client.time.TimeRangeFilter.before(Instant.now().plusSeconds(86_400L * 366))
        for (t in listOf(ExerciseSessionRecord::class, WeightRecord::class, HydrationRecord::class, NutritionRecord::class)) {
            client.deleteRecords(t, all)
        }
    }

    // ---- Peso, acqua, pasti ----

    suspend fun writeWeight(dateIso: String, kg: Double) {
        val t = java.time.LocalDate.parse(dateIso).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        client.insertRecords(listOf(WeightRecord(time = t, zoneOffset = offset(t), weight = Mass.kilograms(kg), metadata = meta("pulse-weight-$dateIso"))))
    }

    suspend fun deleteWeight(dateIso: String) = delete(WeightRecord::class, "pulse-weight-$dateIso")

    suspend fun writeWater(id: Long, ml: Int, timeMs: Long) {
        val start = Instant.ofEpochMilli(timeMs)
        val end = start.plusSeconds(60)
        client.insertRecords(
            listOf(HydrationRecord(start, offset(start), end, offset(end), Volume.milliliters(ml.toDouble()), meta("pulse-water-$id"))),
        )
    }

    suspend fun deleteWater(id: Long) = delete(HydrationRecord::class, "pulse-water-$id")

    suspend fun writeFood(e: FoodEntry) {
        val start = Instant.ofEpochMilli(e.time)
        val end = start.plusSeconds(60)
        client.insertRecords(
            listOf(
                NutritionRecord(
                    startTime = start, startZoneOffset = offset(start), endTime = end, endZoneOffset = offset(end),
                    metadata = meta("pulse-food-${e.id}"), name = e.name,
                    energy = Energy.kilocalories(e.kcal.toDouble()), protein = Mass.grams(e.protein.toDouble()),
                    totalCarbohydrate = Mass.grams(e.carbs.toDouble()), totalFat = Mass.grams(e.fat.toDouble()),
                ),
            ),
        )
    }

    suspend fun deleteFood(id: Long) = delete(NutritionRecord::class, "pulse-food-$id")
}
