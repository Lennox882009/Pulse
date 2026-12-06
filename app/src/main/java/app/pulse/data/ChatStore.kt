package app.pulse.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Una conversazione con il Coach. */
@Entity(tableName = "chat_threads", indices = [Index(value = ["updatedAt"])])
data class ChatThread(
    @PrimaryKey val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "chat_messages", indices = [Index(value = ["threadId"])])
data class ChatMessageRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val pos: Int,
    val role: String,
    val text: String,
    val error: Boolean,
    val actionsJson: String,
    val modelLabel: String?,
    val modelId: String?,
    /** Miniature delle foto, separate da "|" (base64 non contiene mai questo carattere). */
    @androidx.room.ColumnInfo(defaultValue = "") val thumbs: String = "",
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThread>>

    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(): ChatThread?

    @Query("SELECT * FROM chat_messages WHERE threadId = :id ORDER BY pos ASC")
    suspend fun messages(id: Long): List<ChatMessageRow>

    @Query("SELECT DISTINCT threadId FROM chat_messages WHERE text LIKE '%' || :q || '%'")
    suspend fun threadIdsWithText(q: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(t: ChatThread)

    @Insert
    suspend fun insertMessages(rows: List<ChatMessageRow>)

    @Query("DELETE FROM chat_messages WHERE threadId = :id")
    suspend fun deleteMessages(id: Long)

    @Query("DELETE FROM chat_threads WHERE id = :id")
    suspend fun deleteThread(id: Long)

    @Query("UPDATE chat_threads SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)
}

/** Conversazioni salvate sul telefono. */
class ChatStore(context: Context) {
    private val db = PulseDatabaseProvider.get(context.applicationContext)
    private val dao = db.chatDao()

    fun observeThreads(): Flow<List<ChatThread>> = dao.observeThreads()

    suspend fun latest(): ChatThread? = dao.latest()

    suspend fun load(id: Long): List<ChatMessage> = dao.messages(id).map { r ->
        ChatMessage(r.role, r.text, r.error, actionsFromJson(r.actionsJson), r.modelLabel, r.modelId, thumbs = r.thumbs.split('|').filter { it.isNotEmpty() })
    }

    suspend fun save(thread: ChatThread, messages: List<ChatMessage>) = db.withTransaction {
        dao.upsertThread(thread)
        dao.deleteMessages(thread.id)
        dao.insertMessages(
            messages.mapIndexed { i, m ->
                ChatMessageRow(0, thread.id, i, m.role, m.text, m.error, actionsToJson(m.actions), m.modelLabel, m.modelId, m.thumbs.joinToString("|"))
            },
        )
    }

    suspend fun delete(id: Long) = db.withTransaction {
        dao.deleteMessages(id)
        dao.deleteThread(id)
    }

    suspend fun rename(id: Long, title: String) = dao.rename(id, title)

    suspend fun search(q: String): Set<Long> = dao.threadIdsWithText(q.replace("%", "").replace("_", "")).toSet()

    companion object {
        fun actionsToJson(list: List<CoachAction>): String = JSONArray().also { arr ->
            list.forEach { a ->
                arr.put(JSONObject().put("tag", a.tag).put("saved", a.saved).put("fields", JSONObject().also { o -> a.fields.forEach { (k, v) -> o.put(k, v) } }))
            }
        }.toString()

        fun actionsFromJson(json: String): List<CoachAction> = runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val f = o.getJSONObject("fields")
                CoachAction(o.getString("tag"), f.keys().asSequence().associateWith { f.getString(it) }, o.optBoolean("saved"))
            }
        }.getOrDefault(emptyList())
    }
}

/** Titoli e gruppi per l'elenco delle conversazioni. */
object ChatHistory {
    fun titleFrom(text: String): String {
        val t = text.trim().replace(Regex("\\s+"), " ")
        if (t.length <= 40) return t.ifEmpty { "Nuova chat" }
        val cut = t.take(40)
        val at = cut.lastIndexOf(' ')
        return (if (at >= 20) cut.take(at) else cut).trimEnd(',', '.', ';', ':') + "…"
    }

    val groupNames = listOf("Oggi", "Ieri", "Ultimi 7 giorni", "Più vecchie")

    /** Raggruppa per ultima attività, mantenendo l'ordine (più recenti prima). I gruppi vuoti non compaiono. */
    fun group(threads: List<ChatThread>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, List<ChatThread>>> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun bucket(t: ChatThread): Int {
            val d: LocalDate = Instant.ofEpochMilli(t.updatedAt).atZone(zone).toLocalDate()
            val age = today.toEpochDay() - d.toEpochDay()
            return when {
                age <= 0 -> 0
                age == 1L -> 1
                age <= 7 -> 2
                else -> 3
            }
        }
        val sorted = threads.sortedByDescending { it.updatedAt }
        return groupNames.indices.mapNotNull { i ->
            sorted.filter { bucket(it) == i }.takeIf { it.isNotEmpty() }?.let { groupNames[i] to it }
        }
    }
}
