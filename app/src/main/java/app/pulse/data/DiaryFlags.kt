package app.pulse.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Segno dell'utente su un giorno di diario: «completo» o «incompleto». Senza segno decide il calcolo (vedi NutritionTrend). */
@Entity(tableName = "diary_day_flags")
data class DiaryDayFlag(@PrimaryKey val date: String, val status: String)

object DiaryStatus {
    const val COMPLETE = "COMPLETE"
    const val INCOMPLETE = "INCOMPLETE"
}

@Dao
interface DiaryFlagDao {
    @Query("SELECT * FROM diary_day_flags")
    fun observeAll(): Flow<List<DiaryDayFlag>>

    @Upsert
    suspend fun upsert(flag: DiaryDayFlag)

    @Query("DELETE FROM diary_day_flags WHERE date = :date")
    suspend fun delete(date: String)
}

/** SQL scritto a mano per la migrazione, verificato in CI contro lo schema esportato da Room. */
internal object DiarySql {
    const val FLAGS = "CREATE TABLE IF NOT EXISTS `diary_day_flags` (`date` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`date`))"

    fun migrate(db: SupportSQLiteDatabase) = db.execSQL(FLAGS)
}
