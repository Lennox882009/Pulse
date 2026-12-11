package app.pulse.data

/** Esito del controllo di un modello dell'elenco rispetto a quelli che la chiave può usare. */
data class ModelCheck(val id: String, val label: String, val available: Boolean)

object ModelChecker {
    /** Confronta i modelli dell'elenco con gli id che Google offre alla chiave (nessuna richiesta consuma quota). */
    fun compare(models: List<ModelEntry>, offered: List<String>): List<ModelCheck> {
        val set = offered.map { it.removePrefix("models/") }.toSet()
        return models.map { ModelCheck(it.id, it.label, it.id in set) }
    }
}
