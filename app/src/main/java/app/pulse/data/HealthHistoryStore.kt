package app.pulse.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Valori di un giorno usati dai grafici. */
data class DailyPoint(
    val date: LocalDate,
    val recovery: Int?,
    val strain: Double,
    val sleepScore: Int?,
    val asleepMin: Int?,
    val hrv: Double?,
    val rhr: Double?,
    val steps: Long,
    val respiratoryRate: Double? = null,
    val skinTempDelta: Double? = null,
    val spo2: Double? = null,
    val napMin: Int = 0,
    val sleepStartMs: Long? = null,
    val sleepEndMs: Long? = null,
) {
    /** Totale descrittivo del giorno (notte più pisolini), solo se c'è una notte: un giorno di soli pisolini falserebbe le medie. */
    fun restMin(): Double? = asleepMin?.takeIf { it > 0 }?.let { (it + napMin).toDouble() }
}

/** Da riga del database ad allenamento mostrabile. */
fun WorkoutEntity.toItem(): WorkoutItem = WorkoutItem(
    id = id,
    title = title,
    start = Instant.ofEpochMilli(startMs),
    end = Instant.ofEpochMilli(endMs),
    avgHr = avgHr,
    maxHr = maxHr,
    strain = strain,
    kcal = kcal,
    type = type,
    source = source,
    strainSource = strainSource,
    distanceM = distanceM,
    elevGainM = elevGainM,
    zones = WorkoutStats.decodeZones(zones),
    route = WorkoutStats.decodeRoute(route),
    routeNeedsConsent = routeNeedsConsent,
)

/** Un allenamento ridotto a ciò che serve per lo storico esteso. */
data class WorkoutDay(val id: String, val date: LocalDate, val minutes: Int, val strain: Double, val startHour: Int = 12)

/** Persistent Health Connect snapshots, workout sessions and sleep stages. */
class HealthHistoryStore(context: Context) {
    private val database = PulseDatabaseProvider.get(context.applicationContext)
    private val dao = database.healthHistoryDao()

    /** [pruneWorkouts] = false per l'importazione storica: non deve cancellare allenamenti di altri giorni. */
    /** Tutti gli allenamenti salvati, dal più recente: per l'elenco oltre gli ultimi 30 giorni. */
    suspend fun allWorkoutItems(): List<WorkoutItem> = dao.allWorkouts().map { it.toItem() }

    suspend fun deleteWorkout(id: String) = dao.deleteWorkoutById(id)

    /**
     * Toglie i giorni completamente vuoti che precedono il primo dato (o il primo allenamento).
     * Ritorna quel primo giorno, null se non c'è ancora nessun dato.
     */
    suspend fun deleteLeadingEmptyDays(): LocalDate? {
        val zone = ZoneId.systemDefault()
        val firstWorkout = dao.allWorkouts().minOfOrNull { it.startMs }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val first = listOfNotNull(dao.firstDailyWithData()?.let(LocalDate::parse), firstWorkout).minOrNull()
        dao.deleteDailyBefore((first ?: LocalDate.now(zone)).toString())
        return first
    }

    /** Tutti gli allenamenti mai salvati, per il grafico dello storico. */
    suspend fun allWorkoutDays(): List<WorkoutDay> = dao.allWorkouts().map {
        val t = java.time.Instant.ofEpochMilli(it.startMs).atZone(java.time.ZoneId.systemDefault())
        WorkoutDay(it.id, t.toLocalDate(), ((it.endMs - it.startMs) / 60_000).toInt(), it.strain, t.hour)
    }

    /** Percorso già salvato (dopo il consenso) di un allenamento, vuoto se non c'è. */
    suspend fun savedRoute(workoutId: String): List<Pair<Double, Double>> =
        dao.workoutsByIds(listOf(workoutId)).firstOrNull()?.let { WorkoutStats.decodeRoute(it.route) }.orEmpty()

    /** Salva il percorso letto dopo il consenso dell'utente. */
    suspend fun saveRoute(workoutId: String, route: List<Pair<Double, Double>>) {
        dao.setWorkoutRoute(workoutId, WorkoutStats.encodeRoute(WorkoutStats.downsample(route, 200)))
    }

    suspend fun saveSnapshot(date: LocalDate, metrics: DayMetrics, pruneWorkouts: Boolean = true) {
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
            respiratoryRate = metrics.respiratoryRate,
            skinTempDelta = metrics.skinTempDelta,
            spo2 = metrics.spo2,
            napMin = metrics.napMin,
        )
        // Un percorso già scaricato non si perde se la nuova lettura non lo ha (serve il consenso per rileggerlo).
        val oldRoutes = if (metrics.workouts.isEmpty()) emptyMap() else dao.workoutsByIds(metrics.workouts.map { it.id }).associate { it.id to it.route }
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
                type = item.type,
                source = item.source,
                strainSource = item.strainSource,
                distanceM = item.distanceM,
                elevGainM = item.elevGainM,
                zones = WorkoutStats.encodeZones(item.zones),
                route = if (item.route.isEmpty()) oldRoutes[item.id].orEmpty() else WorkoutStats.encodeRoute(item.route),
                routeNeedsConsent = item.routeNeedsConsent && item.route.isEmpty() && oldRoutes[item.id].isNullOrEmpty(),
            )
        }
        val allSleep = (metrics.sleepHistoryDetails + listOfNotNull(sleep))
            .distinctBy { it.start to it.end }
        val stages = allSleep.flatMap { summary ->
            val dateForSession = summary.end.atZone(zone).toLocalDate().toString()
            summary.stages.map { item ->
                SleepStageEntity(
                    id = "${item.sessionId}:${item.start.toEpochMilli()}",
                    sessionId = item.sessionId,
                    date = dateForSession,
                    startMs = item.start.toEpochMilli(),
                    endMs = item.end.toEpochMilli(),
                    stage = item.stage,
                )
            }
        }
        database.withTransaction {
            dao.upsertDaily(daily)
            if (workouts.isNotEmpty()) {
                dao.upsertWorkouts(workouts)
                if (pruneWorkouts) {
                    // Rimuove gli allenamenti cancellati da Health Connect dentro l'intervallo letto.
                    // Con una lista vuota non si cancella nulla: un permesso revocato non deve svuotare lo storico.
                    val windowStart = if (workouts.size >= MAX_WORKOUTS_READ) {
                        workouts.minOf { it.startMs }
                    } else {
                        workoutStart(date)
                    }
                    dao.deleteWorkoutsFromExcept(windowStart, workouts.map { it.id })
                }
            }
            if (stages.isNotEmpty()) dao.upsertSleepStages(stages)
        }
    }

    /** Serie giornaliera degli ultimi [days] giorni (solo i giorni con dati), aggiornata in tempo reale. */
    fun observeDaily(days: Int): Flow<List<DailyPoint>> {
        val first = LocalDate.now().minusDays((days - 1).toLong()).toString()
        return dao.observeDailyFrom(first).map { rows ->
            rows.map { r ->
                DailyPoint(
                    date = LocalDate.parse(r.date),
                    recovery = r.recovery,
                    strain = r.strain,
                    sleepScore = r.sleepScore,
                    asleepMin = r.asleepMin,
                    hrv = r.hrv,
                    rhr = r.rhr,
                    steps = r.steps,
                    respiratoryRate = r.respiratoryRate,
                    skinTempDelta = r.skinTempDelta,
                    spo2 = r.spo2,
                    napMin = r.napMin,
                    sleepStartMs = r.sleepStartMs,
                    sleepEndMs = r.sleepEndMs,
                )
            }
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
        val startOfWindow = workoutStart(date)
        val workouts = dao.workoutsFrom(startOfWindow)
        val stages = dao.stagesForDate(date.toString())
        return toMetrics(row, workouts, stages, sleepHistory, date)
    }

    fun observeDay(date: LocalDate, sleepDays: Int = 14): Flow<DayMetrics?> {
        val firstSleepDate = date.minusDays((sleepDays - 1).toLong()).toString()
        return combine(
            dao.observeDay(date.toString()),
            dao.observeWorkoutsFrom(workoutStart(date)),
            dao.observeStagesForDate(date.toString()),
            database.sleepHistoryDao().observeFromDate(firstSleepDate),
        ) { row, workouts, stages, storedSleep ->
            row?.let {
                val historyByDate = storedSleep.associate { entry ->
                    LocalDate.parse(entry.date) to entry.asleepMin
                }
                val history = (sleepDays - 1 downTo 0).map { offset ->
                    val day = date.minusDays(offset.toLong())
                    day to (historyByDate[day] ?: 0)
                }
                toMetrics(it, workouts, stages, history, date)
            }
        }
    }

    private fun toMetrics(
        row: DailyMetricsEntity,
        workouts: List<WorkoutEntity>,
        stages: List<SleepStageEntity>,
        sleepHistory: List<Pair<LocalDate, Int>>,
        date: LocalDate,
    ): DayMetrics {
        val workoutItems = workouts
            .sortedByDescending { it.startMs }
            .take(15)
            .map { it.toItem() }
        val sleep = row.asleepMin?.let { asleep ->
            // Un salvataggio precedente può aver lasciato le fasi di un pisolino nello stesso giorno: restano fuori dalla notte.
            val from = row.sleepStartMs ?: Long.MIN_VALUE
            val to = row.sleepEndMs ?: Long.MAX_VALUE
            val stageItems = stages.filter { it.startMs >= from && it.endMs <= to }.map { stage ->
                SleepStageItem(
                    sessionId = stage.sessionId,
                    start = Instant.ofEpochMilli(stage.startMs),
                    end = Instant.ofEpochMilli(stage.endMs),
                    stage = stage.stage,
                )
            }
            val fallback = date.atStartOfDay(ZoneId.systemDefault()).toInstant()
            SleepSummary(
                start = row.sleepStartMs?.let(Instant::ofEpochMilli) ?: fallback,
                end = row.sleepEndMs?.let(Instant::ofEpochMilli) ?: fallback,
                asleepMin = asleep,
                inBedMin = row.inBedMin ?: asleep,
                deepMin = row.deepMin ?: 0,
                remMin = row.remMin ?: 0,
                lightMin = row.lightMin ?: 0,
                awakeMin = row.awakeMin ?: 0,
                hasStages = row.sleepHasStages,
                score = row.sleepScore ?: 0,
                stages = stageItems,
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
            workouts = workoutItems,
            recoveryCalibrationDays = row.recoveryCalibrationDays,
            napMin = row.napMin,
            respiratoryRate = row.respiratoryRate,
            skinTempDelta = row.skinTempDelta,
            spo2 = row.spo2,
        )
    }

    private fun workoutStart(date: LocalDate): Long =
        date.minusDays(30)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    companion object {
        const val CURRENT_SCORE_VERSION = 2

        /** Numero massimo di allenamenti restituiti da HealthRepository.load. */
        const val MAX_WORKOUTS_READ = 15
    }
}
