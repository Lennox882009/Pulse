package app.pulse.data

data class Attempt(val model: ModelEntry, val key: ApiKeyEntry)

/** Sceglie con quale modello e quale chiave rispondere, tenendo conto dei limiti. */
object Router {
    /** Una coppia modello+chiave è libera se non è bloccata e non ha raggiunto i limiti al minuto, ai token e al giorno. */
    fun isAvailable(model: ModelEntry, key: ApiKeyEntry, usage: UsageSnapshot, now: Long): Boolean {
        if (usage.blockedUntil(key.id, model.id) > now) return false
        val l = model.limits
        if (l.rpd > 0 && usage.usedToday(key.id, model.id, now) >= l.rpd) return false
        if (l.rpm > 0 && usage.usedLastMinute(key.id, model.id, now) >= l.rpm) return false
        if (l.tpm > 0 && usage.tokensLastMinute(key.id, model.id, now) >= l.tpm) return false
        return true
    }

    private fun remaining(model: ModelEntry, key: ApiKeyEntry, usage: UsageSnapshot, now: Long): Int =
        if (model.limits.rpd > 0) model.limits.rpd - usage.usedToday(key.id, model.id, now) else Int.MAX_VALUE

    /**
     * Ordine dei tentativi. Con la scelta automatica le richieste difficili vanno al migliore tra i modelli disponibili
     * e quelle semplici al secondo: mai più in basso dei due migliori disponibili. Poi, in caso di errore, si prova il resto.
     * Per ogni modello si preferisce la chiave con più richieste rimaste.
     */
    fun plan(models: List<ModelEntry>, keys: List<ApiKeyEntry>, usage: UsageSnapshot, now: Long, complex: Boolean, auto: Boolean): List<Attempt> {
        val available = models.filter { m -> keys.any { isAvailable(m, it, usage, now) } }
        if (available.isEmpty()) return emptyList()
        val chosen = if (auto && available.size >= 2 && !complex) available[1] else available[0]
        val ordered = listOf(chosen) + available.filter { it != chosen }
        return ordered.flatMap { m ->
            keys.filter { isAvailable(m, it, usage, now) }
                .sortedByDescending { remaining(m, it, usage, now) }
                .map { Attempt(m, it) }
        }
    }

    /** Il modello migliore che ha ancora richieste libere. */
    fun bestAvailable(models: List<ModelEntry>, keys: List<ApiKeyEntry>, usage: UsageSnapshot, now: Long): ModelEntry? =
        models.firstOrNull { m -> keys.any { isAvailable(m, it, usage, now) } }

    /** Quando almeno una coppia torna libera (istante in ms), se oggi sono tutte esaurite. */
    fun earliestRetry(models: List<ModelEntry>, keys: List<ApiKeyEntry>, usage: UsageSnapshot, now: Long): Long? {
        val times = models.flatMap { m ->
            keys.map { k ->
                val blocked = usage.blockedUntil(k.id, m.id)
                val perDayOut = m.limits.rpd > 0 && usage.usedToday(k.id, m.id, now) >= m.limits.rpd
                when {
                    perDayOut -> maxOf(blocked, QuotaClock.nextReset(now))
                    blocked > now -> blocked
                    else -> now + 60_000
                }
            }
        }
        return times.minOrNull()
    }
}

/** Distingue le richieste che meritano il modello migliore da quelle semplici. */
object RequestClass {
    private val dataWords = Regex(
        "sonno|recupero|sforzo|hrv|battit|allenament|corsa|pasto|calorie|kcal|proteine|carboidrat|grassi|peso|piano|analizz|perch[eé]|confront|settiman|tendenz|obiettiv|registra|aggiung|modific|elimin|togli|ho (mangiato|bevuto|corso|dormito)|quanto|come sto|dovrei",
        RegexOption.IGNORE_CASE,
    )

    fun isComplex(text: String): Boolean = text.length > 140 || dataWords.containsMatchIn(text)
}
