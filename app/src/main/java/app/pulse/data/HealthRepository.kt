package app.pulse.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRouteResult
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
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ElevationGainedRecord::class),
        // Dati in più, solo lettura: per ora solo mostrati in diagnostica, nessun calcolo li usa.
        HealthPermission.getReadPermission(RespiratoryRateRecord::class),
        HealthPermission.getReadPermission(SkinTemperatureRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(Vo2MaxRecord::class),
        HealthPermission.getReadPermission(FloorsClimbedRecord::class),
        HealthPermission.getReadPermission(SpeedRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
        HealthPermission.getReadPermission(LeanBodyMassRecord::class),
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

    /** Segnali secondari della notte: respirazione, scostamento della temperatura cutanea, SpO2. Nulli se non esportati o senza permesso. */
    /** Ultimo VO2 max degli ultimi 90 giorni (data, ml/kg/min); null se il dispositivo non lo dà. */
    suspend fun latestVo2Max(): Pair<Instant, Double>? = runCatching {
        val end = Instant.now()
        readAll<Vo2MaxRecord>(end.minus(java.time.Duration.ofDays(90)), end)
            .filter { it.vo2MillilitersPerMinuteKilogram in 10.0..100.0 }
            .maxByOrNull { it.time }?.let { it.time to it.vo2MillilitersPerMinuteKilogram }
    }.getOrNull()

    /** Calo della FC nel primo minuto dopo la fine dell'allenamento; null se i battiti non bastano. */
    suspend fun heartRecovery(w: WorkoutItem): Int? = runCatching {
        val samples = readAll<HeartRateRecord>(w.end.minusSeconds(60), w.end.plusSeconds(120))
            .flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }
        CardioStats.heartRecovery(samples, w.end)
    }.getOrNull()

    /** Battiti registrati durante un allenamento, per disegnarne l'andamento; vuoto se non ce ne sono. */
    suspend fun workoutHr(w: WorkoutItem): List<Pair<Instant, Int>> = runCatching {
        readAll<HeartRateRecord>(w.start, w.end).flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }
            .filter { !it.first.isBefore(w.start) && !it.first.isAfter(w.end) }
    }.getOrDefault(emptyList())

    /** Misure della notte (FC, HRV, respirazione, SpO2) con i permessi già chiesti; un segnale senza dato resta vuoto. */
    suspend fun nightSeries(sleep: SleepSummary): NightSeries {
        val s = sleep.start
        val e = sleep.end
        fun clean(sig: NightSignal, raw: List<NightPoint>) = NightSeries.clean(sig, raw, s, e)
        val hr = runCatching {
            readAll<HeartRateRecord>(s, e).flatMap { r -> r.samples.map { NightPoint(it.time, it.beatsPerMinute.toDouble()) } }
        }.getOrDefault(emptyList())
        val hrv = hrvNight(s, e)
        val resp = respiration(s, e)
        val spo2 = runCatching { readAll<OxygenSaturationRecord>(s, e).map { NightPoint(it.time, it.percentage.value) } }.getOrDefault(emptyList())
            .ifEmpty { GoogleSpo2.load(context, s, e) }
        return NightSeries(
            mapOf(
                NightSignal.HR to clean(NightSignal.HR, hr),
                // HRV e respirazione sono già filtrate: possono stare poco dopo la fine della notte.
                NightSignal.HRV to hrv,
                NightSignal.RESP to resp,
                NightSignal.SPO2 to clean(NightSignal.SPO2, spo2),
            ),
        )
    }

    /** Riduzione della FC nel sonno rispetto alle ore da sveglio prima: usa i battiti già autorizzati, nessun permesso in più. */
    private suspend fun sleepHrDip(sleep: SleepSummary?): Double? {
        if (sleep == null) return null
        val from = sleep.start.minus(java.time.Duration.ofHours(SleepJudgments.WAKING_HOURS))
        val samples: List<Pair<Instant, Int>> = runCatching {
            readAll<HeartRateRecord>(from, sleep.end).flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }
        }.getOrDefault(emptyList())
        return SleepJudgments.heartDipPct(samples, sleep.start, sleep.end)
    }

    private suspend fun secondarySignals(sleep: SleepSummary?): Triple<Double?, Double?, Double?> {
        // Solo dentro la sessione di sonno: la media del giorno mescolerebbe allenamenti e attività. Senza notte registrata, nessun valore.
        val (start, end) = NightWindow.of(sleep) ?: return Triple(null, null, null)
        val resp = respiration(start, end).map { it.value }
        val temp = runCatching { readAll<SkinTemperatureRecord>(start, end).flatMap { r -> r.deltas.map { it.delta.inCelsius } }.filter { it in -5.0..5.0 } }.getOrDefault(emptyList())
        // Health Connect ha la precedenza; Google Health (se attivato) riempie solo le notti senza misure.
        val spo2 = runCatching { readAll<OxygenSaturationRecord>(start, end).map { it.percentage.value } }.getOrDefault(emptyList())
            .ifEmpty { GoogleSpo2.load(context, start, end).map { it.value } }
            .filter { it in 80.0..100.0 }
        return Triple(resp.takeIf { it.isNotEmpty() }?.average(), temp.takeIf { it.isNotEmpty() }?.average(), spo2.takeIf { it.isNotEmpty() }?.average())
    }

    /** L'HRV di una notte, in ordine di tempo, con la stessa regola del valore del giorno (vedi [HrvNights.night]). */
    private suspend fun hrvNight(start: Instant, end: Instant): List<NightPoint> {
        val raw = runCatching {
            // La fine dell'intervallo di lettura è esclusa: un secondo in più per non perdere la misura scritta lì.
            readAll<HeartRateVariabilityRmssdRecord>(start, NightWindow.afterWake(end).plusSeconds(1))
                .map { NightPoint(it.time, it.heartRateVariabilityMillis) }
        }.getOrDefault(emptyList()).filter { it.value in NightSignal.HRV.min..NightSignal.HRV.max }
        return NightWindow.nightOrWake(raw, { it.time }, start, end).sortedBy { it.time }
    }

    /** La respirazione di una notte, in ordine di tempo (vedi [NightWindow.nightOrWake]). */
    private suspend fun respiration(start: Instant, end: Instant): List<NightPoint> {
        val raw = runCatching {
            // La fine dell'intervallo di lettura è esclusa: un secondo in più per non perdere l'ultima misura.
            readAll<RespiratoryRateRecord>(start, NightWindow.afterWake(end).plusSeconds(1)).map { NightPoint(it.time, it.rate) }
        }.getOrDefault(emptyList()).filter { it.value in NightSignal.RESP.min..NightSignal.RESP.max }
        return NightWindow.nightOrWake(raw, { it.time }, start, end).sortedBy { it.time }
    }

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

    /** Notti e pisolini tra le sessioni di Health Connect; la classificazione è in [SleepSessions]. */
    private suspend fun sleepDays(start: Instant, end: Instant, targetMin: Int, zone: ZoneId, answers: Map<String, String>): SleepDays =
        SleepSessions.byDay(
            readAll<SleepSessionRecord>(start, end).map { r ->
                SleepRec(r.metadata.id, r.startTime, r.endTime, r.stages.map { SleepStageItem(r.metadata.id, it.startTime, it.endTime, it.stage) })
            },
            targetMin, zone, answers,
        )

    private fun exerciseName(type: Int): String = SportNames.name(type)

    private suspend fun distanceOf(s: ExerciseSessionRecord): Double? = try {
        client.aggregate(
            AggregateRequest(
                setOf(DistanceRecord.DISTANCE_TOTAL),
                TimeRangeFilter.between(s.startTime, s.endTime),
                setOf(s.metadata.dataOrigin),
            )
        )[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.takeIf { it > 0.0 }
    } catch (e: Exception) {
        null
    }

    private suspend fun elevationOf(s: ExerciseSessionRecord): Double? = try {
        client.aggregate(
            AggregateRequest(
                setOf(ElevationGainedRecord.ELEVATION_GAINED_TOTAL),
                TimeRangeFilter.between(s.startTime, s.endTime),
                setOf(s.metadata.dataOrigin),
            )
        )[ElevationGainedRecord.ELEVATION_GAINED_TOTAL]?.inMeters?.takeIf { it > 0.0 }
    } catch (e: Exception) {
        null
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

    /** Battito, calorie, zone e sforzo in una fascia oraria qualunque (per allenamenti non registrati dal Fitbit). */
    suspend fun slotStats(start: Instant, end: Instant, maxHr: Int): SlotStats {
        val samples: List<Pair<Instant, Int>> = try {
            HeartRateZones.clip(readAll<HeartRateRecord>(start, end).flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }, start, end)
        } catch (e: Exception) {
            emptyList()
        }
        val bpm = samples.map { it.second }
        return SlotStats(
            avgHr = if (bpm.isNotEmpty()) bpm.average().toInt() else null,
            maxHr = bpm.maxOrNull(),
            samples = bpm.size,
            kcal = activeKcal(start, end),
            zones = if (samples.isNotEmpty()) WorkoutStats.zoneMinutes(samples, maxHr) else null,
            strain = if (samples.isNotEmpty()) Scores.strain(Scores.trimp(samples, maxHr)) else null,
            coverage = MechanicalStrain.coverage(samples.map { it.first }, start, end),
        )
    }

    private suspend fun workoutItem(s: ExerciseSessionRecord, maxHr: Int): WorkoutItem {
        val samples: List<Pair<Instant, Int>> = try {
            HeartRateZones.clip(readAll<HeartRateRecord>(s.startTime, s.endTime).flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }, s.startTime, s.endTime)
        } catch (e: Exception) {
            emptyList()
        }
        val bpm = samples.map { it.second }
        var route: List<Pair<Double, Double>> = emptyList()
        var needsConsent = false
        try {
            when (val r = s.exerciseRouteResult) {
                is ExerciseRouteResult.Data ->
                    route = WorkoutStats.downsample(r.exerciseRoute.route.map { it.latitude to it.longitude }, 200)
                is ExerciseRouteResult.ConsentRequired -> needsConsent = true
                else -> {}
            }
        } catch (e: Exception) {
            // Percorso non leggibile: l'allenamento si importa comunque.
        }
        return WorkoutItem(
            title = s.title ?: exerciseName(s.exerciseType),
            start = s.startTime,
            end = s.endTime,
            avgHr = if (bpm.isNotEmpty()) bpm.average().toInt() else null,
            maxHr = bpm.maxOrNull(),
            strain = Scores.strain(Scores.trimp(samples, maxHr)),
            kcal = activeKcal(s.startTime, s.endTime),
            id = s.metadata.id,
            type = s.exerciseType,
            source = s.metadata.dataOrigin.packageName,
            distanceM = distanceOf(s),
            elevGainM = elevationOf(s),
            zones = if (samples.isNotEmpty()) WorkoutStats.zoneMinutes(samples, maxHr) else null,
            route = route,
            routeNeedsConsent = needsConsent,
        )
    }

    suspend fun load(prefs: Prefs): DayMetrics {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val startToday = today.atStartOfDay(zone).toInstant()
        val start28 = today.minusDays(28).atStartOfDay(zone).toInstant()
        val targetMin = (prefs.sleepTargetH * 60).toInt()

        // --- Sonno (ultimi 28 giorni). Le notti escludono i pisolini, contati a parte ---
        val sleepDays = sleepDays(today.minusDays(28).atStartOfDay(zone).toInstant(), now, targetMin, zone, prefs.sleepGapAnswers)
        val summaries = sleepDays.nights
        // Le domande aperte si salvano: la scheda e la notifica le mostrano anche senza rileggere Health Connect.
        prefs.sleepDoubts = sleepDays.doubts.filter { it.answer == null && !it.date(zone).isBefore(today.minusDays(2)) }
        val sleep = summaries[today]
        val history = (13 downTo 0).map { d ->
            val date = today.minusDays(d.toLong())
            date to (summaries[date]?.asleepMin ?: 0)
        }

        // --- HRV ---
        val hrvRecs = readAll<HeartRateVariabilityRmssdRecord>(start28, now)
        // Solo HRV notturna da sonni di almeno 3 ore (HrvNights): niente HRV di giorno e niente valori ripetuti.
        val hrvPairs = hrvRecs.map { it.time to it.heartRateVariabilityMillis }
        val hrvByDay = HrvNights.byDay(hrvPairs, summaries)
        val hrv: Double? = hrvByDay[today]
        val sick = sickDays()
        val hrvBaseline = HrvBaseline.before(today, hrvByDay.filterKeys { it !in sick })
        val hrvBase: Double? = hrvBaseline.base
        val hrvLogStdDev: Double? = hrvBaseline.sigma

        // --- FC a riposo ---
        val rhrRecs = readAll<RestingHeartRateRecord>(start28, now)
        val rhrByDay = rhrRecs
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .mapValues { e -> Scores.median(e.value.map { it.beatsPerMinute.toDouble() }) ?: 0.0 }
        val rhrPast = rhrByDay.filterKeys { it != today && it !in sick }.values.toList()
        val rhrBase: Double? = if (rhrPast.size >= HealthyNorm.MIN_RHR_DAYS) Scores.median(rhrPast) else null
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

        val recovery = if (calibrationDays >= 7 && HealthyNorm.waiting(today, hrvByDay.keys, rhrByDay.keys, sick) == null) {
            Scores.recovery(hrv, hrvBase, rhr, rhrBase, sleep?.score, hrvLogStdDev)
        } else {
            null
        }

        val sec = secondarySignals(sleep)
        return DayMetrics(
            respiratoryRate = sec.first, skinTempDelta = sec.second, spo2 = sec.third,
            sleepHrDip = sleepHrDip(sleep),
            sleep = sleep,
            sleepHistory = history,
            napMin = sleepDays.napMin[today] ?: 0,
            napOnlyDays = sleepDays.napOnly,
            hrv = hrv,
            hrvNights = hrvBaseline.nights,
            hrvBaselineStatus = hrvBaseline.status,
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

    // ---------- Importazione storica ----------

    fun historyReadFeatureAvailable(): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    suspend fun hasHistoryReadPermission(): Boolean = runCatching {
        HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in
            client.permissionController.getGrantedPermissions()
    }.getOrDefault(false)

    /**
     * Calcola i dati di ogni giorno in [firstDay, lastDay] (tutti prima di oggi) leggendo
     * Health Connect una volta per blocco. Le baseline di ogni giorno usano solo i 28 giorni precedenti.
     */
    private suspend fun sickDays(): SickDays = SickDays(runCatching { HealthIssueRepository(context).all() }.getOrDefault(emptyList()))

    suspend fun loadBlock(prefs: Prefs, firstDay: LocalDate, lastDay: LocalDate): List<Pair<LocalDate, DayMetrics>> {
        val zone = ZoneId.systemDefault()
        val readStart = firstDay.minusDays(Baselines.WINDOW_DAYS).atStartOfDay(zone).toInstant()
        val readEnd = lastDay.plusDays(1).atStartOfDay(zone).toInstant()
        val targetMin = (prefs.sleepTargetH * 60).toInt()

        // Il sonno si legge fino a mezzogiorno del giorno dopo: un pezzo prima di mezzanotte appartiene alla notte che segue.
        val sleepDays = sleepDays(readStart, readEnd.plus(Duration.ofHours(12)), targetMin, zone, prefs.sleepGapAnswers)
        val summaries = sleepDays.nights
        val hrvRecs = readAll<HeartRateVariabilityRmssdRecord>(readStart, readEnd)
        val hrvByDay = HrvNights.byDay(hrvRecs.map { it.time to it.heartRateVariabilityMillis }, summaries)
        val rhrByDay = readAll<RestingHeartRateRecord>(readStart, readEnd)
            .groupBy { it.time.atZone(zone).toLocalDate() }
            .mapValues { e -> Scores.median(e.value.map { it.beatsPerMinute.toDouble() }) ?: 0.0 }
        val sessionsByDay = readAll<ExerciseSessionRecord>(firstDay.atStartOfDay(zone).toInstant(), readEnd)
            .groupBy { it.startTime.atZone(zone).toLocalDate() }

        val sick = sickDays()
        val out = mutableListOf<Pair<LocalDate, DayMetrics>>()
        var day = firstDay
        while (!day.isAfter(lastDay)) {
            val dayStart = day.atStartOfDay(zone).toInstant()
            val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()
            val sleep = summaries[day]
            val base = Baselines.forDate(day, hrvByDay, rhrByDay, summaries.keys, sick)

            val hrv: Double? = hrvByDay[day]

            val hrStart = if (sleep != null && sleep.start.isBefore(dayStart)) sleep.start else dayStart
            val hrSamples: List<Pair<Instant, Int>> = readAll<HeartRateRecord>(hrStart, dayEnd)
                .flatMap { r -> r.samples.map { it.time to it.beatsPerMinute.toInt() } }

            var rhr: Double? = rhrByDay[day]
            if (rhr == null && sleep != null) {
                val night = hrSamples
                    .filter { !it.first.isBefore(sleep.start) && !it.first.isAfter(sleep.end) }
                    .map { it.second }
                    .sorted()
                if (night.size >= 10) rhr = night[(night.size * 0.05).toInt()].toDouble()
            }

            val strain = Scores.strain(
                Scores.trimp(hrSamples.filter { !it.first.isBefore(dayStart) && it.first.isBefore(dayEnd) }, prefs.maxHr)
            )
            val steps: Long = try {
                client.aggregate(
                    AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(dayStart, dayEnd))
                )[StepsRecord.COUNT_TOTAL] ?: 0L
            } catch (e: Exception) {
                0L
            }
            val workouts = (sessionsByDay[day] ?: emptyList())
                .sortedByDescending { it.startTime }
                .map { workoutItem(it, prefs.maxHr) }
            val recovery = if (base.calibrationDays >= 7 && HealthyNorm.waiting(day, hrvByDay.keys, rhrByDay.keys, sick) == null) {
                Scores.recovery(hrv, base.hrvBase, rhr, base.rhrBase, sleep?.score, base.hrvLogStdDev)
            } else {
                null
            }
            val sec = secondarySignals(sleep)
            out += day to DayMetrics(
                respiratoryRate = sec.first, skinTempDelta = sec.second, spo2 = sec.third,
                // solo per gli ultimi giorni: una lettura in più per ogni notte rallenterebbe l'import dello storico
                sleepHrDip = if (!day.isBefore(LocalDate.now().minusDays(14))) sleepHrDip(sleep) else null,
                sleep = sleep,
                sleepHistory = emptyList(),
                napMin = sleepDays.napMin[day] ?: 0,
                hrv = hrv,
                hrvNights = base.hrvNights,
                hrvBaselineStatus = base.hrvStatus,
                hrvBase = base.hrvBase,
                rhr = rhr,
                rhrBase = base.rhrBase,
                steps = steps,
                activeKcal = activeKcal(dayStart, dayEnd) ?: 0,
                strain = strain,
                recovery = recovery,
                workouts = workouts,
                recoveryCalibrationDays = base.calibrationDays.coerceAtMost(7),
            )
            day = day.plusDays(1)
        }
        return out
    }

    /** Testo di diagnostica: cosa c'è davvero in Health Connect (solo conteggi, nessun dato personale). */
    suspend fun diagnostics(): String {
        val zone = ZoneId.systemDefault()
        val end = Instant.now()
        val start30 = LocalDate.now(zone).minusDays(30).atStartOfDay(zone).toInstant()
        val start1 = end.minus(Duration.ofHours(24))
        val lines = mutableListOf<String>()
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        lines += "Permessi concessi: ${permissions.count { it in granted }} di ${permissions.size}"
        lines += "Lettura in background: " + (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted)
        lines += "Lettura oltre 30 giorni: " + (HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted)
        runCatching {
            val sleep = readAll<SleepSessionRecord>(start30, end)
            val withStages = sleep.count { it.stages.isNotEmpty() }
            lines += "Sonno (30 g): ${sleep.size} sessioni, ${withStages} con fasi"
            sleep.minByOrNull { it.startTime }?.let { lines += "Sonno più vecchio: ${it.startTime.atZone(zone).toLocalDate()}" }
        }.onFailure { lines += "Sonno: errore ${it.javaClass.simpleName}" }
        runCatching {
            val hrv = readAll<HeartRateVariabilityRmssdRecord>(start30, end)
            lines += "HRV (30 g): ${hrv.size} misure, ${hrv.map { it.time.atZone(zone).toLocalDate() }.toSet().size} giorni"
        }.onFailure { lines += "HRV: errore ${it.javaClass.simpleName}" }
        runCatching {
            val rhr = readAll<RestingHeartRateRecord>(start30, end)
            lines += "FC a riposo (30 g): ${rhr.size} misure, ${rhr.map { it.time.atZone(zone).toLocalDate() }.toSet().size} giorni"
        }.onFailure { lines += "FC a riposo: errore ${it.javaClass.simpleName}" }
        runCatching {
            val hr = readAll<HeartRateRecord>(start1, end)
            lines += "Battito (24 h): ${hr.sumOf { it.samples.size }} campioni"
        }.onFailure { lines += "Battito: errore ${it.javaClass.simpleName}" }
        runCatching {
            val ex = readAll<ExerciseSessionRecord>(start30, end)
            lines += "Allenamenti (30 g): ${ex.size}"
        }.onFailure { lines += "Allenamenti: errore ${it.javaClass.simpleName}" }
        runCatching {
            val total = client.aggregate(
                AggregateRequest(
                    setOf(StepsRecord.COUNT_TOTAL),
                    TimeRangeFilter.between(LocalDate.now(zone).atStartOfDay(zone).toInstant(), end),
                ),
            )[StepsRecord.COUNT_TOTAL]
            lines += "Passi oggi: ${total ?: "nessun dato"}"
        }.onFailure { lines += "Passi oggi: errore ${it.javaClass.simpleName}" }
        runCatching {
            val from = end.minus(Duration.ofDays(7))
            val hrv = readAll<HeartRateVariabilityRmssdRecord>(from, end)
            val nights = readAll<SleepSessionRecord>(from, end)
                .filter { Duration.between(it.startTime, it.endTime).toMinutes() >= HrvNights.MIN_SLEEP_MIN }
                .sortedByDescending { it.endTime }.take(5)
            lines += "HRV notte per notte (minuti dal risveglio, negativo = nel sonno):"
            nights.forEach { n ->
                val near = hrv.filter { it.time >= n.startTime && it.time <= NightWindow.afterWake(n.endTime) }
                val last = near.maxByOrNull { it.time }?.let { Duration.between(n.endTime, it.time).toMinutes() }
                lines += "  ${n.endTime.atZone(zone).toLocalDate()}: ${near.size} misure" + (last?.let { ", ultima a $it" } ?: "")
            }
        }.onFailure { lines += "HRV notte per notte: errore ${it.javaClass.simpleName}" }
        lines += "Dati in più (30 g):"
        suspend fun <T : Record> probe(name: String, perm: String, read: suspend () -> List<T>, at: (T) -> Instant) {
            if (perm !in granted) { lines += "  $name: permesso non concesso"; return }
            runCatching {
                val r = read()
                lines += if (r.isEmpty()) "  $name: nessun dato" else "  $name: ${r.size} misure, ultimo ${r.maxOf(at).atZone(zone).toLocalDate()}"
            }.onFailure { lines += "  $name: errore ${it.javaClass.simpleName}" }
        }
        probe("Frequenza respiratoria", HealthPermission.getReadPermission(RespiratoryRateRecord::class), { readAll<RespiratoryRateRecord>(start30, end) }) { it.time }
        probe("Temperatura cutanea", HealthPermission.getReadPermission(SkinTemperatureRecord::class), { readAll<SkinTemperatureRecord>(start30, end) }) { it.endTime }
        probe("Saturazione di ossigeno", HealthPermission.getReadPermission(OxygenSaturationRecord::class), { readAll<OxygenSaturationRecord>(start30, end) }) { it.time }
        probe("Calorie totali", HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class), { readAll<TotalCaloriesBurnedRecord>(start1, end) }) { it.endTime }
        probe("VO2max", HealthPermission.getReadPermission(Vo2MaxRecord::class), { readAll<Vo2MaxRecord>(start30, end) }) { it.time }
        probe("Piani saliti", HealthPermission.getReadPermission(FloorsClimbedRecord::class), { readAll<FloorsClimbedRecord>(start1, end) }) { it.endTime }
        probe("Velocità", HealthPermission.getReadPermission(SpeedRecord::class), { readAll<SpeedRecord>(start1, end) }) { it.endTime }
        probe("Massa grassa", HealthPermission.getReadPermission(BodyFatRecord::class), { readAll<BodyFatRecord>(start30, end) }) { it.time }
        probe("Massa magra", HealthPermission.getReadPermission(LeanBodyMassRecord::class), { readAll<LeanBodyMassRecord>(start30, end) }) { it.time }
        lines += "Ultimi 7 giorni (record letti):"
        val start7 = end.minus(Duration.ofDays(7))
        suspend fun count(name: String, read: suspend () -> Int) {
            lines += "  $name: " + (runCatching { read().toString() }.getOrElse { "errore ${it.javaClass.simpleName}" })
        }
        count("Battito") { readAll<HeartRateRecord>(start7, end).sumOf { it.samples.size } }
        count("Frequenza a riposo") { readAll<RestingHeartRateRecord>(start7, end).size }
        count("HRV (RMSSD)") { readAll<HeartRateVariabilityRmssdRecord>(start7, end).size }
        count("Sonno") { readAll<SleepSessionRecord>(start7, end).size }
        count("Frequenza respiratoria") { readAll<RespiratoryRateRecord>(start7, end).size }
        count("Temperatura cutanea") { readAll<SkinTemperatureRecord>(start7, end).size }
        count("Saturazione di ossigeno") { readAll<OxygenSaturationRecord>(start7, end).size }
        count("Allenamenti") { readAll<ExerciseSessionRecord>(start7, end).size }
        return lines.joinToString("\n")
    }
}
