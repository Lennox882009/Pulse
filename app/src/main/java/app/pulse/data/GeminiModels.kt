package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Limiti del piano gratuito per una chiave; 0 = nessun limite noto. */
data class ModelLimits(val rpm: Int, val tpm: Int, val rpd: Int)

data class ModelEntry(val id: String, val label: String, val limits: ModelLimits)

/** Una chiave API (il testo della chiave sta cifrato a parte, mai qui). */
data class ApiKeyEntry(val id: String, val name: String)

object ModelCatalog {
    /** Solo i Gemini leggono le foto; i Gemma dell'API gratuita le rifiutano. */
    fun readsImages(id: String): Boolean = !id.startsWith("gemma")

    private fun m(id: String, label: String, rpm: Int, tpm: Int, rpd: Int) = ModelEntry(id, label, ModelLimits(rpm, tpm, rpd))

    /** Modelli di testo del piano gratuito con i limiti letti da AI Studio (dicembre 2026). */
    val known: List<ModelEntry> = listOf(
        m("gemini-4-hydrogen", "Gemini 4 Hydrogen", 5, 250_000, 20),
        m("gemini-3.8-flash", "Gemini 3.8 Flash", 5, 250_000, 20),
        m("gemini-3.6-flash", "Gemini 3.6 Flash", 5, 250_000, 20),
        m("gemini-3-flash-preview", "Gemini 3 Flash", 5, 250_000, 20),
        m("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", 15, 250_000, 500),
        m("gemini-3.1-flash-lite", "Gemini 3.1 Flash Lite", 15, 250_000, 500),
        m("gemini-2.5-flash-lite", "Gemini 2.5 Flash Lite", 10, 250_000, 20),
        m("gemma-4-31b-it", "Gemma 4 31B", 30, 16_000, 14_400),
        m("gemma-4-26b-a4b-it", "Gemma 4 26B", 30, 16_000, 14_400),
    )

    val defaults: List<ModelEntry> = listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite")
        .mapNotNull { id -> known.firstOrNull { it.id == id } }

    fun byId(id: String): ModelEntry? = known.firstOrNull { it.id == id.removePrefix("models/") }

    fun toJson(list: List<ModelEntry>): String = JSONArray().also { arr ->
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("label", it.label).put("rpm", it.limits.rpm).put("tpm", it.limits.tpm).put("rpd", it.limits.rpd))
        }
    }.toString()

    fun fromJson(json: String?): List<ModelEntry>? = runCatching {
        val arr = JSONArray(json ?: return null)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ModelEntry(o.getString("id"), o.optString("label", o.getString("id")), ModelLimits(o.optInt("rpm"), o.optInt("tpm"), o.optInt("rpd")))
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()
}
