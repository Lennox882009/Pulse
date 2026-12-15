package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Un esercizio previsto in una routine: nome, serie × ripetizioni, peso facoltativo. */
data class PlannedExercise(val name: String, val sets: Int, val reps: Int, val kg: Double?) {
    fun text() = "$name ${sets}×$reps" + (kg?.let { " @ ${Hevy.fmtKg(it)} kg" } ?: "")
}

/** Costruisce una routine da inviare a Hevy a partire da un elenco scritto in modo semplice. */
object HevyRoutine {
    private val line = Regex("""^(.+?)\s+(\d{1,2})\s*[x×]\s*(\d{1,3})(?:\s*@?\s*(\d+(?:[.,]\d+)?)\s*kg)?\s*$""", RegexOption.IGNORE_CASE)

    /** "Panca piana 4x8 @ 60 kg; Croci ai cavi 3x12" (separati da punto e virgola o a capo). Righe non valide sono ignorate. */
    fun parse(text: String): List<PlannedExercise> = text.split(';', '\n').mapNotNull { raw ->
        val m = line.matchEntire(raw.trim().trimEnd('.', ',')) ?: return@mapNotNull null
        val sets = m.groupValues[2].toInt(); val reps = m.groupValues[3].toInt()
        if (sets !in 1..20 || reps !in 1..100) return@mapNotNull null
        PlannedExercise(m.groupValues[1].trim().trimEnd('-', ':').trim(), sets, reps, m.groupValues[4].takeIf { it.isNotBlank() }?.replace(',', '.')?.toDoubleOrNull())
    }

    private fun words(s: String): List<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim().split(' ').filter { it.isNotBlank() }

    /** Solo gli esercizi a ripetizioni sono supportati (non durata o distanza). */
    private fun usable(t: HevyTemplate) = t.type.isBlank() || t.type.contains("reps")

    /** Il modello di Hevy che corrisponde al nome: uguale, oppure con tutte le parole del nome (il più corto). */
    fun match(name: String, templates: Collection<HevyTemplate>): HevyTemplate? {
        val q = words(name); if (q.isEmpty()) return null
        val ok = templates.filter { usable(it) }
        ok.firstOrNull { words(it.title) == q }?.let { return it }
        return ok.filter { t -> val w = words(t.title).toSet(); q.all { it in w } }.minByOrNull { it.title.length }
    }

    /** I nomi di Hevy che somigliano di più a [name] (parole in comune), per dire cosa si intendeva. */
    fun suggest(name: String, templates: Collection<HevyTemplate>, n: Int = 3): List<String> {
        val q = words(name).toSet(); if (q.isEmpty()) return emptyList()
        return templates.filter { usable(it) }
            .map { t -> t to words(t.title).toSet().count { it in q } }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<HevyTemplate, Int>> { it.second }.thenBy { it.first.title.length })
            .take(n).map { it.first.title }
    }

    /** L'elenco completo degli esercizi di Hevy a ripetizioni, per muscolo principale, da dare al Coach: ogni nome va copiato uguale. */
    fun catalog(templates: Collection<HevyTemplate>, muscleName: (String) -> String): String =
        templates.filter { usable(it) }.groupBy { it.primary }.entries.sortedBy { muscleName(it.key) }
            .joinToString("\n") { (m, list) -> "  " + muscleName(m) + ": " + list.map { it.title }.sorted().joinToString("; ") }

    fun body(title: String, notes: String, items: List<Pair<PlannedExercise, HevyTemplate>>): JSONObject {
        val ex = JSONArray()
        items.forEach { (p, t) ->
            val sets = JSONArray()
            repeat(p.sets) {
                sets.put(JSONObject().put("type", "normal").put("reps", p.reps).apply { if (p.kg != null && t.type.contains("weight")) put("weight_kg", p.kg) })
            }
            ex.put(JSONObject().put("exercise_template_id", t.id).put("superset_id", JSONObject.NULL).put("rest_seconds", 90).put("notes", "").put("sets", sets))
        }
        return JSONObject().put("routine", JSONObject().put("title", title).put("folder_id", JSONObject.NULL).put("notes", notes).put("exercises", ex))
    }
}
