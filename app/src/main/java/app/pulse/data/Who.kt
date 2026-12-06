package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Una cosa che il Coach deve sapere sempre di te. */
data class WhoItem(val id: Long, val cat: String, val text: String)

object WhoCats {
    val all: List<Pair<String, String>> = listOf(
        "sport" to "Sport",
        "mezzi" to "Cosa hai a disposizione",
        "quando" to "Quando puoi allenarti",
        "lavoro" to "Su cosa vuoi lavorare",
        "impegni" to "Impegni fissi",
    )

    fun title(key: String): String = all.firstOrNull { it.first == key }?.second ?: key
    fun valid(key: String): Boolean = all.any { it.first == key }

    /** Accetta la chiave o il nome (anche parziale) detto dal Coach. */
    fun resolve(raw: String?): String? {
        val r = raw?.trim()?.lowercase() ?: return null
        all.firstOrNull { it.first == r }?.let { return it.first }
        return all.firstOrNull { r in it.second.lowercase() || it.second.lowercase().startsWith(r) }?.first
    }

    fun toJson(items: List<WhoItem>): String = JSONArray().also { a ->
        items.forEach { a.put(JSONObject().put("id", it.id).put("cat", it.cat).put("text", it.text)) }
    }.toString()

    fun fromJson(json: String?): List<WhoItem> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { WhoItem(it.getLong("id"), it.getString("cat"), it.getString("text")) } }
    }.getOrDefault(emptyList())

    /** Spezza il testo scritto a mano nei campi "Chi sei" (una voce per riga o separata da punto e virgola). */
    fun split(text: String): List<String> = text.split('\n', ';').map { it.trim() }.filter { it.isNotEmpty() }

    /** Blocco per il prompt: ciò che il Coach deve tenere presente in ogni conversazione. */
    fun promptBlock(items: List<WhoItem>): String = buildString {
        appendLine("CHI È L'UTENTE (informazioni stabili, tienile SEMPRE presenti in ogni conversazione, anche nuova):")
        if (items.isEmpty()) {
            appendLine("- Ancora niente. Se l'utente ti dice sport, attrezzatura, orari, cose su cui lavorare o impegni fissi, salvali con CHI_SEI.")
        } else {
            all.forEach { (key, name) ->
                val list = items.filter { it.cat == key }
                if (list.isNotEmpty()) {
                    appendLine("$name:")
                    list.forEach { appendLine("  - [id ${it.id}] ${it.text}") }
                }
            }
        }
    }
}
