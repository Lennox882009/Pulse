package app.pulse.data

import java.time.OffsetDateTime
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Una serie di un esercizio, come la restituisce l'API di Hevy. */
data class HevySet(
    val index: Int,
    val type: String,
    val weightKg: Double?,
    val reps: Int?,
    val distanceM: Double?,
    val durationS: Int?,
    val rpe: Double?,
) {
    /** Le serie di riscaldamento non contano nel volume né nei massimali. */
    val counts: Boolean get() = type != "warmup"
    val volumeKg: Double get() = if (counts && weightKg != null && reps != null) weightKg * reps else 0.0

    /** Massimale stimato (formula di Epley); sensato solo con poche ripetizioni. */
    val e1rm: Double? get() = if (counts && weightKg != null && weightKg > 0 && reps != null && reps in 1..12) weightKg * (1 + reps / 30.0) else null
}

data class HevyExercise(val index: Int, val title: String, val notes: String, val templateId: String, val supersetId: Int?, val sets: List<HevySet>) {
    val volumeKg: Double get() = sets.sumOf { it.volumeKg }
    val workingSets: Int get() = sets.count { it.counts }
    val bestE1rm: Double? get() = sets.mapNotNull { it.e1rm }.maxOrNull()
    val topSet: HevySet? get() = sets.filter { it.counts && it.weightKg != null }.maxByOrNull { it.weightKg ?: 0.0 }
}

data class HevyWorkout(
    val id: String,
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
    val updatedMs: Long,
    val exercises: List<HevyExercise>,
) {
    val volumeKg: Double get() = exercises.sumOf { it.volumeKg }
    val workingSets: Int get() = exercises.sumOf { it.workingSets }
    val reps: Int get() = exercises.sumOf { e -> e.sets.filter { it.counts }.sumOf { it.reps ?: 0 } }
}

/** Un esercizio del catalogo di Hevy, con i muscoli che lavora. */
data class HevyTemplate(val id: String, val title: String, val type: String, val primary: String, val secondary: List<String>, val equipment: String)

object Hevy {
    private fun ms(s: String?): Long = s?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

    private fun JSONObject.numOrNull(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k).takeIf { !it.isNaN() }

    fun parseSet(o: JSONObject) = HevySet(
        index = o.optInt("index"),
        type = o.optString("type", "normal").ifBlank { "normal" },
        weightKg = o.numOrNull("weight_kg"),
        reps = o.numOrNull("reps")?.roundToInt(),
        distanceM = o.numOrNull("distance_meters"),
        durationS = o.numOrNull("duration_seconds")?.roundToInt(),
        rpe = o.numOrNull("rpe"),
    )

    fun parseWorkout(o: JSONObject): HevyWorkout? {
        val id = o.optString("id").ifBlank { return null }
        val start = ms(o.optString("start_time")); val end = ms(o.optString("end_time"))
        if (start == 0L || end <= start) return null
        val ex = o.optJSONArray("exercises") ?: JSONArray()
        return HevyWorkout(
            id = id, title = o.optString("title").ifBlank { "Allenamento Hevy" }, description = o.optString("description"),
            startMs = start, endMs = end, updatedMs = ms(o.optString("updated_at")).takeIf { it > 0 } ?: end,
            exercises = (0 until ex.length()).mapNotNull { ex.optJSONObject(it) }.map { e ->
                val sets = e.optJSONArray("sets") ?: JSONArray()
                HevyExercise(
                    index = e.optInt("index"), title = e.optString("title"), notes = e.optString("notes"),
                    templateId = e.optString("exercise_template_id"),
                    supersetId = if (e.isNull("supersets_id")) null else e.optInt("supersets_id"),
                    sets = (0 until sets.length()).mapNotNull { sets.optJSONObject(it) }.map(::parseSet),
                )
            },
        )
    }

    fun parseTemplate(o: JSONObject): HevyTemplate? {
        val id = o.optString("id").ifBlank { return null }
        val sec = o.optJSONArray("secondary_muscle_groups")
        return HevyTemplate(
            id = id, title = o.optString("title"), type = o.optString("type"),
            primary = o.optString("primary_muscle_group"),
            secondary = (0 until (sec?.length() ?: 0)).map { sec!!.optString(it) }.filter { it.isNotBlank() },
            equipment = o.optString("equipment"),
        )
    }

    /** Nomi italiani dei gruppi muscolari di Hevy. */
    val muscleNames: Map<String, String> = mapOf(
        "abdominals" to "Addominali", "shoulders" to "Spalle", "biceps" to "Bicipiti", "triceps" to "Tricipiti",
        "forearms" to "Avambracci", "quadriceps" to "Quadricipiti", "hamstrings" to "Femorali", "calves" to "Polpacci",
        "glutes" to "Glutei", "abductors" to "Abduttori", "adductors" to "Adduttori", "lats" to "Dorsali",
        "upper_back" to "Parte alta schiena", "traps" to "Trapezi", "lower_back" to "Lombari", "chest" to "Petto",
        "cardio" to "Cardio", "neck" to "Collo", "full_body" to "Tutto il corpo", "other" to "Altro",
    )

    fun muscleName(key: String): String = muscleNames[key] ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** "80 kg × 8", "12 reps", "30 s" … a seconda di ciò che la serie contiene. */
    fun describe(s: HevySet): String {
        val w = s.weightKg?.takeIf { it > 0 }?.let { fmtKg(it) + " kg" }
        val r = s.reps?.let { "$it" }
        return when {
            w != null && r != null -> "$w × $r"
            r != null -> "$r rip."
            s.durationS != null -> "${s.durationS} s"
            s.distanceM != null -> "%.0f m".format(s.distanceM)
            w != null -> w
            else -> "—"
        }
    }

    fun fmtKg(v: Double): String = if (v == Math.floor(v)) v.toInt().toString() else "%.1f".format(v)
}
