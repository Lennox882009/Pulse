package app.pulse.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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

    @Query("SELECT COUNT(*) FROM food_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: FoodEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<FoodEntry>)

    @Query("DELETE FROM food_entries WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [FoodEntry::class], version = 1, exportSchema = false)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun foodEntryDao(): FoodEntryDao
}

/** Diario pasti locale. Importa una sola volta il file JSON delle versioni precedenti. */
class NutritionStore(context: Context) {
    private val appContext = context.applicationContext
    private val database = Room.databaseBuilder(
        appContext,
        PulseDatabase::class.java,
        "pulse.db",
    ).build()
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
