package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId

/** Un tipo di allenamento creato dall'utente: per esempio sport "Basket", nome "Dr2". */
data class WorkoutKind(val name: String, val sport: String, val words: List<String>, val color: Int?) {
    /** "Basket · Dr2", oppure solo il nome se già contiene lo sport. */
    val label: String get() = if (sport.isBlank() || name.contains(sport, ignoreCase = true)) name else "$sport · $name"
}

/** Orario appreso: quel giorno della settimana, verso quell'ora, l'utente ha detto che l'allenamento era di quel tipo. */
data class KindRule(val kind: String, val dow: Int, val hour: Int)

/** Deduce il tipo di un allenamento dal titolo, dagli orari che l'utente ha già confermato o dalla sua risposta. Logica pura. */
object WorkoutKinds {
    /** Valore salvato quando l'utente dice "nessun tipo": non lo chiedo più. */
    const val NONE = "-"
    private val generic = setOf("allenamento", "workout", "esercizio", "sport", "attività", "attivita", "sessione", "training")

    private fun sportCount(kinds: List<WorkoutKind>, k: WorkoutKind) = kinds.count { it.sport.isNotBlank() && it.sport.equals(k.sport, true) }

    /** Parole che richiamano il tipo; lo sport vale solo se quel tipo è l'unico di quello sport. */
    private fun keys(kinds: List<WorkoutKind>, k: WorkoutKind): List<String> =
        (k.words + k.name + (if (k.sport.isNotBlank() && sportCount(kinds, k) == 1) listOf(k.sport) else emptyList()))
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /** Tipi che il titolo richiama, tenendo solo quelli con la corrispondenza più lunga. */
    fun candidates(title: String, kinds: List<WorkoutKind>): List<WorkoutKind> {
        val t = title.lowercase()
        val scored = kinds.mapNotNull { k ->
            val best = keys(kinds, k).filter { t.contains(it) }.maxOfOrNull { it.length }
            if (best == null) null else k to best
        }
        val top = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == top }.map { it.first }
    }

    fun infer(w: WorkoutItem, kinds: List<WorkoutKind>, rules: List<KindRule>, assigned: Map<String, String>, zone: ZoneId = ZoneId.systemDefault()): WorkoutKind? {
        if (kinds.isEmpty()) return null
        assigned[w.id]?.let { name -> if (name == NONE) return null; kinds.firstOrNull { it.name.equals(name, true) }?.let { return it } }
        if (w.id.startsWith("hevy-")) {
            kinds.firstOrNull { it.sport.lowercase().let { s -> s.contains("pesi") || s.contains("palestra") } || it.name.lowercase().let { n -> n.contains("pesi") || n.contains("palestra") } }?.let { return it }
        }
        val cands = candidates(w.title, kinds)
        if (cands.size == 1) return cands[0]
        val z = w.start.atZone(zone)
        val pool = if (cands.isEmpty()) kinds else cands
        val hit = rules.filter { r ->
            pool.any { it.name.equals(r.kind, true) } && r.dow == z.dayOfWeek.value &&
                kotlin.math.abs(r.hour - z.hour) <= 1
        }.map { it.kind.lowercase() }.distinct()
        if (hit.size == 1) return pool.firstOrNull { it.name.equals(hit[0], true) }
        return null
    }

    /** Titolo da imparare come parola chiave: solo se non è generico e lo sport ha un solo tipo. */
    fun wordToLearn(title: String, kind: WorkoutKind, kinds: List<WorkoutKind>): String? {
        val t = title.trim().lowercase()
        if (t.isBlank() || t.length > 40 || t in generic) return null
        if (kind.sport.isNotBlank() && sportCount(kinds, kind) > 1) return null
        if (keys(kinds, kind).any { t.contains(it) }) return null
        return t
    }

    /** Aggiunge o sostituisce la regola per quel giorno e quell'ora. */
    fun learnRule(rules: List<KindRule>, w: WorkoutItem, kind: WorkoutKind, zone: ZoneId = ZoneId.systemDefault()): List<KindRule> {
        val z = w.start.atZone(zone)
        val r = KindRule(kind.name, z.dayOfWeek.value, z.hour)
        return rules.filterNot { it.dow == r.dow && it.hour == r.hour } + r
    }

    // ---- salvataggio ----

    fun kindsToJson(list: List<WorkoutKind>): String = JSONArray().also { a ->
        list.forEach { k ->
            a.put(JSONObject().put("name", k.name).put("sport", k.sport).put("words", JSONArray(k.words)).also { o -> if (k.color != null) o.put("color", k.color) })
        }
    }.toString()

    fun kindsFromJson(json: String?): List<WorkoutKind> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(json)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val w = o.optJSONArray("words")
                WorkoutKind(o.getString("name"), o.optString("sport"), if (w == null) emptyList() else (0 until w.length()).map { w.getString(it) }, if (o.has("color")) o.getInt("color") else null)
            }
        }.getOrDefault(emptyList())
    }

    fun rulesToJson(list: List<KindRule>): String = JSONArray().also { a ->
        list.takeLast(300).forEach { a.put(JSONObject().put("k", it.kind).put("d", it.dow).put("h", it.hour)) }
    }.toString()

    fun rulesFromJson(json: String?): List<KindRule> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(json)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { KindRule(it.getString("k"), it.getInt("d"), it.getInt("h")) } }
        }.getOrDefault(emptyList())
    }

    fun assignToJson(m: Map<String, String>): String = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, v) } }.toString()

    fun assignFromJson(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(json)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }
}
