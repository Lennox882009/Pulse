package app.pulse.data

import android.content.Context
import java.time.Instant
import org.json.JSONObject

/**
 * Porta gli allenamenti di Hevy dentro Pulse: ne tiene il dettaglio (esercizi e serie) e li affianca agli altri
 * nell'elenco come righe "hevy-<id>". Se Health Connect ha registrato la stessa seduta (es. il Fitbit), le due si fondono:
 * resta la scheda di Hevy, con battito e calorie letti da Health Connect, e l'altra viene nascosta.
 */
class HevyRepository(private val context: Context, private val prefs: Prefs, private val health: HealthRepository) {
    private val db = PulseDatabaseProvider.get(context.applicationContext)
    private val dao = db.hevyDao()
    private val hh = db.healthHistoryDao()

    data class Result(val added: Int, val error: String?)

    companion object {
        const val PREFIX = "hevy-"
        const val SOURCE = "hevy"

        /** L'elenco standard di Hevy ha centinaia di esercizi: sotto questa soglia è solo quello già usato. */
        const val FULL_CATALOG_MIN = 150
        @Volatile private var lastCatalogTry = 0L
        private const val ENRICH_DAYS = 90L
        private const val MAX_PAGES = 400
        fun entryId(hevyId: String) = PREFIX + hevyId

        /** Quanto due intervalli si sovrappongono rispetto al più corto (0..1). */
        fun overlap(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Double {
            val inter = minOf(aEnd, bEnd) - maxOf(aStart, bStart)
            val shorter = minOf(aEnd - aStart, bEnd - bStart)
            return if (inter <= 0 || shorter <= 0) 0.0 else inter.toDouble() / shorter
        }
    }

    /** null se la chiave funziona, altrimenti il motivo. */
    suspend fun testKey(key: String): String? = try {
        HevyClient.workouts(key, 1, 1); null
    } catch (e: HevyException) {
        e.message
    } catch (e: Exception) {
        "Non riesco a contattare Hevy."
    }

    suspend fun sync(full: Boolean = false): Result {
        val key = prefs.hevyKey
        if (key.isBlank()) return Result(0, "Inserisci la chiave di Hevy nelle Impostazioni.")
        return try {
            val last = if (full) 0L else prefs.hevyLastSyncMs
            val startedAt = System.currentTimeMillis()
            val known = dao.workoutIds().toSet()
            val fetched = LinkedHashMap<String, HevyWorkout>()
            var page = 1
            while (page <= MAX_PAGES) {
                val p = HevyClient.workouts(key, page)
                p.items.forEach { fetched[it.id] = it }
                // Dal più recente: se tutta la pagina è già nota e vecchia, il resto non è cambiato.
                val allKnownOld = last > 0 && p.items.isNotEmpty() && p.items.all { it.id in known && it.updatedMs <= last }
                if (allKnownOld || page >= p.pageCount || p.items.isEmpty()) break
                page++
            }
            if (last > 0) removeDeleted(key, last)
            if (fetched.isNotEmpty()) {
                ensureTemplates(key, fetched.values.flatMap { w -> w.exercises.map { it.templateId } }.toSet())
                dao.upsertWorkouts(fetched.values.map { HevyWorkoutRow(it.id, toJson(it), it.updatedMs, it.startMs) })
                fetched.values.forEach { saveEntry(it) }
            }
            mergeRecent()
            prefs.hevyLastSyncMs = startedAt - 60_000
            Result(fetched.keys.count { it !in known }, null)
        } catch (e: HevyException) {
            Result(0, e.message)
        } catch (e: Exception) {
            Result(0, "Non sono riuscito a sincronizzare Hevy.")
        }
    }

    private suspend fun removeDeleted(key: String, last: Long) {
        runCatching {
            val since = Instant.ofEpochMilli(last - 86_400_000L).toString()
            var page = 1
            while (page <= 50) {
                val p = HevyClient.events(key, since, page)
                p.items.filterIsInstance<HevyEvent.Deleted>().forEach { dao.deleteWorkout(it.id); dao.deleteWorkoutEntry(entryId(it.id)) }
                if (page >= p.pageCount || p.items.isEmpty()) break
                page++
            }
        }
    }

    /**
     * Dopo la sincronizzazione in Pulse ci sono solo gli esercizi già usati: il Coach doveva indovinare gli altri nomi.
     * Scarica l'elenco completo di Hevy una volta (e di nuovo solo se resta incompleto, al massimo ogni 6 ore).
     * Ritorna true se l'elenco è cambiato.
     */
    suspend fun ensureFullCatalog(minSize: Int = FULL_CATALOG_MIN): Boolean {
        val key = prefs.hevyKey
        if (key.isBlank()) return false
        val now = System.currentTimeMillis()
        if (dao.templates().size >= minSize || now - lastCatalogTry < 6 * 3_600_000L) return false
        lastCatalogTry = now
        return runCatching { ensureTemplates(key, emptySet(), force = true) }.isSuccess
    }

    private suspend fun ensureTemplates(key: String, needed: Set<String>, force: Boolean = false) {
        val have = dao.templates().map { it.id }.toSet()
        if (!force && have.isNotEmpty() && needed.all { it.isBlank() || it in have }) return
        val rows = ArrayList<HevyTemplateRow>()
        var page = 1
        while (page <= 60) {
            val p = HevyClient.templates(key, page)
            rows += p.items.map { HevyTemplateRow(it.id, it.title, it.type, it.primary, it.secondary.joinToString(","), it.equipment) }
            if (page >= p.pageCount || p.items.isEmpty()) break
            page++
        }
        if (rows.isNotEmpty()) dao.upsertTemplates(rows)
    }

    /** La voce dell'elenco per un allenamento di Hevy; battito, calorie e sforzo da Health Connect se ci sono. */
    private suspend fun saveEntry(w: HevyWorkout) {
        val id = entryId(w.id)
        val old = hh.workoutsByIds(listOf(id)).firstOrNull()
        val recent = w.endMs >= System.currentTimeMillis() - ENRICH_DAYS * 86_400_000L
        val stats = if (recent) runCatching { health.slotStats(Instant.ofEpochMilli(w.startMs), Instant.ofEpochMilli(w.endMs), prefs.maxHr) }.getOrNull() else null
        val hasHr = stats != null && stats.samples > 0
        // Sforzo dei pesi: battito e serie insieme (caso A), solo serie (caso B). Una seduta già salvata e non riletta resta com'è.
        val mech = MechanicalStrain.trimp(w)
        val strainPair: Pair<Double, String?> = when {
            mech <= 0.0 -> (if (hasHr) stats!!.strain ?: 0.0 else old?.strain ?: 0.0) to old?.strainSource
            stats == null && old != null -> old.strain to old.strainSource
            else -> {
                val cardio = if (hasHr) stats!!.strain?.let { StrainSpace.trimpOf(it) } else null
                val r = MechanicalStrain.combine(mech, cardio, if (hasHr) stats!!.coverage else 0.0)
                StrainSpace.strainOf(r.trimp) to r.source
            }
        }
        hh.upsertWorkouts(
            listOf(
                WorkoutEntity(
                    id = id, title = w.title, startMs = w.startMs, endMs = w.endMs,
                    avgHr = if (hasHr) stats!!.avgHr else old?.avgHr,
                    maxHr = if (hasHr) stats!!.maxHr else old?.maxHr,
                    strain = strainPair.first,
                    strainSource = strainPair.second,
                    kcal = if (hasHr) stats!!.kcal else old?.kcal,
                    type = androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
                    source = SOURCE,
                    zones = if (hasHr && stats!!.zones != null) WorkoutStats.encodeZones(stats.zones) else old?.zones.orEmpty(),
                ),
            ),
        )
    }

    /** Nasconde le sedute di Health Connect che sono la stessa di una di Hevy, e completa battito e calorie se mancavano. */
    suspend fun mergeRecent() {
        val from = System.currentTimeMillis() - ENRICH_DAYS * 86_400_000L
        val all = hh.workoutsFrom(from - 6 * 3_600_000L)
        val mine = all.filter { it.source == SOURCE }
        if (mine.isEmpty()) return
        val others = all.filter { it.source != SOURCE }
        val hidden = prefs.hiddenWorkouts.toMutableSet()
        val updates = ArrayList<WorkoutEntity>()
        for (h in mine) {
            val twin = others.filter { it.id !in hidden }
                .map { it to overlap(h.startMs, h.endMs, it.startMs, it.endMs) }.filter { it.second >= 0.5 }.maxByOrNull { it.second }?.first ?: continue
            hidden += twin.id
            if (h.avgHr == null && twin.avgHr != null) {
                // Il gemello di Health Connect porta il battito: una seduta solo meccanica diventa ibrida (0,60 serie + 0,40 cardio).
                val strain = if (h.strainSource == MechanicalStrain.SOURCE_MECH_ONLY && h.strain > 0.0)
                    StrainSpace.strainOf(MechanicalStrain.combine(StrainSpace.trimpOf(h.strain), StrainSpace.trimpOf(twin.strain), 1.0).trimp)
                else twin.strain
                val source = if (h.strainSource == MechanicalStrain.SOURCE_MECH_ONLY && h.strain > 0.0) MechanicalStrain.SOURCE_HYBRID else h.strainSource
                updates += h.copy(avgHr = twin.avgHr, maxHr = twin.maxHr, strain = strain, strainSource = source, kcal = twin.kcal ?: h.kcal, zones = twin.zones)
            }
        }
        if (hidden != prefs.hiddenWorkouts) prefs.hiddenWorkouts = hidden
        if (updates.isNotEmpty()) hh.upsertWorkouts(updates)
    }

    /** Crea in Hevy una routine con gli esercizi indicati; restituisce il motivo se non ci riesce. */
    /** Esito della creazione: [error] se non è stata creata; [replaced] i nomi cambiati con quelli di Hevy; [dropped] quelli lasciati fuori. */
    data class RoutineResult(val error: String?, val replaced: List<Pair<String, String>> = emptyList(), val dropped: List<String> = emptyList())

    suspend fun createRoutine(title: String, notes: String, planned: List<PlannedExercise>): RoutineResult {
        val key = prefs.hevyKey
        if (key.isBlank()) return RoutineResult("Prima collega Hevy in Impostazioni → Collegamenti.")
        return try {
            var all = templates().values
            var matched = planned.map { it to HevyRoutine.resolve(it.name, all) }
            if (matched.any { it.second == null }) {
                ensureTemplates(key, emptySet(), force = true) // l'elenco completo degli esercizi di Hevy
                all = templates().values
                matched = planned.map { it to HevyRoutine.resolve(it.name, all) }
            }
            val ok = matched.filter { it.second != null }
            val dropped = matched.filter { it.second == null }.map { it.first.name }
            if (ok.isEmpty()) return RoutineResult("Non ho trovato in Hevy nessuno degli esercizi: ${dropped.joinToString(", ")}.", dropped = dropped)
            val replaced = ok.filter { (p, r) -> r!!.score < 1.0 && !p.name.equals(r.template.title, ignoreCase = true) }.map { (p, r) -> p.name to r!!.template.title }
            HevyClient.createRoutine(key, HevyRoutine.body(title, notes, ok.map { it.first to it.second!!.template }))
            RoutineResult(null, replaced, dropped)
        } catch (e: HevyException) {
            RoutineResult(e.message ?: "Hevy non ha risposto.")
        } catch (e: Exception) {
            RoutineResult("Non sono riuscito a creare la routine: ${e.message}")
        }
    }

    suspend fun workouts(): List<HevyWorkout> = dao.workouts().mapNotNull { fromJson(it.json) }

    suspend fun templates(): Map<String, HevyTemplate> = dao.templates().associate {
        it.id to HevyTemplate(it.id, it.title, it.type, it.primaryMuscle, it.secondary.split(',').filter { s -> s.isNotBlank() }, it.equipment)
    }

    suspend fun detail(entryId: String): HevyWorkout? =
        if (!entryId.startsWith(PREFIX)) null else dao.workout(entryId.removePrefix(PREFIX))?.let { fromJson(it.json) }

    /** Toglie da Pulse tutto ciò che viene da Hevy (non tocca Hevy). */
    suspend fun wipe() {
        dao.clearWorkouts(); dao.clearTemplates(); dao.clearWorkoutEntries()
        prefs.hevyLastSyncMs = 0
    }

    // ---- JSON del dettaglio ----

    private fun toJson(w: HevyWorkout): String = JSONObject()
        .put("id", w.id).put("title", w.title).put("description", w.description)
        .put("start", w.startMs).put("end", w.endMs).put("updated", w.updatedMs)
        .put("exercises", org.json.JSONArray().also { arr ->
            w.exercises.forEach { e ->
                arr.put(
                    JSONObject().put("i", e.index).put("t", e.title).put("n", e.notes).put("tpl", e.templateId)
                        .put("ss", e.supersetId ?: JSONObject.NULL)
                        .put("sets", org.json.JSONArray().also { sa ->
                            e.sets.forEach { s ->
                                sa.put(
                                    JSONObject().put("i", s.index).put("ty", s.type)
                                        .put("w", s.weightKg ?: JSONObject.NULL).put("r", s.reps ?: JSONObject.NULL)
                                        .put("d", s.distanceM ?: JSONObject.NULL).put("s", s.durationS ?: JSONObject.NULL).put("rpe", s.rpe ?: JSONObject.NULL),
                                )
                            }
                        }),
                )
            }
        }).toString()

    private fun fromJson(json: String): HevyWorkout? = runCatching {
        val o = JSONObject(json)
        fun JSONObject.d(k: String) = if (isNull(k)) null else optDouble(k)
        HevyWorkout(
            id = o.getString("id"), title = o.getString("title"), description = o.optString("description"),
            startMs = o.getLong("start"), endMs = o.getLong("end"), updatedMs = o.optLong("updated"),
            exercises = o.getJSONArray("exercises").let { arr ->
                (0 until arr.length()).map { arr.getJSONObject(it) }.map { e ->
                    HevyExercise(
                        e.optInt("i"), e.optString("t"), e.optString("n"), e.optString("tpl"), if (e.isNull("ss")) null else e.optInt("ss"),
                        e.getJSONArray("sets").let { sa ->
                            (0 until sa.length()).map { sa.getJSONObject(it) }.map { s ->
                                HevySet(s.optInt("i"), s.optString("ty", "normal"), s.d("w"), s.d("r")?.toInt(), s.d("d"), s.d("s")?.toInt(), s.d("rpe"))
                            }
                        },
                    )
                }
            },
        )
    }.getOrNull()
}
