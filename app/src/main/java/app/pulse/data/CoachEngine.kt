package app.pulse.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class CoachOutcome {
    data class Success(val text: String, val modelLabel: String, val modelId: String) : CoachOutcome()
    data class Failure(val message: String) : CoachOutcome()
}

/** Manda il messaggio al modello giusto con la chiave giusta, passando al successivo quando i limiti finiscono. */
class CoachEngine(private val prefs: Prefs, private val usage: UsageStore) {
    private val retryable = listOf("Gemini (500)", "Gemini (503)", "Rete assente")

    suspend fun ask(system: String, history: List<ChatMessage>, complex: Boolean, onUsage: () -> Unit = {}): CoachOutcome {
        val needsImages = history.lastOrNull { it.role == "user" }?.images?.isNotEmpty() == true
        val models = if (needsImages) prefs.models.filter { ModelCatalog.readsImages(it.id) } else prefs.models
        if (needsImages && models.isEmpty()) return CoachOutcome.Failure("Nessuno dei modelli attivi legge le foto (Gemma no). Attiva un modello Gemini in Coach AI → Modelli.")
        val keys = prefs.keyEntries
        if (keys.isEmpty()) return CoachOutcome.Failure("Inserisci una API key di Gemini nelle Impostazioni (Coach AI → Chiavi API).")
        val now = System.currentTimeMillis()
        val plan = Router.plan(models, keys, usage.snapshot(), now, complex, prefs.autoRouting)
        if (plan.isEmpty()) {
            val at = Router.earliestRetry(models, keys, usage.snapshot(), now)
            val hour = at?.let { SimpleDateFormat("HH:mm", Locale.ITALY).format(Date(it)) }
            return CoachOutcome.Failure("Hai finito le richieste su tutti i modelli." + (hour?.let { " Si riprende alle $it." } ?: ""))
        }
        val badKeys = mutableSetOf<String>()
        var lastError = "Errore sconosciuto"
        for (attempt in plan) {
            if (attempt.key.id in badKeys) continue
            val secret = prefs.apiKeyFor(attempt.key.id)
            var result = GeminiClient.chat(secret, attempt.model.id, system, history)
            for (waitMs in longArrayOf(2000, 5000)) {
                val msg = result.exceptionOrNull()?.message ?: break
                if (retryable.none { msg.startsWith(it) }) break
                kotlinx.coroutines.delay(waitMs)
                result = GeminiClient.chat(secret, attempt.model.id, system, history)
            }
            result.onSuccess { reply ->
                usage.record(attempt.key.id, attempt.model.id, reply.tokens)
                onUsage()
                return CoachOutcome.Success(reply.text, attempt.model.label, attempt.model.id)
            }
            val msg = result.exceptionOrNull()?.message.orEmpty()
            lastError = msg
            val t = System.currentTimeMillis()
            when {
                msg.startsWith("Gemini (429)") -> {
                    val daily = msg.contains("PerDay", true) || msg.contains("per day", true)
                    usage.block(attempt.key.id, attempt.model.id, if (daily) QuotaClock.nextReset(t) else t + 60_000)
                    onUsage()
                }
                msg.startsWith("Gemini (404)") || msg.contains("no longer available", true) ->
                    usage.block(attempt.key.id, attempt.model.id, t + 24 * 3_600_000L)
                msg.contains("API key", true) -> badKeys += attempt.key.id
            }
        }
        return CoachOutcome.Failure(lastError)
    }
}
