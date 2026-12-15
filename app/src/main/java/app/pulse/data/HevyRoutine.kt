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
    const val DEFAULT_SETS = 3
    const val DEFAULT_REPS = 10
    private val line = Regex("""^(.+?)\s+(\d{1,2})\s*[x×]\s*(\d{1,3})(?:\s*@?\s*(\d+(?:[.,]\d+)?)\s*kg)?\s*$""", RegexOption.IGNORE_CASE)

    /** "Panca piana 4x8 @ 60 kg; Croci ai cavi 3x12" (separati da punto e virgola o a capo). Righe non valide sono ignorate. */
    fun parse(text: String): List<PlannedExercise> = text.split(';', '\n').mapNotNull { raw ->
        val clean = raw.trim().trimEnd('.', ',')
        // Senza serie (il Coach può non indicarle): 3×10 senza peso, poi decidi tu in Hevy.
        if (clean.isNotBlank() && !clean.any { it.isDigit() }) return@mapNotNull PlannedExercise(clean.trimEnd('-', ':').trim(), DEFAULT_SETS, DEFAULT_REPS, null)
        val m = line.matchEntire(clean) ?: return@mapNotNull null
        val sets = m.groupValues[2].toInt(); val reps = m.groupValues[3].toInt()
        if (sets !in 1..20 || reps !in 1..100) return@mapNotNull null
        PlannedExercise(m.groupValues[1].trim().trimEnd('-', ':').trim(), sets, reps, m.groupValues[4].takeIf { it.isNotBlank() }?.replace(',', '.')?.toDoubleOrNull())
    }

    private fun words(s: String): List<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim().split(' ').filter { it.isNotBlank() }

    private val stop = setOf("di", "da", "del", "dei", "della", "delle", "con", "a", "al", "ai", "alla", "alle", "il", "la", "le", "lo", "i", "gli", "un", "una", "e", "in", "per", "su", "the", "of")

    /** Parole comuni in italiano portate sul nome inglese usato da Hevy. */
    private val synonyms: Map<String, List<String>> = mapOf(
        "bicipite" to listOf("bicep"), "bicipiti" to listOf("bicep"), "biceps" to listOf("bicep"), "bicep" to listOf("bicep"),
        "tricipite" to listOf("triceps"), "tricipiti" to listOf("triceps"),
        "manubrio" to listOf("dumbbell"), "manubri" to listOf("dumbbell"), "dumbell" to listOf("dumbbell"),
        "bilanciere" to listOf("barbell"), "bilanciere" to listOf("barbell"),
        "cavo" to listOf("cable"), "cavi" to listOf("cable"), "macchina" to listOf("machine"), "macchinario" to listOf("machine"),
        "panca" to listOf("bench"), "inclinata" to listOf("incline"), "inclinato" to listOf("incline"), "declinata" to listOf("decline"),
        "spalle" to listOf("shoulder"), "spalla" to listOf("shoulder"), "alzate" to listOf("raise"), "alzata" to listOf("raise"),
        "laterali" to listOf("lateral"), "laterale" to listOf("lateral"), "frontali" to listOf("front"), "croci" to listOf("fly"), "croce" to listOf("fly"),
        "trazioni" to listOf("pull", "up"), "trazione" to listOf("pull", "up"), "rematore" to listOf("row"), "stacco" to listOf("deadlift"), "stacchi" to listOf("deadlift"),
        "affondi" to listOf("lunge"), "affondo" to listOf("lunge"), "distensioni" to listOf("press"), "distensione" to listOf("press"), "spinte" to listOf("press"),
        "seduto" to listOf("seated"), "seduti" to listOf("seated"), "corda" to listOf("rope"), "martello" to listOf("hammer"),
        "concentrazione" to listOf("concentration"), "elastico" to listOf("band"), "petto" to listOf("chest"), "dorsali" to listOf("lat"),
        "polpacci" to listOf("calf"), "gambe" to listOf("leg"), "avambraccio" to listOf("wrist"), "panca" to listOf("bench"),
    )

    private fun tokens(s: String): List<String> = words(s).filter { it !in stop }.flatMap { synonyms[it] ?: listOf(it) }

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    private fun sim(a: String, b: String): Double = when {
        a == b -> 1.0
        a.length >= 4 && b.length >= 4 && (a.startsWith(b) || b.startsWith(a)) -> 0.9
        a.length >= 5 && b.length >= 5 && lev(a, b) <= 1 -> 0.8
        a.length >= 7 && b.length >= 7 && lev(a, b) <= 2 -> 0.65
        else -> 0.0
    }

    /** Un esercizio di Hevy con quanto somiglia al nome cercato (1 = uguale). */
    data class Scored(val template: HevyTemplate, val score: Double)

    /** Sotto questa somiglianza l'esercizio non si sceglie da solo. */
    const val MIN_SCORE = 0.45

    /** Gli esercizi di Hevy ordinati per somiglianza a [name]: ignora accenti, traduce le parole comuni e tollera piccoli errori. */
    fun ranked(name: String, templates: Collection<HevyTemplate>, n: Int = 5): List<Scored> {
        val q = tokens(name).distinct(); if (q.isEmpty()) return emptyList()
        return templates.filter { usable(it) }.mapNotNull { t ->
            val tt = tokens(t.title).distinct(); if (tt.isEmpty()) return@mapNotNull null
            val best = q.map { w -> tt.maxOf { sim(w, it) } }
            val coverage = best.sum() / q.size
            val used = tt.count { x -> q.any { sim(it, x) > 0.0 } }.toDouble() / tt.size
            Scored(t, coverage * 0.75 + used * 0.25)
        }.filter { it.score > 0.2 }
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.template.title.length })
            .take(n)
    }

    /** Il modello da usare per [name]: sempre il più simile se supera [MIN_SCORE], altrimenti null (l'esercizio si lascia fuori). */
    fun resolve(name: String, templates: Collection<HevyTemplate>): Scored? {
        match(name, templates)?.let { return Scored(it, 1.0) }
        return ranked(name, templates, 1).firstOrNull()?.takeIf { it.score >= MIN_SCORE }
    }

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
