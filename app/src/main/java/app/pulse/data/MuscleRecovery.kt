package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Un allenamento visto dai muscoli: quante "serie efficaci" ha dato a ciascun gruppo (principale 1, secondari 0,5). */
data class MuscleLoad(
    val startMs: Long, val endMs: Long, val label: String, val sets: Map<String, Double>, val workoutId: String? = null,
    /** Serie pesate per quanto erano dure: contano solo per i tempi di recupero, non per le serie settimanali. Nullo = [sets]. */
    val effort: Map<String, Double>? = null,
    /** Lo sport ([MuscleRecovery.sportKey]): ognuno impara dal dolore per conto suo. */
    val sport: String = "",
    /** Quanto eri abituato a questo sport, per muscolo ([MuscleRecovery.habitFactor]); vuoto se lo storico è troppo corto. */
    val habit: Map<String, Double> = emptyMap(),
)

/** Il tempo di recupero che un allenamento lascia a un muscolo, tenendo conto di quelli prima. */
data class MuscleWindow(
    val load: MuscleLoad,
    val carriedHours: Double,
    val neededHours: Double,
    /** Allenamenti fatti mentre il muscolo non aveva ancora recuperato hanno lo stesso numero. */
    val block: Int,
    /** Quando il muscolo è stimato recuperato dopo questo allenamento e quelli prima. */
    val readyAtMs: Long,
)

data class MuscleState(
    val muscle: String,
    /** 0 = riposato, 1 = appena allenato. */
    val fatigue: Double,
    val hoursLeft: Int,
    val lastMs: Long?,
    val lastLabel: String,
    val weeklySets: Double,
    /** Id dell'ultimo allenamento che ha lavorato il muscolo (per aprirne il dettaglio). */
    val lastId: String? = null,
    /** Zona ferma per un infortunio in corso: non si consiglia di allenarla. */
    val blocked: Boolean = false,
    /** Titoli degli infortuni che la bloccano. */
    val injuries: List<String> = emptyList(),
    /**
     * Ultima sessione di recupero dopo l'ultimo lavoro. Solo informativa: non cambia lo stato del muscolo,
     * perché gli studi non mostrano un effetto affidabile sul tempo di recupero muscolare.
     */
    val lastRecovery: RecoverySession? = null,
    /** Ore aggiunte all'ultimo lavoro perché il muscolo non aveva ancora recuperato da quello prima. */
    val carriedHours: Int = 0,
    /** Correzione per l'abitudine sull'ultimo lavoro (1 = nella norma). */
    val habit: Double = 1.0,
)

/** Cosa ha già fatto e cosa conviene fare, calcolato dai carichi e dalla prontezza del giorno. */
data class BodyReport(
    val states: Map<String, MuscleState>,
    val ready: List<MuscleState>,
    val resting: List<MuscleState>,
    val blocked: List<MuscleState> = emptyList(),
    /** Falso se negli ultimi giorni non c'è nessun carico muscolare registrato: allora «riposato» non vuol dire niente. */
    val hasLoads: Boolean = true,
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

    /** Ore di recupero di base dopo un lavoro medio, uguali per tutti i muscoli: a distinguerli sono le serie e i tuoi dati. **[scelto]** */
    const val BASE_HOURS = 48.0

    /** Ore stimate per [effortSets] serie pesate; [personal] è la correzione dal dolore segnalato ([DomsInfo.factors]). */
    fun neededHours(effortSets: Double, personal: Double = 1.0): Double = BASE_HOURS * (0.6 + effortSets / 10.0).coerceIn(0.6, 1.6) * personal

    /** Quanta parte di ciò che mancava si aggiunge se alleni un muscolo che non ha recuperato. **[scelto]** */
    const val CARRY = 0.5
    /** Tetto alle ore di recupero di un allenamento, qualunque sia l'accumulo. **[scelto]** */
    const val MAX_HOURS = 120.0
    /** Settimane guardate per capire a cosa sei abituato. */
    private const val HABIT_MS = 28 * 24 * 3_600_000L

    /** I pesi (Hevy e allenamenti di forza) contano come un solo sport; gli altri ciascuno per sé. */
    fun sportKey(type: Int): String =
        if (type == E.EXERCISE_TYPE_STRENGTH_TRAINING || type == E.EXERCISE_TYPE_WEIGHTLIFTING) GYM else "sport:$type"

    const val GYM = "palestra"

    fun sportName(key: String): String =
        if (key == GYM) "Palestra" else SportNames.name(key.removePrefix("sport:").toIntOrNull() ?: -1)

    /** Chiave della correzione personale: muscolo e sport. */
    fun personalKey(muscle: String, sport: String): String = "$muscle|$sport"

    /**
     * Correzione per l'abitudine, dal numero di volte in cui quello sport ha lavorato il muscolo nelle 4 settimane prima:
     * mai x1,15, una volta a settimana x1, due o più x0,85. Che l'abitudine riduca il danno muscolare ha base negli studi
     * (effetto della seduta ripetuta); i numeri sono **[scelti]**.
     */
    fun habitFactor(previousSessions: Int): Double = (1.15 - 0.0375 * previousSessions).coerceIn(0.85, 1.15)

    /**
     * Aggiunge l'abitudine a ogni carico. [gymStartMs] e [otherStartMs] sono il primo allenamento che conosciamo per i
     * pesi e per gli altri sport (Hevy può avere uno storico molto più lungo di quello dell'orologio).
     */
    fun withHabit(loads: List<MuscleLoad>, gymStartMs: Long, otherStartMs: Long = gymStartMs): List<MuscleLoad> = loads.map { l ->
        // Senza 4 settimane di storico prima dell'allenamento non si sa a cosa eri abituato: nessuna correzione.
        if ((if (l.sport == GYM) gymStartMs else otherStartMs) > l.startMs - HABIT_MS) return@map l
        val before = loads.filter { it.sport == l.sport && it.startMs < l.startMs && it.startMs >= l.startMs - HABIT_MS }
        l.copy(habit = l.sets.keys.associateWith { m -> habitFactor(before.count { (it.sets[m] ?: 0.0) >= 1.0 }) })
    }

    /**
     * I tempi di recupero di un muscolo, un allenamento dopo l'altro: se ne arriva uno mentre il muscolo non ha
     * ancora recuperato, una parte ([CARRY]) di ciò che mancava si aggiunge.
     */
    fun timeline(loads: List<MuscleLoad>, muscle: String, personal: Map<String, Double> = emptyMap()): List<MuscleWindow> {
        var readyAt = Long.MIN_VALUE
        var block = -1
        return loads.sortedWith(compareBy<MuscleLoad> { it.startMs }.thenBy { it.endMs }).mapNotNull { l ->
            val s = l.sets[muscle] ?: return@mapNotNull null
            if (s <= 0.0) return@mapNotNull null
            val own = neededHours(l.effort?.get(muscle) ?: s, personal[personalKey(muscle, l.sport)] ?: 1.0) * (l.habit[muscle] ?: 1.0)
            val missing = if (readyAt > l.startMs) (readyAt - l.startMs) / 3_600_000.0 else 0.0
            if (missing <= 0.0) block++
            val needed = minOf(MAX_HOURS, own + CARRY * missing)
            readyAt = maxOf(readyAt, l.endMs + (needed * 3_600_000).toLong())
            MuscleWindow(l, needed - minOf(own, needed), needed, block, readyAt)
        }
    }

    /**
     * Quanto pesa una serie sui tempi di recupero. La direzione (cedimento e volume allungano) viene da studi piccoli,
     * i valori sono **[scelti]**.
     */
    fun setEffort(s: HevySet): Double {
        val rpe = s.rpe
        return when {
            s.type == "failure" || (rpe != null && rpe >= 9.5) -> 1.25
            (rpe != null && rpe <= 7.5) || (s.reps != null && s.reps in 1..3 && (s.weightKg ?: 0.0) > 0) -> 0.75
            else -> 1.0
        }
    }

    /**
     * Serie pesate per muscolo di un allenamento di Hevy. Se nessuna serie ha RPE o cedimento, vale il voto 1-5 dato
     * all'allenamento: 5 le alza (x1,15), 1 o 2 le abbassa (x0,85).
     */
    fun effortSets(w: HevyWorkout, templates: Map<String, HevyTemplate>, vote: Int?): Map<String, Double> {
        val marked = w.exercises.any { e -> e.sets.any { it.counts && (it.type == "failure" || it.rpe != null) } }
        val session = if (marked) 1.0 else when (vote) { 5 -> 1.15; 1, 2 -> 0.85; else -> 1.0 }
        val out = HashMap<String, Double>()
        w.exercises.forEach { e ->
            val t = templates[e.templateId] ?: return@forEach
            val n = e.sets.filter { it.counts }.sumOf { setEffort(it) } * session
            if (n == 0.0) return@forEach
            if (t.primary.isNotBlank()) out[t.primary] = (out[t.primary] ?: 0.0) + n
            t.secondary.forEach { s -> out[s] = (out[s] ?: 0.0) + n / 2 }
        }
        return out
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
        return MuscleLoad(startMs, endMs, label, weights.mapValues { it.value * eff }, sport = sportKey(type))
    }

    /** Unisce pesi di Hevy e altri sport negli ultimi 8 giorni; restituisce anche gli allenamenti a cui chiedere i muscoli. */
    fun build(
        hevy: List<HevyWorkout>, templates: Map<String, HevyTemplate>, others: List<WorkoutItem>,
        overrides: Map<String, List<String>>, hidden: Set<String>, now: Long,
        blocked: Map<String, List<String>> = emptyMap(), sessions: List<RecoverySession> = emptyList(),
        votes: Map<String, Int> = emptyMap(), personal: Map<String, Double> = emptyMap(),
    ): Pair<BodyReport, List<WorkoutItem>> {
        val (loads, pending) = loadsFor(hevy, templates, others, overrides, hidden, now, votes)
        return compute(loads, now, blocked, sessions, personal) to pending
    }

    /** I carichi muscolari degli ultimi 8 giorni (pesi di Hevy e altri sport) e gli allenamenti a cui chiedere i muscoli. */
    fun loadsFor(
        hevy: List<HevyWorkout>, templates: Map<String, HevyTemplate>, others: List<WorkoutItem>,
        overrides: Map<String, List<String>>, hidden: Set<String>, now: Long, votes: Map<String, Int> = emptyMap(),
    ): Pair<List<MuscleLoad>, List<WorkoutItem>> {
        val from = now - 8 * 24 * 3_600_000L
        // Le 4 settimane prima servono solo a capire a cosa sei abituato.
        val habitFrom = from - HABIT_MS
        val loads = ArrayList<MuscleLoad>()
        hevy.filter { it.startMs >= habitFrom }.forEach { w ->
            val id = HevyRepository.PREFIX + w.id
            loads += MuscleLoad(w.startMs, w.endMs, w.title, HevyStats.workoutMuscles(w, templates), id, effortSets(w, templates, votes[id]), GYM)
        }
        val pending = ArrayList<WorkoutItem>()
        others.filter { !it.id.startsWith(HevyRepository.PREFIX) && it.id !in hidden && it.start.toEpochMilli() >= habitFrom }.forEach { w ->
            val l = loadFor(w.type, w.title, w.start.toEpochMilli(), w.end.toEpochMilli(), w.strain, overrides[w.id])?.copy(workoutId = w.id)
            if (l != null) loads += l
            else if (w.end.toEpochMilli() - w.start.toEpochMilli() >= 10 * 60_000L && w.start.toEpochMilli() >= now - 4 * 24 * 3_600_000L) pending += w
        }
        val otherStart = others.minOfOrNull { it.start.toEpochMilli() } ?: now
        val gymStart = minOf(hevy.minOfOrNull { it.startMs } ?: now, otherStart)
        return withHabit(loads, gymStart, otherStart).filter { it.startMs >= from } to pending
    }

    /** Muscoli a cui vale una sessione (zone vuote = tutto il corpo). */
    fun sessionMuscles(s: RecoverySession): Set<String> = s.zones.split(',').map { it.trim() }.filter { it in all }.toSet().ifEmpty { all.toSet() }

    /** Zone ferme per infortuni in corso il giorno [day]: muscolo → titoli degli infortuni. Solo infortuni, non malesseri. */
    fun blockedFrom(issues: List<HealthIssue>, day: java.time.LocalDate): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        HealthRules.injuriesOn(issues, day).forEach { i -> i.zoneList().filter { it in all }.forEach { z -> out.getOrPut(z) { ArrayList() }.add(i.title) } }
        return out
    }

    fun compute(
        loads: List<MuscleLoad>, nowMs: Long,
        blocked: Map<String, List<String>> = emptyMap(), sessions: List<RecoverySession> = emptyList(),
        personal: Map<String, Double> = emptyMap(),
    ): BodyReport {
        val weekAgo = nowMs - 7 * 24 * 3_600_000L
        val states = all.associateWith { m ->
            var rest = 1.0; var left = 0.0; var last: MuscleWindow? = null; var weekly = 0.0
            timeline(loads, m, personal).forEach { w ->
                val l = w.load
                if (l.endMs >= weekAgo) weekly += l.sets.getValue(m)
                if (last == null || l.endMs > last!!.load.endMs) last = w
                val hours = ((nowMs - l.endMs) / 3_600_000.0).coerceAtLeast(0.0)
                rest *= 1.0 - (1.0 - hours / w.neededHours).coerceIn(0.0, 1.0)
                left = maxOf(left, w.neededHours - hours)
            }
            val lastLoad = last?.load
            val lastEnd = lastLoad?.endMs
            val rec = if (lastEnd == null) null else sessions.filter { r -> r.startMs >= lastEnd && r.startMs <= nowMs && m in sessionMuscles(r) }.maxByOrNull { it.startMs }
            MuscleState(
                m, 1.0 - rest, ceil(left.coerceAtLeast(0.0)).toInt(), lastEnd, lastLoad?.label.orEmpty(), weekly, lastLoad?.workoutId,
                blocked = m in blocked, injuries = blocked[m].orEmpty(), lastRecovery = rec,
                carriedHours = (last?.carriedHours ?: 0.0).roundToInt(), habit = lastLoad?.habit?.get(m) ?: 1.0,
            )
        }
        val list = states.values
        val anyLoad = loads.isNotEmpty()
        val ready = if (!anyLoad) emptyList() else list.filter { !it.blocked && it.fatigue < 0.25 && it.weeklySets < WEEKLY_GOAL }.sortedBy { it.weeklySets }
        val resting = list.filter { !it.blocked && it.fatigue >= 0.25 }.sortedByDescending { it.fatigue }
        return BodyReport(states, ready, resting, list.filter { it.blocked }, hasLoads = anyLoad)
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

    const val NO_LOAD_TEXT = "Nessun carico muscolare registrato di recente."

    fun statusText(s: MuscleState): String = when {
        s.blocked -> "Bloccato · " + s.injuries.joinToString(", ")
        s.lastMs == null -> "Non allenato di recente"
        s.fatigue < 0.25 -> "Riposato"
        s.fatigue < 0.6 -> "In recupero"
        else -> "Affaticato"
    }
}
