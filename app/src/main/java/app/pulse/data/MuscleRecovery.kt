package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import org.json.JSONObject
import kotlin.math.ceil

/** Un allenamento visto dai muscoli: quante "serie efficaci" ha dato a ciascun gruppo (principale 1, secondari 0,5). */
data class MuscleLoad(val startMs: Long, val endMs: Long, val label: String, val sets: Map<String, Double>)

data class MuscleState(
    val muscle: String,
    /** 0 = riposato, 1 = appena allenato. */
    val fatigue: Double,
    val hoursLeft: Int,
    val lastMs: Long?,
    val lastLabel: String,
    val weeklySets: Double,
    /** Zona ferma per un infortunio in corso: non si consiglia di allenarla. */
    val blocked: Boolean = false,
    /** Titoli degli infortuni che la bloccano. */
    val injuries: List<String> = emptyList(),
    /** Ore di recupero guadagnate con sessioni di stretching, massaggio e simili. */
    val recoveryBonusH: Int = 0,
    /** Sessioni di recupero che hanno agito su questo muscolo dopo l'ultimo lavoro. */
    val recoverySessions: Int = 0,
)

/** Cosa ha già fatto e cosa conviene fare, calcolato dai carichi e dalla prontezza del giorno. */
data class BodyReport(
    val states: Map<String, MuscleState>,
    val ready: List<MuscleState>,
    val resting: List<MuscleState>,
    val readiness: Int?,
    /** 1,0 = normale; più alto = il recupero dura di più. */
    val readinessFactor: Double,
    val blocked: List<MuscleState> = emptyList(),
)

object MuscleRecovery {
    const val WEEKLY_GOAL = 10.0

    /** Muscoli disegnati sulla mappa. */
    val all = listOf(
        "chest", "shoulders", "biceps", "triceps", "forearms", "abdominals", "quadriceps", "adductors", "abductors",
        "calves", "traps", "upper_back", "lats", "lower_back", "glutes", "hamstrings",
    )

    /** Gruppi che l'utente può scegliere quando gli chiediamo cosa ha affaticato. */
    val groups: LinkedHashMap<String, List<String>> = linkedMapOf(
        "Gambe" to listOf("quadriceps", "hamstrings", "calves", "glutes", "adductors", "abductors"),
        "Glutei" to listOf("glutes"),
        "Petto" to listOf("chest"),
        "Schiena" to listOf("lats", "upper_back", "lower_back", "traps"),
        "Spalle" to listOf("shoulders"),
        "Braccia" to listOf("biceps", "triceps", "forearms"),
        "Addominali" to listOf("abdominals"),
        "Tutto il corpo" to all,
        "Nessuno" to emptyList(),
    )

    private val large = setOf("quadriceps", "hamstrings", "glutes", "chest", "lats", "upper_back", "lower_back")
    private val small = setOf("biceps", "triceps", "forearms", "abdominals", "calves")

    /** Ore di recupero di base dopo un lavoro medio. */
    fun baseHours(muscle: String): Double = when (muscle) { in large -> 60.0; in small -> 36.0; else -> 48.0 }

    /** Il recupero del giorno (0–100) allunga o accorcia i tempi. */
    fun readinessFactor(recovery: Int?): Double = when {
        recovery == null -> 1.0
        recovery < 34 -> 1.25
        recovery < 67 -> 1.0
        else -> 0.9
    }

    private val legs = mapOf("quadriceps" to 1.0, "hamstrings" to 0.8, "calves" to 0.8, "glutes" to 0.8, "adductors" to 0.4, "abductors" to 0.4)
    private val swim = mapOf("shoulders" to 1.0, "lats" to 0.9, "upper_back" to 0.6, "triceps" to 0.5, "chest" to 0.4)
    private val row = mapOf("lats" to 1.0, "upper_back" to 0.9, "biceps" to 0.6, "quadriceps" to 0.5, "lower_back" to 0.5)
    private val climb = mapOf("forearms" to 1.0, "lats" to 0.9, "biceps" to 0.8, "upper_back" to 0.6, "shoulders" to 0.5)
    private val racket = legs.mapValues { it.value * 0.7 } + mapOf("shoulders" to 0.6, "forearms" to 0.5)
    private val combat = legs.mapValues { it.value * 0.6 } + mapOf("shoulders" to 0.8, "abdominals" to 0.5, "chest" to 0.4, "triceps" to 0.4)
    private val calisthenics = mapOf("chest" to 0.9, "triceps" to 0.8, "abdominals" to 0.8, "lats" to 0.7, "shoulders" to 0.6, "biceps" to 0.5)
    private val whole = all.associateWith { 0.5 }

    /** Muscoli lavorati da uno sport senza pesi, per ogni 10 minuti di intensità media; null se non lo sappiamo. */
    fun sportMuscles(type: Int): Map<String, Double>? = when (type) {
        E.EXERCISE_TYPE_RUNNING, E.EXERCISE_TYPE_RUNNING_TREADMILL, E.EXERCISE_TYPE_WALKING, E.EXERCISE_TYPE_HIKING,
        E.EXERCISE_TYPE_BASKETBALL, E.EXERCISE_TYPE_SOCCER, E.EXERCISE_TYPE_HANDBALL, E.EXERCISE_TYPE_VOLLEYBALL,
        E.EXERCISE_TYPE_RUGBY, E.EXERCISE_TYPE_STAIR_CLIMBING, E.EXERCISE_TYPE_DANCING, E.EXERCISE_TYPE_SKIING,
        E.EXERCISE_TYPE_ICE_SKATING, E.EXERCISE_TYPE_ROLLER_HOCKEY, E.EXERCISE_TYPE_SNOWBOARDING -> legs
        E.EXERCISE_TYPE_BIKING, E.EXERCISE_TYPE_BIKING_STATIONARY -> legs.mapValues { it.value * 0.8 }
        E.EXERCISE_TYPE_SWIMMING_POOL, E.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> swim
        E.EXERCISE_TYPE_ROWING, E.EXERCISE_TYPE_ROWING_MACHINE, E.EXERCISE_TYPE_PADDLING -> row
        E.EXERCISE_TYPE_ROCK_CLIMBING -> climb
        E.EXERCISE_TYPE_TENNIS, E.EXERCISE_TYPE_TABLE_TENNIS, E.EXERCISE_TYPE_BADMINTON, E.EXERCISE_TYPE_SQUASH -> racket
        E.EXERCISE_TYPE_BOXING, E.EXERCISE_TYPE_MARTIAL_ARTS, E.EXERCISE_TYPE_FENCING -> combat
        E.EXERCISE_TYPE_CALISTHENICS -> calisthenics
        E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, E.EXERCISE_TYPE_BOOT_CAMP, E.EXERCISE_TYPE_ELLIPTICAL -> whole
        else -> null
    }

    /**
     * Carico muscolare di un allenamento senza pesi: da [chosen] (gruppi scelti dall'utente), altrimenti dalle regole dello sport.
     * Null se non sappiamo quali muscoli abbia lavorato.
     */
    fun loadFor(type: Int, label: String, startMs: Long, endMs: Long, strain: Double, chosen: List<String>?): MuscleLoad? {
        val minutes = ((endMs - startMs) / 60_000.0).coerceAtLeast(1.0)
        val intensity = (strain / 10.0).coerceIn(0.6, 1.4)
        val weights: Map<String, Double> = when {
            chosen != null -> chosen.flatMap { groups[it].orEmpty() }.distinct().associateWith { 1.0 }
            else -> sportMuscles(type) ?: return null
        }
        val eff = (minutes / 10.0 * intensity).coerceAtMost(10.0)
        return MuscleLoad(startMs, endMs, label, weights.mapValues { it.value * eff })
    }

    /** Unisce pesi di Hevy e altri sport negli ultimi 8 giorni; restituisce anche gli allenamenti a cui chiedere i muscoli. */
    fun build(
        hevy: List<HevyWorkout>, templates: Map<String, HevyTemplate>, others: List<WorkoutItem>,
        overrides: Map<String, List<String>>, hidden: Set<String>, now: Long, recovery: Int?,
        blocked: Map<String, List<String>> = emptyMap(), sessions: List<RecoverySession> = emptyList(),
    ): Pair<BodyReport, List<WorkoutItem>> {
        val from = now - 8 * 24 * 3_600_000L
        val loads = ArrayList<MuscleLoad>()
        hevy.filter { it.startMs >= from }.forEach { w -> loads += MuscleLoad(w.startMs, w.endMs, w.title, HevyStats.workoutMuscles(w, templates)) }
        val pending = ArrayList<WorkoutItem>()
        others.filter { !it.id.startsWith(HevyRepository.PREFIX) && it.id !in hidden && it.start.toEpochMilli() >= from }.forEach { w ->
            val l = loadFor(w.type, w.title, w.start.toEpochMilli(), w.end.toEpochMilli(), w.strain, overrides[w.id])
            if (l != null) loads += l
            else if (w.end.toEpochMilli() - w.start.toEpochMilli() >= 10 * 60_000L && w.start.toEpochMilli() >= now - 4 * 24 * 3_600_000L) pending += w
        }
        return compute(loads, now, recovery, blocked, sessions) to pending
    }

    /** Ore di recupero che una sessione dà ai muscoli coinvolti: fino a 6 h per sessione da almeno 60 minuti. */
    const val SESSION_MAX_BONUS_H = 6.0
    const val BONUS_CAP_H = 12.0

    fun sessionBonusH(s: RecoverySession): Double = (s.durationMin / 60.0).coerceIn(0.0, 1.0) * SESSION_MAX_BONUS_H

    /** Muscoli a cui vale una sessione (zone vuote = tutto il corpo). */
    fun sessionMuscles(s: RecoverySession): Set<String> = s.zones.split(',').map { it.trim() }.filter { it in all }.toSet().ifEmpty { all.toSet() }

    /** Zone ferme per infortuni in corso il giorno [day]: muscolo → titoli degli infortuni. Solo infortuni, non malesseri. */
    fun blockedFrom(issues: List<HealthIssue>, day: java.time.LocalDate): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        HealthRules.injuriesOn(issues, day).forEach { i -> i.zoneList().filter { it in all }.forEach { z -> out.getOrPut(z) { ArrayList() }.add(i.title) } }
        return out
    }

    fun compute(
        loads: List<MuscleLoad>, nowMs: Long, recovery: Int?,
        blocked: Map<String, List<String>> = emptyMap(), sessions: List<RecoverySession> = emptyList(),
    ): BodyReport {
        val factor = readinessFactor(recovery)
        val weekAgo = nowMs - 7 * 24 * 3_600_000L
        val states = all.associateWith { m ->
            var rest = 1.0; var left = 0.0; var last: MuscleLoad? = null; var weekly = 0.0; var bonusH = 0.0; var nSessions = 0
            loads.forEach { l ->
                val s = l.sets[m] ?: return@forEach
                if (s <= 0.0) return@forEach
                if (l.endMs >= weekAgo) weekly += s
                if (last == null || l.endMs > last!!.endMs) last = l
                val after = sessions.filter { r -> r.startMs >= l.endMs && r.startMs <= nowMs && m in sessionMuscles(r) }
                val bonus = after.sumOf { sessionBonusH(it) }.coerceAtMost(BONUS_CAP_H)
                if (bonus > bonusH) { bonusH = bonus; nSessions = after.size }
                val hours = ((nowMs - l.endMs) / 3_600_000.0).coerceAtLeast(0.0) + bonus
                val needed = baseHours(m) * (0.6 + s / 10.0).coerceIn(0.6, 1.6) * factor
                rest *= 1.0 - (1.0 - hours / needed).coerceIn(0.0, 1.0)
                left = maxOf(left, needed - hours)
            }
            MuscleState(
                m, 1.0 - rest, ceil(left.coerceAtLeast(0.0)).toInt(), last?.endMs, last?.label.orEmpty(), weekly,
                blocked = m in blocked, injuries = blocked[m].orEmpty(), recoveryBonusH = Math.round(bonusH).toInt(), recoverySessions = nSessions,
            )
        }
        val list = states.values
        val anyLoad = loads.isNotEmpty()
        val ready = if (!anyLoad) emptyList() else list.filter { !it.blocked && it.fatigue < 0.25 && it.weeklySets < WEEKLY_GOAL }.sortedBy { it.weeklySets }
        val resting = list.filter { !it.blocked && it.fatigue >= 0.25 }.sortedByDescending { it.fatigue }
        return BodyReport(states, ready, resting, recovery, factor, list.filter { it.blocked })
    }

    // ---- scelte dell'utente (quali gruppi ha affaticato un allenamento) ----
    fun overridesToJson(m: Map<String, List<String>>): String = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, org.json.JSONArray(v)) } }.toString()

    fun overridesFromJson(s: String?): Map<String, List<String>> {
        if (s.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(s)
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
        }.getOrDefault(emptyMap())
    }

    /** Accetta nomi di gruppo scritti dal Coach ("gambe, spalle") e restituisce quelli noti. */
    fun parseGroups(text: String): List<String> =
        text.split(',', ';', '/').map { it.trim() }.filter { it.isNotBlank() }
            .mapNotNull { t -> groups.keys.firstOrNull { it.equals(t, ignoreCase = true) } }.distinct()

    fun statusText(s: MuscleState): String = when {
        s.blocked -> "Bloccato · " + s.injuries.joinToString(", ")
        s.lastMs == null -> "Non allenato di recente"
        s.fatigue < 0.25 -> "Riposato"
        s.fatigue < 0.6 -> "In recupero · ancora circa ${s.hoursLeft} h"
        else -> "Affaticato · ancora circa ${s.hoursLeft} h"
    }
}
