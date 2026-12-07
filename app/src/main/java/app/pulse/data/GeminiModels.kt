package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Limiti del piano gratuito per una chiave; 0 = nessun limite noto. */
data class ModelLimits(val rpm: Int, val tpm: Int, val rpd: Int)

/** I tre livelli del Coach: Veloce (risposte di tutti i giorni), Normale (richieste difficili), Pro (solo su richiesta). */
object Tier {
    const val FAST = 0
    const val NORMAL = 1
    const val PRO = 2
    val names = listOf("Veloce", "Normale", "Pro")
    fun name(t: Int) = names.getOrElse(t) { names[NORMAL] }

    /** Da una parola ("veloce", "normale", "pro") al livello; null se non si capisce. */
    fun parse(s: String?): Int? = when (s?.trim()?.lowercase()) {
        "veloce", "fast", "0" -> FAST
        "normale", "normal", "1" -> NORMAL
        "pro", "2" -> PRO
        else -> null
    }

    /** Ordine in cui si provano i livelli quando uno è esaurito: Pro→Normale→Veloce, il Veloce prova anche il Normale. */
    fun fallbackOrder(level: Int): List<Int> = when (level) {
        PRO -> listOf(PRO, NORMAL, FAST)
        NORMAL -> listOf(NORMAL, FAST)
        else -> listOf(FAST, NORMAL)
    }

    /** Livello probabile di un id che il catalogo non conosce. */
    fun guess(id: String): Int = when {
        id.contains("lite", true) || id.startsWith("gemma") -> FAST
        id.contains("hydrogen", true) || id.contains("pro", true) -> PRO
        else -> NORMAL
    }
}

data class ModelEntry(val id: String, val label: String, val limits: ModelLimits, val tier: Int = Tier.NORMAL)

/** Una chiave API (il testo della chiave sta cifrato a parte, mai qui). */
data class ApiKeyEntry(val id: String, val name: String)

object ModelCatalog {
    /** Solo i Gemini leggono le foto; i Gemma dell'API gratuita le rifiutano. */
    fun readsImages(id: String): Boolean = !id.startsWith("gemma")

    private fun m(id: String, label: String, rpm: Int, tpm: Int, rpd: Int, tier: Int) = ModelEntry(id, label, ModelLimits(rpm, tpm, rpd), tier)

    /** Modelli di testo del piano gratuito con i limiti letti da AI Studio (dicembre 2026). */
    val known: List<ModelEntry> = listOf(
        m("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", 15, 250_000, 500, 0),
        m("gemini-3.1-flash-lite", "Gemini 3.1 Flash Lite", 15, 250_000, 500, 0),
        m("gemini-2.5-flash-lite", "Gemini 2.5 Flash Lite", 10, 250_000, 20, 0),
        m("gemma-4-31b-it", "Gemma 4 31B", 30, 16_000, 14_400, 0),
        m("gemma-4-26b-a4b-it", "Gemma 4 26B", 30, 16_000, 14_400, 0),
        m("gemini-3.8-flash", "Gemini 3.8 Flash", 5, 250_000, 20, 1),
        m("gemini-3.6-flash", "Gemini 3.6 Flash", 5, 250_000, 20, 1),
        m("gemini-3-flash-preview", "Gemini 3 Flash", 5, 250_000, 20, 1),
        m("gemini-4-hydrogen", "Gemini 4 Hydrogen", 5, 250_000, 20, 2),
    )

    /** Tutti i modelli noti, già divisi per livello (Veloce, Normale, Pro) e in ordine di priorità. */
    val defaults: List<ModelEntry> = known

    fun byId(id: String): ModelEntry? = known.firstOrNull { it.id == id.removePrefix("models/") }

    fun toJson(list: List<ModelEntry>): String = JSONArray().also { arr ->
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("label", it.label).put("rpm", it.limits.rpm).put("tpm", it.limits.tpm).put("rpd", it.limits.rpd).put("tier", it.tier))
        }
    }.toString()

    /** Legge l'elenco salvato. Un elenco senza livelli (versione vecchia) viene sistemato con [migrate]. */
    fun fromJson(json: String?): List<ModelEntry>? = runCatching {
        val arr = JSONArray(json ?: return null)
        var legacy = false
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val id = o.getString("id")
            if (!o.has("tier")) legacy = true
            ModelEntry(id, o.optString("label", id), ModelLimits(o.optInt("rpm"), o.optInt("tpm"), o.optInt("rpd")), o.optInt("tier", byId(id)?.tier ?: Tier.guess(id)))
        }.takeIf { it.isNotEmpty() }
        if (list != null && legacy) migrate(list) else list
    }.getOrNull()

    /** Dal vecchio elenco unico ai tre livelli: tutti i modelli noti ai loro posti, mantenendo i limiti già corretti e i modelli aggiunti a mano. */
    fun migrate(old: List<ModelEntry>): List<ModelEntry> {
        val oldById = old.associateBy { it.id }
        val base = known.map { k -> oldById[k.id]?.let { k.copy(limits = it.limits) } ?: k }
        return base + old.filter { o -> known.none { it.id == o.id } }
    }

    /** I modelli di un livello, nell'ordine scelto. */
    fun inTier(list: List<ModelEntry>, tier: Int): List<ModelEntry> = list.filter { it.tier == tier }
}
