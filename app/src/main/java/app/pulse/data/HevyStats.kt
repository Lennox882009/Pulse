package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Una seduta di un esercizio (le serie di riscaldamento non contano). */
data class ExSession(
    val date: LocalDate,
    val workoutId: String,
    val startMs: Long,
    val topWeight: Double?,
    val bestE1rm: Double?,
    val volume: Double,
    val sets: Int,
    val reps: Int,
    val bestSet: HevySet?,
)

data class Record(val value: Double, val date: LocalDate, val detail: String = "")

data class ExerciseHistory(val key: String, val title: String, val templateId: String, val sessions: List<ExSession>) {
    val last: ExSession get() = sessions.last()
    val bestE1rm: Record? get() = sessions.filter { it.bestE1rm != null }.maxByOrNull { it.bestE1rm!! }?.let { Record(it.bestE1rm!!, it.date) }
    val heaviest: Record? get() = sessions.filter { it.topWeight != null }.maxByOrNull { it.topWeight!! }?.let {
        Record(it.topWeight!!, it.date, it.bestSet?.let { s -> Hevy.describe(s) }.orEmpty())
    }
    val bestVolume: Record? get() = sessions.filter { it.volume > 0 }.maxByOrNull { it.volume }?.let { Record(it.volume, it.date) }
    val totalSets: Int get() = sessions.sumOf { it.sets }
}

/** Statistiche sui pesi, calcolate dagli allenamenti di Hevy (nessuna dipendenza da Android). */
object HevyStats {
    fun key(e: HevyExercise): String = e.templateId.ifBlank { e.title }

    private fun day(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    private fun session(w: HevyWorkout, e: HevyExercise, zone: ZoneId) = ExSession(
        date = day(w.startMs, zone), workoutId = w.id, startMs = w.startMs,
        topWeight = e.topSet?.weightKg?.takeIf { it > 0 }, bestE1rm = e.bestE1rm,
        volume = e.volumeKg, sets = e.workingSets, reps = e.sets.filter { it.counts }.sumOf { it.reps ?: 0 },
        bestSet = e.topSet?.takeIf { (it.weightKg ?: 0.0) > 0 },
    )

    /** Storico di ogni esercizio, dal più recente al meno recente per ultima seduta. */
    fun histories(workouts: List<HevyWorkout>, zone: ZoneId = ZoneId.systemDefault()): List<ExerciseHistory> {
        val map = LinkedHashMap<String, MutableList<ExSession>>()
        val titles = HashMap<String, String>(); val tpl = HashMap<String, String>()
        workouts.sortedBy { it.startMs }.forEach { w ->
            w.exercises.groupBy { key(it) }.forEach { (k, list) ->
                if (k.isBlank()) return@forEach
                // Lo stesso esercizio due volte nella stessa seduta: si sommano i dati.
                val ss = list.map { session(w, it, zone) }
                val merged = if (ss.size == 1) ss[0] else ss[0].copy(
                    topWeight = ss.mapNotNull { it.topWeight }.maxOrNull(), bestE1rm = ss.mapNotNull { it.bestE1rm }.maxOrNull(),
                    volume = ss.sumOf { it.volume }, sets = ss.sumOf { it.sets }, reps = ss.sumOf { it.reps },
                    bestSet = ss.mapNotNull { it.bestSet }.maxByOrNull { it.weightKg ?: 0.0 },
                )
                map.getOrPut(k) { mutableListOf() } += merged
                titles[k] = list.first().title.ifBlank { titles[k].orEmpty() }; tpl[k] = list.first().templateId
            }
        }
        return map.map { (k, v) -> ExerciseHistory(k, titles[k].orEmpty().ifBlank { k }, tpl[k].orEmpty(), v) }
            .sortedByDescending { it.last.startMs }
    }

    /** Gli esercizi in cui questo allenamento ha battuto il proprio record precedente (1RM stimato, o peso massimo). */
    fun recordsIn(w: HevyWorkout, all: List<HevyWorkout>): Set<String> {
        val before = all.filter { it.startMs < w.startMs }
        val out = HashSet<String>()
        w.exercises.forEach { e ->
            val k = key(e)
            val prev = before.flatMap { b -> b.exercises.filter { key(it) == k } }
            if (prev.isEmpty()) return@forEach
            val now = e.bestE1rm; val was = prev.mapNotNull { it.bestE1rm }.maxOrNull()
            if (now != null && (was == null || now > was + 0.01)) { out += k; return@forEach }
            val nw = e.topSet?.weightKg?.takeIf { it > 0 }; val ww = prev.mapNotNull { it.topSet?.weightKg }.maxOrNull()
            if (now == null && nw != null && (ww == null || nw > ww)) out += k
        }
        return out
    }

    /** Serie per gruppo muscolare tra due date (incluse): il muscolo principale conta per intero, i secondari per metà. */
    fun muscleSets(workouts: List<HevyWorkout>, templates: Map<String, HevyTemplate>, from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<String, Double> {
        val out = HashMap<String, Double>()
        workouts.forEach { w ->
            val d = day(w.startMs, zone)
            if (d < from || d > to) return@forEach
            addMuscles(w, templates, out)
        }
        return out
    }

    /** Serie giornaliere di un solo muscolo (per il grafico dello storico). */
    fun muscleDaily(workouts: List<HevyWorkout>, templates: Map<String, HevyTemplate>, muscle: String, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Double> {
        val out = HashMap<LocalDate, Double>()
        workouts.forEach { w ->
            val m = HashMap<String, Double>(); addMuscles(w, templates, m)
            m[muscle]?.let { out[day(w.startMs, zone)] = (out[day(w.startMs, zone)] ?: 0.0) + it }
        }
        return out
    }

    fun workoutMuscles(w: HevyWorkout, templates: Map<String, HevyTemplate>): Map<String, Double> = HashMap<String, Double>().also { addMuscles(w, templates, it) }

    private fun addMuscles(w: HevyWorkout, templates: Map<String, HevyTemplate>, into: MutableMap<String, Double>) {
        w.exercises.forEach { e ->
            val t = templates[e.templateId] ?: return@forEach
            val n = e.workingSets.toDouble()
            if (n == 0.0) return@forEach
            if (t.primary.isNotBlank()) into[t.primary] = (into[t.primary] ?: 0.0) + n
            t.secondary.forEach { s -> into[s] = (into[s] ?: 0.0) + n / 2 }
        }
    }
}
