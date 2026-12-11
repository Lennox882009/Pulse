package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Un cambio di limiti letto dallo screenshot di AI Studio. */
data class LimitChange(val modelId: String, val label: String, val old: ModelLimits, val new: ModelLimits)

data class LimitsImportResult(val changes: List<LimitChange>, val unknown: List<String>)

/** Legge i limiti dalla risposta del modello (screenshot della pagina "Limiti di frequenza" di AI Studio). */
object LimitsImport {
    const val PROMPT = "Questo è uno screenshot della pagina dei limiti di frequenza di Google AI Studio. " +
        "Estrai, per ogni modello visibile, il nome così com'è scritto e i tre limiti: richieste al minuto (RPM), token al minuto (TPM) e richieste al giorno (RPD). " +
        "Rispondi SOLO con un array JSON, senza testo prima o dopo, di oggetti {\"modello\":\"nome\",\"rpm\":numero,\"tpm\":numero,\"rpd\":numero}. " +
        "Scrivi i numeri per esteso (250K = 250000, 1M = 1000000); se un valore non c'è o è illimitato metti 0."

    private fun norm(s: String) = s.lowercase().removePrefix("models/").filter { it.isLetterOrDigit() }

    /** "250K" → 250000, "1,5M" → 1500000, "14.400" → 14400, "—" → 0. */
    fun count(raw: Any?): Int {
        if (raw is Number) return raw.toDouble().toInt().coerceAtLeast(0)
        val s = raw?.toString()?.trim()?.lowercase().orEmpty()
        if (s.isEmpty()) return 0
        val mult = when { s.endsWith("k") -> 1_000.0; s.endsWith("m") -> 1_000_000.0; else -> 1.0 }
        val digits = s.trimEnd('k', 'm').replace(" ", "")
        val n = when {
            // 14.400 o 14,400 con separatore di migliaia (tre cifre dopo il separatore e nessun suffisso)
            mult == 1.0 && Regex("""^\d{1,3}([.,]\d{3})+$""").matches(digits) -> digits.replace(".", "").replace(",", "").toDouble()
            else -> digits.replace(',', '.').toDoubleOrNull() ?: return 0
        }
        return (n * mult).toInt().coerceAtLeast(0)
    }

    fun parse(reply: String, models: List<ModelEntry>): LimitsImportResult {
        val start = reply.indexOf('['); val end = reply.lastIndexOf(']')
        if (start < 0 || end <= start) return LimitsImportResult(emptyList(), emptyList())
        val arr = runCatching { JSONArray(reply.substring(start, end + 1)) }.getOrNull() ?: return LimitsImportResult(emptyList(), emptyList())
        val changes = LinkedHashMap<String, LimitChange>(); val unknown = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val o: JSONObject = arr.optJSONObject(i) ?: continue
            val name = o.optString("modello").trim()
            if (name.isBlank()) continue
            val n = norm(name)
            val m = models.firstOrNull { norm(it.id) == n || norm(it.label) == n }
            if (m == null) { unknown += name; continue }
            val limits = ModelLimits(count(o.opt("rpm")), count(o.opt("tpm")), count(o.opt("rpd")))
            if (limits.rpm == 0 && limits.tpm == 0 && limits.rpd == 0) continue
            if (limits != m.limits) changes[m.id] = LimitChange(m.id, m.label, m.limits, limits)
        }
        return LimitsImportResult(changes.values.toList(), unknown)
    }
}
