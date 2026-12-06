package app.pulse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ChatMessage(
    val role: String, // "user" oppure "model"
    val text: String,
    val error: Boolean = false,
    /** Azioni proposte dal coach come card da confermare con un tocco. */
    val actions: List<CoachAction> = emptyList(),
    /** Con quale modello è stata scritta la risposta (nome leggibile e id). */
    val modelLabel: String? = null,
    val modelId: String? = null,
)

data class GeminiReply(val text: String, val tokens: Int)

/** Client minimale per l'API REST di Gemini (funziona con la chiave gratuita di Google AI Studio). */
object GeminiClient {
    private val retryable = listOf("Gemini (429)", "Gemini (500)", "Gemini (503)", "Rete assente")

    const val STABLE_MODEL = "gemini-3.5-flash-lite"

    /** Nomi dei modelli che la chiave può usare con generateContent (per la diagnostica). */
    suspend fun listModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "nessuna chiave inserita" }
            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
                .openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.setRequestProperty("x-goog-api-key", apiKey.trim())
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                check(code in 200..299) { "HTTP $code: ${text.take(160)}" }
                val arr = JSONObject(text).optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it) }
                    .filter { m -> (0 until (m.optJSONArray("supportedGenerationMethods")?.length() ?: 0))
                        .any { m.optJSONArray("supportedGenerationMethods")!!.getString(it) == "generateContent" } }
                    .map { it.getString("name").removePrefix("models/") }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun chat(
        apiKey: String,
        model: String,
        system: String,
        history: List<ChatMessage>,
    ): Result<GeminiReply> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                chatOnce(apiKey, model, system, history)
            } catch (e: java.net.SocketTimeoutException) {
                throw IllegalStateException("Gemini: nessuna risposta in tempo (timeout)")
            } catch (e: java.io.IOException) {
                throw IllegalStateException("Rete assente o instabile: controlla la connessione e riprova.")
            }
        }
    }

    private fun chatOnce(
        apiKey: String,
        model: String,
        system: String,
        history: List<ChatMessage>,
    ): GeminiReply {
        return run {
            require(apiKey.isNotBlank()) { "Inserisci la API key di Gemini nelle Impostazioni." }
            val name = model.trim().removePrefix("models/").ifBlank { "gemini-3.5-flash-lite" }

            val contents = JSONArray()
            history.filter { !it.error }.forEach { m ->
                contents.put(
                    JSONObject()
                        .put("role", m.role)
                        .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                )
            }
            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
                )
                .put("contents", contents)

            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$name:generateContent")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 90000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey.trim())
                conn.outputStream.use { it.write(body.toString().toByteArray()) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val msg = try {
                        JSONObject(text).getJSONObject("error").getString("message")
                    } catch (e: Exception) {
                        text.take(200)
                    }
                    throw IllegalStateException("Gemini ($code): $msg")
                }

                val root = JSONObject(text)
                val tokens = root.optJSONObject("usageMetadata")?.optInt("totalTokenCount", 0) ?: 0
                val parts = root
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val answer = if (parts == null) {
                    "Il modello non ha restituito una risposta (potrebbe essere stata bloccata)."
                } else {
                    buildString {
                        for (i in 0 until parts.length()) {
                            append(parts.getJSONObject(i).optString("text"))
                        }
                    }.ifBlank { "Nessuna risposta." }
                }
                GeminiReply(answer, if (tokens > 0) tokens else (system.length + history.sumOf { it.text.length } + answer.length) / 4)
            } finally {
                conn.disconnect()
            }
        }
    }
}
