package app.pulse.data

data class Attempt(val model: ModelEntry, val key: ApiKeyEntry)

/**
 * Sceglie con quale modello e quale chiave rispondere. I limiti impostati nell'app sono solo un riferimento da mostrare:
 * una coppia modello+chiave si esclude soltanto quando Google risponde davvero "troppe richieste" (blocco registrato in [UsageStore]).
 */
object Router {
    /** Libera se non è bloccata da un vero errore 429 (o da un modello che non esiste più). */
    fun isAvailable(model: ModelEntry, key: ApiKeyEntry, usage: UsageSnapshot, now: Long): Boolean =
        usage.blockedUntil(key.id, model.id) <= now

    /** Per scegliere tra le chiavi dello stesso modello: prima quella con più richieste rimaste secondo il riferimento. */
    private fun remaining(model: ModelEntry, key: ApiKeyEntry, usage: UsageSnapshot, now: Long): Int =
        if (model.limits.rpd > 0) model.limits.rpd - usage.usedToday(key.id, model.id, now) else Int.MAX_VALUE

    /**
     * Ordine dei tentativi per il livello scelto: prima i modelli del livello (nell'ordine dell'elenco, con le altre chiavi
     * dello stesso modello prima del modello successivo), poi gli altri livelli secondo [Tier.fallbackOrder].
     */
    fun plan(models: List<ModelEntry>, keys: List<ApiKeyEntry>, usage: UsageSnapshot, now: Long, level: Int): List<Attempt> =
        Tier.fallbackOrder(level).flatMap { t ->
            models.filter { it.tier == t }.flatMap { m ->
                keys.filter { isAvailable(m, it, usage, now) }
                    .sortedByDescending { remaining(m, it, usage, now) }
                    .map { Attempt(m, it) }
            }
        }

    /** Quando almeno una coppia torna libera (istante in ms), se ora sono tutte bloccate. */
    fun earliestRetry(models: List<ModelEntry>, keys: List<ApiKeyEntry>, usage: UsageSnapshot, now: Long): Long? =
        models.flatMap { m -> keys.map { k -> usage.blockedUntil(k.id, m.id) } }.filter { it > now }.minOrNull()
}

/** Distingue le richieste che meritano il livello Normale da quelle semplici. */
object RequestClass {
    private val dataWords = Regex(
        "sonno|recupero|sforzo|hrv|battit|allenament|corsa|pasto|calorie|kcal|proteine|carboidrat|grassi|peso|piano|analizz|perch[eé]|confront|settiman|tendenz|obiettiv|registra|aggiung|modific|elimin|togli|ho (mangiato|bevuto|corso|dormito)|quanto|come sto|dovrei",
        RegexOption.IGNORE_CASE,
    )

    fun isComplex(text: String): Boolean = text.length > 140 || dataWords.containsMatchIn(text)
}
