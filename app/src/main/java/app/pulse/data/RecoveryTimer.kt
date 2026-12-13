package app.pulse.data

/** Un passo del timer guidato: nome, durata e zone coinvolte. */
data class TimerStep(val name: String, val seconds: Int, val zones: List<String> = emptyList())

data class TimerPlan(val type: String, val steps: List<TimerStep>) {
    val totalSec: Int get() = steps.sumOf { it.seconds }
}

/**
 * Stato del timer. Il tempo si calcola dagli istanti (non da un contatore), così resta giusto anche se
 * l'app resta in secondo piano. Il tempo saltato con "Salta" non conta come tempo di recupero svolto.
 */
data class TimerRun(
    val plan: TimerPlan,
    val activeMs: Long = 0,
    val skippedMs: Long = 0,
    val runningSince: Long? = null,
    val registered: Boolean = false,
) {
    private val totalMs get() = plan.totalSec * 1000L

    fun active(now: Long): Long = activeMs + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0L)
    fun position(now: Long): Long = (active(now) + skippedMs).coerceAtMost(totalMs)
    fun finished(now: Long): Boolean = position(now) >= totalMs

    /** Secondi che mancano alla fine di tutta la sessione. */
    fun remainingSec(now: Long): Int = ((totalMs - position(now) + 999) / 1000).toInt().coerceAtLeast(0)
    val running: Boolean get() = runningSince != null

    private fun stepStartMs(index: Int): Long = plan.steps.take(index).sumOf { it.seconds * 1000L }

    fun stepIndex(now: Long): Int {
        val pos = position(now)
        var acc = 0L
        plan.steps.forEachIndexed { i, s -> acc += s.seconds * 1000L; if (pos < acc) return i }
        return plan.steps.lastIndex
    }

    /** Secondi che mancano alla fine del passo in corso (arrotondati per eccesso). */
    fun stepRemainingSec(now: Long): Int {
        if (finished(now)) return 0
        val i = stepIndex(now)
        val end = stepStartMs(i) + plan.steps[i].seconds * 1000L
        return ((end - position(now) + 999) / 1000).toInt().coerceAtLeast(0)
    }

    fun pause(now: Long): TimerRun = if (runningSince == null) this else copy(activeMs = active(now), runningSince = null)
    fun resume(now: Long): TimerRun = if (runningSince != null || registered) this else copy(runningSince = now)

    /** Passa al passo successivo; sull'ultimo passo equivale a finire. */
    fun skip(now: Long): TimerRun {
        if (finished(now)) return this
        val i = stepIndex(now)
        val end = stepStartMs(i) + plan.steps[i].seconds * 1000L
        return copy(activeMs = active(now), skippedMs = skippedMs + (end - position(now)), runningSince = if (running) now else null)
    }

    /** Minuti di recupero davvero svolti (0 se meno di mezzo minuto). */
    fun sessionMinutes(now: Long): Int {
        val a = active(now)
        return if (a < 30_000L) 0 else Math.round(a / 60_000.0).toInt().coerceAtLeast(1)
    }

    /** Zone dei passi iniziati. */
    fun doneZones(now: Long): List<String> {
        val pos = position(now)
        return plan.steps.filterIndexed { i, _ -> stepStartMs(i) < pos || pos >= totalMs }.flatMap { it.zones }.distinct()
    }

    /** Chiude il timer a fine corsa: tempo attivo = durata del piano meno i passi saltati, fermo e registrato. */
    fun completed(): TimerRun = copy(activeMs = (totalMs - skippedMs).coerceAtLeast(0), runningSince = null, registered = true)
}

object RecoveryPlans {
    const val MAX_STEPS = 20
    const val MIN_STEP_SEC = 10
    const val MAX_STEP_SEC = 1800

    private val stepRe = Regex("""^(.*?)[\s,:\-–]*(\d+)\s*(min|m|minuti|s|sec|secondi)?\.?$""", RegexOption.IGNORE_CASE)

    /** Zone nominate in un testo libero ("Polpaccio sinistro" → calves), anche al singolare. */
    fun zonesIn(text: String, ids: Collection<String>, nameOf: (String) -> String): List<String> {
        val words = text.lowercase().split(' ', ',', '/').map { it.trim() }.filter { it.length >= 4 }
        return ids.filter { id ->
            val n = nameOf(id).lowercase()
            words.any { w -> n.startsWith(w) || n.startsWith(w.dropLast(1)) }
        }.distinct()
    }

    /** "Polpaccio sinistro 60; Quadricipiti 2 min" → passi. Durata in secondi, o in minuti con "min". Voci non valide si scartano. */
    fun parseSteps(text: String?, ids: Collection<String>, nameOf: (String) -> String): List<TimerStep> {
        if (text.isNullOrBlank()) return emptyList()
        val out = ArrayList<TimerStep>()
        for (raw in text.split(';', '\n')) {
            if (out.size >= MAX_STEPS) break
            val m = stepRe.find(raw.trim()) ?: continue
            val name = m.groupValues[1].trim()
            val n = m.groupValues[2].toIntOrNull()
            if (name.isEmpty() || n == null) continue
            val unit = m.groupValues[3].lowercase()
            val sec = if (unit == "min" || unit == "m" || unit == "minuti") n * 60 else n
            if (sec !in MIN_STEP_SEC..MAX_STEP_SEC) continue
            out += TimerStep(name, sec, zonesIn(name, ids, nameOf))
        }
        return out
    }

    /** Un solo passo di [minutes] minuti. */
    fun simple(type: String, minutes: Int, zones: List<String> = emptyList()): TimerPlan =
        TimerPlan(type, listOf(TimerStep(type, (minutes * 60).coerceIn(MIN_STEP_SEC, MAX_STEP_SEC), zones)))

    /** Divide [minutes] in parti uguali tra le zone (almeno un minuto ciascuna). */
    fun split(type: String, minutes: Int, zones: List<String>, nameOf: (String) -> String): TimerPlan {
        if (zones.isEmpty()) return simple(type, minutes)
        val each = ((minutes * 60) / zones.size).coerceAtLeast(60)
        return TimerPlan(type, zones.map { TimerStep(nameOf(it), each, listOf(it)) })
    }
}
