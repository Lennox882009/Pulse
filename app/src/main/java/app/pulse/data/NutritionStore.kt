package app.pulse.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Entity(tableName = "food_entries")
data class FoodEntry(
    @PrimaryKey val id: Long,
    val name: String,
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val time: Long,
)

@Dao
interface FoodEntryDao {
    @Query("SELECT * FROM food_entries ORDER BY time DESC")
    suspend fun all(): List<FoodEntry>

    @Query("SELECT * FROM food_entries ORDER BY time DESC")
    fun observeAll(): Flow<List<FoodEntry>>

    @Query("SELECT COUNT(*) FROM food_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: FoodEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<FoodEntry>)

    @Query("DELETE FROM food_entries WHERE id = :id")
    suspend fun delete(id: Long)
}

@Entity(tableName = "sleep_history")
data class SleepHistoryEntry(
    @PrimaryKey val date: String,
    val asleepMin: Int,
)

@Dao
interface SleepHistoryDao {
    @Query("SELECT * FROM sleep_history WHERE date >= :fromDate ORDER BY date ASC")
    suspend fun fromDate(fromDate: String): List<SleepHistoryEntry>

    @Query("SELECT * FROM sleep_history WHERE date >= :fromDate ORDER BY date ASC")
    fun observeFromDate(fromDate: String): Flow<List<SleepHistoryEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<SleepHistoryEntry>)

    @Query("DELETE FROM sleep_history WHERE date IN (:dates)")
    suspend fun delete(dates: List<String>)
}

@Entity(tableName = "daily_metrics")
data class DailyMetricsEntity(
    @PrimaryKey val date: String,
    val recovery: Int?,
    val strain: Double,
    val sleepScore: Int?,
    val sleepStartMs: Long?,
    val sleepEndMs: Long?,
    val sleepHasStages: Boolean,
    val asleepMin: Int?,
    val inBedMin: Int?,
    val deepMin: Int?,
    val remMin: Int?,
    val lightMin: Int?,
    val awakeMin: Int?,
    val hrv: Double?,
    val hrvBase: Double?,
    val rhr: Double?,
    val rhrBase: Double?,
    val steps: Long,
    val activeKcal: Int,
    val scoreVersion: Int,
    val updatedAt: Long,
    val recoveryCalibrationDays: Int,
    val respiratoryRate: Double? = null,
    val skinTempDelta: Double? = null,
    val spo2: Double? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val napMin: Int = 0,
)

@Entity(tableName = "workouts", indices = [Index(value = ["startMs"])])
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val avgHr: Int?,
    val maxHr: Int?,
    val strain: Double,
    val kcal: Int?,
    val type: Int = 0,
    val source: String = "",
    val distanceM: Double? = null,
    val elevGainM: Double? = null,
    val zones: String = "",
    val route: String = "",
    val routeNeedsConsent: Boolean = false,
    /** Come è stato calcolato lo sforzo dei pesi di Hevy (vedi MechanicalStrain); nullo per gli altri. */
    val strainSource: String? = null,
)

/** Un allenamento di Hevy per intero (esercizi e serie in JSON); la riga "workouts" con id "hevy-<id>" è la sua voce nell'elenco. */
@Entity(tableName = "hevy_workouts")
data class HevyWorkoutRow(@PrimaryKey val id: String, val json: String, val updatedMs: Long, val startMs: Long)

@Entity(tableName = "hevy_templates")
data class HevyTemplateRow(
    @PrimaryKey val id: String, val title: String, val type: String, val primaryMuscle: String, val secondary: String, val equipment: String,
)

@Dao
interface HevyDao {
    @Query("SELECT * FROM hevy_workouts ORDER BY startMs DESC")
    suspend fun workouts(): List<HevyWorkoutRow>

    @Query("SELECT * FROM hevy_workouts WHERE id = :id")
    suspend fun workout(id: String): HevyWorkoutRow?

    @Query("SELECT id FROM hevy_workouts")
    suspend fun workoutIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkouts(rows: List<HevyWorkoutRow>)

    @Query("DELETE FROM hevy_workouts WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkoutEntry(id: String)

    @Query("SELECT * FROM hevy_templates")
    suspend fun templates(): List<HevyTemplateRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(rows: List<HevyTemplateRow>)

    @Query("DELETE FROM hevy_workouts")
    suspend fun clearWorkouts()

    @Query("DELETE FROM hevy_templates")
    suspend fun clearTemplates()

    @Query("DELETE FROM workouts WHERE source = 'hevy'")
    suspend fun clearWorkoutEntries()
}

@Entity(tableName = "sleep_stages", indices = [Index(value = ["date", "startMs"])])
data class SleepStageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val date: String,
    val startMs: Long,
    val endMs: Long,
    val stage: Int,
)

@Dao
interface HealthHistoryDao {
    /** Il primo giorno che contiene almeno un dato. */
    @Query(
        "SELECT MIN(date) FROM daily_metrics WHERE recovery IS NOT NULL OR strain > 0 OR sleepScore IS NOT NULL " +
            "OR asleepMin IS NOT NULL OR hrv IS NOT NULL OR rhr IS NOT NULL OR steps > 0 OR activeKcal > 0 OR napMin > 0 " +
            "OR respiratoryRate IS NOT NULL OR skinTempDelta IS NOT NULL OR spo2 IS NOT NULL",
    )
    suspend fun firstDailyWithData(): String?

    @Query("DELETE FROM daily_metrics WHERE date < :date")
    suspend fun deleteDailyBefore(date: String)

    @Query("SELECT * FROM daily_metrics WHERE date = :date")
    suspend fun day(date: String): DailyMetricsEntity?

    @Query("SELECT * FROM daily_metrics WHERE date = :date")
    fun observeDay(date: String): Flow<DailyMetricsEntity?>

    @Query("SELECT updatedAt FROM daily_metrics WHERE date = :date")
    suspend fun updatedAt(date: String): Long?

    @Query("SELECT * FROM daily_metrics WHERE date >= :fromDate ORDER BY date ASC")
    fun observeDailyFrom(fromDate: String): Flow<List<DailyMetricsEntity>>

    @Query("SELECT * FROM workouts WHERE startMs >= :fromMs ORDER BY startMs DESC")
    suspend fun workoutsFrom(fromMs: Long): List<WorkoutEntity>

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkoutById(id: String)

    @Query("SELECT * FROM workouts ORDER BY startMs DESC")
    suspend fun allWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE startMs >= :fromMs ORDER BY startMs DESC")
    fun observeWorkoutsFrom(fromMs: Long): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM sleep_stages WHERE date = :date ORDER BY startMs ASC")
    suspend fun stagesForDate(date: String): List<SleepStageEntity>

    @Query("SELECT * FROM sleep_stages WHERE date = :date ORDER BY startMs ASC")
    fun observeStagesForDate(date: String): Flow<List<SleepStageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaily(entry: DailyMetricsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkouts(entries: List<WorkoutEntity>)

    @Query("SELECT * FROM workouts WHERE id IN (:ids)")
    suspend fun workoutsByIds(ids: List<String>): List<WorkoutEntity>

    @Query("UPDATE workouts SET route = :route, routeNeedsConsent = 0 WHERE id = :id")
    suspend fun setWorkoutRoute(id: String, route: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSleepStages(entries: List<SleepStageEntity>)

    @Query("DELETE FROM workouts WHERE startMs >= :fromMs AND source != 'hevy' AND id NOT IN (:keepIds)")
    suspend fun deleteWorkoutsFromExcept(fromMs: Long, keepIds: List<String>)
}

/** Acqua (ml) e caffeina (mg) bevute: una riga per ogni registrazione. */
@Entity(tableName = "intake_entries", indices = [Index(value = ["time"])])
data class IntakeEntry(
    @PrimaryKey val id: Long,
    val kind: String, // "acqua" oppure "caffeina"
    val amount: Int,
    val label: String,
    val time: Long,
)

@Dao
interface IntakeDao {
    @Query("SELECT * FROM intake_entries WHERE time >= :fromMs ORDER BY time DESC")
    fun observeFrom(fromMs: Long): Flow<List<IntakeEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: IntakeEntry)

    @Query("DELETE FROM intake_entries WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Voto 1-5 su un allenamento, con lo sforzo standard di allora (serve a calibrare la scala personale). */
@Entity(tableName = "workout_ratings")
data class WorkoutRating(
    @PrimaryKey val workoutId: String,
    val rating: Int,
    val note: String,
    val strain: Double,
    val title: String,
    val time: Long,
)

/** Voto 1-5 su "come mi sento" di un mattino, con il Recupero standard di quel giorno. */
@Entity(tableName = "morning_ratings")
data class MorningRating(
    @PrimaryKey val date: String,
    val rating: Int,
    val note: String,
    val recovery: Int?,
)

@Dao
interface RatingDao {
    @Query("SELECT * FROM workout_ratings ORDER BY time DESC")
    fun observeWorkout(): Flow<List<WorkoutRating>>

    @Query("SELECT * FROM morning_ratings ORDER BY date DESC")
    fun observeMorning(): Flow<List<MorningRating>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(r: WorkoutRating)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMorning(r: MorningRating)

    @Query("DELETE FROM workout_ratings WHERE workoutId = :id")
    suspend fun deleteWorkout(id: String)

    @Query("DELETE FROM workout_ratings")
    suspend fun clearWorkout()

    @Query("DELETE FROM morning_ratings")
    suspend fun clearMorning()
}

/** Peso: un valore al giorno (registrarlo di nuovo nello stesso giorno lo sostituisce). */
@Entity(tableName = "weight_entries")
data class WeightEntry(
    @PrimaryKey val date: String,
    val kg: Double,
)

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_entries ORDER BY date ASC")
    fun observeAll(): Flow<List<WeightEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WeightEntry)

    @Query("DELETE FROM weight_entries WHERE date = :date")
    suspend fun delete(date: String)
}

@Database(
    entities = [
        IntakeEntry::class,
        WeightEntry::class,
        WorkoutRating::class,
        MorningRating::class,
        FoodEntry::class,
        SleepHistoryEntry::class,
        DailyMetricsEntity::class,
        WorkoutEntity::class,
        SleepStageEntity::class,
        ChatThread::class,
        ChatMessageRow::class,
        HevyWorkoutRow::class,
        HevyTemplateRow::class,
        HealthIssue::class,
        PainLog::class,
        RecoverySession::class,
        FeedbackItemEntity::class,
        FeedbackDailyBudgetEntity::class,
        DiaryDayFlag::class,
    ],
    version = 12,
    exportSchema = true,
)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun foodEntryDao(): FoodEntryDao
    abstract fun sleepHistoryDao(): SleepHistoryDao
    abstract fun healthHistoryDao(): HealthHistoryDao
    abstract fun intakeDao(): IntakeDao
    abstract fun weightDao(): WeightDao
    abstract fun ratingDao(): RatingDao
    abstract fun chatDao(): ChatDao
    abstract fun hevyDao(): HevyDao
    abstract fun healthIssueDao(): HealthIssueDao
    abstract fun painLogDao(): PainLogDao
    abstract fun recoverySessionDao(): RecoverySessionDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun diaryFlagDao(): DiaryFlagDao
}

/** Accesso di sola lettura ai pasti per il report (senza passare dal repository dell'interfaccia). */
internal object PulseDatabaseProviderAccess {
    suspend fun foods(context: Context): List<FoodEntry> = PulseDatabaseProvider.get(context).foodEntryDao().all()
}

internal object PulseDatabaseProvider {
    @Volatile private var instance: PulseDatabase? = null

    fun close() = synchronized(this) { instance?.close(); instance = null }

    fun get(context: Context): PulseDatabase = instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(context, PulseDatabase::class.java, "pulse.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
            .build()
            .also { instance = it }
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS sleep_history (" +
                    "date TEXT NOT NULL PRIMARY KEY, " +
                    "asleepMin INTEGER NOT NULL)",
            )
        }
    }

    /** Minuti di pisolino separati da quelli della notte. */
    private val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) = NapSql.migrate(db)
    }

    /** Coda del feedback (domande, scadenze e tempo dedicato ogni giorno). SQL in FeedbackSql, verificato in CI contro lo schema di Room. */
    private val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            FeedbackSql.migrate(db)
            SensorSql.migrate(db)
            DiarySql.migrate(db)
        }
    }

    /** Salute e Recupero: malanni, diario del dolore e sessioni di recupero. */
    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS health_issues (id INTEGER NOT NULL PRIMARY KEY, type TEXT NOT NULL, title TEXT NOT NULL, " +
                    "zones TEXT NOT NULL, side TEXT NOT NULL, severity INTEGER NOT NULL, startDate TEXT NOT NULL, plannedDays INTEGER NOT NULL, " +
                    "durationSource TEXT NOT NULL, coachEstimateDays INTEGER, status TEXT NOT NULL, notes TEXT NOT NULL, closedDate TEXT, " +
                    "reopenedCount INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_health_issues_status ON health_issues(status)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_health_issues_startDate ON health_issues(startDate)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS pain_logs (id INTEGER NOT NULL PRIMARY KEY, issueId INTEGER NOT NULL, date TEXT NOT NULL, " +
                    "pain INTEGER NOT NULL, note TEXT NOT NULL, time INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_pain_logs_issueId_date ON pain_logs(issueId, date)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS recovery_sessions (id INTEGER NOT NULL PRIMARY KEY, type TEXT NOT NULL, startMs INTEGER NOT NULL, " +
                    "durationMin INTEGER NOT NULL, zones TEXT NOT NULL, notes TEXT NOT NULL, source TEXT NOT NULL, externalId TEXT)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_recovery_sessions_startMs ON recovery_sessions(startMs)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_recovery_sessions_externalId ON recovery_sessions(externalId)")
        }
    }

    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS hevy_workouts (id TEXT NOT NULL PRIMARY KEY, json TEXT NOT NULL, updatedMs INTEGER NOT NULL, startMs INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS hevy_templates (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, type TEXT NOT NULL, primaryMuscle TEXT NOT NULL, secondary TEXT NOT NULL, equipment TEXT NOT NULL)")
        }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE workouts ADD COLUMN type INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE workouts ADD COLUMN source TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE workouts ADD COLUMN distanceM REAL")
            db.execSQL("ALTER TABLE workouts ADD COLUMN elevGainM REAL")
            db.execSQL("ALTER TABLE workouts ADD COLUMN zones TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE workouts ADD COLUMN route TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE workouts ADD COLUMN routeNeedsConsent INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE chat_messages ADD COLUMN thumbs TEXT NOT NULL DEFAULT ''")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS chat_threads (id INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_threads_updatedAt ON chat_threads(updatedAt)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS chat_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, threadId INTEGER NOT NULL, pos INTEGER NOT NULL, " +
                    "role TEXT NOT NULL, text TEXT NOT NULL, error INTEGER NOT NULL, actionsJson TEXT NOT NULL, modelLabel TEXT, modelId TEXT)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_threadId ON chat_messages(threadId)")
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS workout_ratings (workoutId TEXT NOT NULL PRIMARY KEY, rating INTEGER NOT NULL, " +
                    "note TEXT NOT NULL, strain REAL NOT NULL, title TEXT NOT NULL, time INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS morning_ratings (date TEXT NOT NULL PRIMARY KEY, rating INTEGER NOT NULL, " +
                    "note TEXT NOT NULL, recovery INTEGER)",
            )
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS intake_entries (" +
                    "id INTEGER NOT NULL PRIMARY KEY, kind TEXT NOT NULL, amount INTEGER NOT NULL, " +
                    "label TEXT NOT NULL, time INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_intake_entries_time ON intake_entries(time)")
            db.execSQL("CREATE TABLE IF NOT EXISTS weight_entries (date TEXT NOT NULL PRIMARY KEY, kg REAL NOT NULL)")
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS daily_metrics (" +
                    "date TEXT NOT NULL PRIMARY KEY, recovery INTEGER, strain REAL NOT NULL, " +
                    "sleepScore INTEGER, sleepStartMs INTEGER, sleepEndMs INTEGER, sleepHasStages INTEGER NOT NULL, " +
                    "asleepMin INTEGER, inBedMin INTEGER, deepMin INTEGER, " +
                    "remMin INTEGER, lightMin INTEGER, awakeMin INTEGER, hrv REAL, rhr REAL, " +
                    "hrvBase REAL, rhrBase REAL, steps INTEGER NOT NULL, activeKcal INTEGER NOT NULL, scoreVersion INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL, recoveryCalibrationDays INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS workouts ("+
                    "id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, startMs INTEGER NOT NULL, " +
                    "endMs INTEGER NOT NULL, avgHr INTEGER, maxHr INTEGER, strain REAL NOT NULL, kcal INTEGER)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_workouts_startMs ON workouts(startMs)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS sleep_stages (" +
                    "id TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, date TEXT NOT NULL, " +
                    "startMs INTEGER NOT NULL, endMs INTEGER NOT NULL, stage INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_sleep_stages_date_startMs ON sleep_stages(date, startMs)")
        }
    }
}

/** Diario pasti locale. Importa una sola volta il file JSON delle versioni precedenti. */
class NutritionStore(context: Context) {
    private val appContext = context.applicationContext
    private val database = PulseDatabaseProvider.get(appContext)
    private val dao = database.foodEntryDao()
    private val migrationMutex = Mutex()
    private val migrationPrefs = appContext.getSharedPreferences("pulse_migrations", Context.MODE_PRIVATE)
    private val legacyFile = File(appContext.filesDir, "nutrition.json")

    suspend fun migrateLegacyDataIfNeeded() = migrationMutex.withLock {
        if (migrationPrefs.getBoolean("nutrition_json_imported", false)) return@withLock
        val entries = readLegacyFile()
        database.withTransaction {
            if (dao.count() == 0 && entries.isNotEmpty()) dao.insertAll(entries)
        }
        migrationPrefs.edit().putBoolean("nutrition_json_imported", true).apply()
    }

    private fun readLegacyFile(): List<FoodEntry> = try {
        if (!legacyFile.exists()) {
            emptyList()
        } else {
            val arr = JSONArray(legacyFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FoodEntry(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    kcal = o.getInt("kcal"),
                    protein = o.getInt("protein"),
                    carbs = o.getInt("carbs"),
                    fat = o.getInt("fat"),
                    time = o.getLong("time"),
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun observeAll(): Flow<List<FoodEntry>> = dao.observeAll()

    suspend fun all(): List<FoodEntry> {
        migrateLegacyDataIfNeeded()
        return dao.all()
    }

    suspend fun add(entry: FoodEntry): List<FoodEntry> {
        migrateLegacyDataIfNeeded()
        dao.insert(entry)
        return dao.all()
    }

    suspend fun remove(id: Long): List<FoodEntry> {
        migrateLegacyDataIfNeeded()
        dao.delete(id)
        return dao.all()
    }
}


/** Storico locale del sonno letto da Health Connect e conservato in Room. */
class SleepHistoryStore(context: Context) {
    private val dao = PulseDatabaseProvider.get(context.applicationContext).sleepHistoryDao()

    /** [napOnly] sono giorni senza notte: un eventuale pisolino salvato prima come notte viene tolto. */
    suspend fun save(history: List<Pair<java.time.LocalDate, Int>>, napOnly: Set<java.time.LocalDate> = emptySet()) {
        if (napOnly.isNotEmpty()) dao.delete(napOnly.map { it.toString() })
        val entries = history
            .filter { it.second > 0 }
            .map { (date, minutes) -> SleepHistoryEntry(date.toString(), minutes) }
        if (entries.isNotEmpty()) dao.upsertAll(entries)
    }

    fun observeRecent(days: Int = 14): Flow<List<Pair<java.time.LocalDate, Int>>> {
        val today = java.time.LocalDate.now()
        val firstDay = today.minusDays((days - 1).toLong())
        return dao.observeFromDate(firstDay.toString()).map { stored ->
            val byDate = stored.associate { entry ->
                java.time.LocalDate.parse(entry.date) to entry.asleepMin
            }
            (days - 1 downTo 0).map { offset ->
                val date = today.minusDays(offset.toLong())
                date to (byDate[date] ?: 0)
            }
        }
    }

    suspend fun recent(days: Int = 14): List<Pair<java.time.LocalDate, Int>> {
        val today = java.time.LocalDate.now()
        val firstDay = today.minusDays((days - 1).toLong())
        val stored = dao.fromDate(firstDay.toString()).associate { entry ->
            java.time.LocalDate.parse(entry.date) to entry.asleepMin
        }
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            date to (stored[date] ?: 0)
        }
    }
}

/** Segnali secondari del giorno (respirazione, scostamento della temperatura cutanea, SpO2): colonne nulle se non esportati. */
object SensorSql {
    val ADD_COLUMNS = listOf(
        "ALTER TABLE `daily_metrics` ADD COLUMN `respiratoryRate` REAL",
        "ALTER TABLE `daily_metrics` ADD COLUMN `skinTempDelta` REAL",
        "ALTER TABLE `daily_metrics` ADD COLUMN `spo2` REAL",
        "ALTER TABLE `workouts` ADD COLUMN `strainSource` TEXT",
    )

    fun migrate(db: SupportSQLiteDatabase) = ADD_COLUMNS.forEach { db.execSQL(it) }
}

object NapSql {
    const val ADD_COLUMN = "ALTER TABLE `daily_metrics` ADD COLUMN `napMin` INTEGER NOT NULL DEFAULT 0"

    fun migrate(db: SupportSQLiteDatabase) = db.execSQL(ADD_COLUMN)
}
