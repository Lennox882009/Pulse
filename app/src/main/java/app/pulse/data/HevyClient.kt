package app.pulse.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Un evento di modifica: allenamento nuovo o cambiato, oppure cancellato. */
sealed class HevyEvent {
    data class Updated(val workout: HevyWorkout) : HevyEvent()
    data class Deleted(val id: String) : HevyEvent()
}

class HevyException(message: String) : Exception(message)

/** Parla con l'API pubblica di Hevy (serve Hevy Pro): la chiave viaggia nell'intestazione `api-key`. */
object HevyClient {
    private const val BASE = "https://api.hevyapp.com/v1"

    private suspend fun get(key: String, path: String): JSONObject = request(key, "GET", path, null)

    private suspend fun request(key: String, method: String, path: String, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        require(key.isNotBlank()) { "nessuna chiave inserita" }
        val conn = try {
            URL(BASE + path).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw HevyException("Rete assente")
        }
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("api-key", key.trim())
            conn.setRequestProperty("Accept", "application/json")
            conn.requestMethod = method
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = try { conn.responseCode } catch (e: Exception) { throw HevyException("Rete assente") }
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            when {
                code in 200..299 -> runCatching { JSONObject(text) }.getOrElse { if (text.trim().startsWith("[")) JSONObject().put("items", org.json.JSONArray(text)) else JSONObject() }
                code == 400 || code == 422 -> throw HevyException("Hevy non ha accettato la routine ($code): " + text.take(160))
                code == 401 || code == 403 -> throw HevyException("Chiave Hevy non valida o senza Hevy Pro.")
                code == 429 -> throw HevyException("Troppe richieste a Hevy: riprova tra poco.")
                else -> throw HevyException("Hevy ha risposto con un errore ($code).")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Crea una routine (cartella nessuna). */
    suspend fun createRoutine(key: String, body: JSONObject) { request(key, "POST", "/routines", body) }

    data class Page<T>(val page: Int, val pageCount: Int, val items: List<T>)

    suspend fun workouts(key: String, page: Int, pageSize: Int = 10): Page<HevyWorkout> {
        val o = get(key, "/workouts?page=$page&pageSize=$pageSize")
        val arr = o.optJSONArray("workouts")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { arr?.optJSONObject(it) }.mapNotNull(Hevy::parseWorkout)
        return Page(o.optInt("page", page), o.optInt("page_count", 1), items)
    }

    suspend fun templates(key: String, page: Int, pageSize: Int = 100): Page<HevyTemplate> {
        val o = get(key, "/exercise_templates?page=$page&pageSize=$pageSize")
        val arr = o.optJSONArray("exercise_templates")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { arr?.optJSONObject(it) }.mapNotNull(Hevy::parseTemplate)
        return Page(o.optInt("page", page), o.optInt("page_count", 1), items)
    }

    /** Cosa è cambiato dall'istante [sinceIso] (nuovi, modificati, cancellati). */
    suspend fun events(key: String, sinceIso: String, page: Int, pageSize: Int = 10): Page<HevyEvent> {
        val o = get(key, "/workouts/events?page=$page&pageSize=$pageSize&since=" + java.net.URLEncoder.encode(sinceIso, "UTF-8"))
        val arr = o.optJSONArray("events")
        val items = (0 until (arr?.length() ?: 0)).mapNotNull { arr?.optJSONObject(it) }.mapNotNull { e ->
            when (e.optString("type")) {
                "deleted" -> e.optString("id").takeIf { it.isNotBlank() }?.let { HevyEvent.Deleted(it) }
                else -> e.optJSONObject("workout")?.let(Hevy::parseWorkout)?.let { HevyEvent.Updated(it) }
            }
        }
        return Page(o.optInt("page", page), o.optInt("page_count", 1), items)
    }
}
