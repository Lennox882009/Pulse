package app.pulse.data

/** Controlli sui campi del profilo: restituiscono null quando il testo non è un valore plausibile. */
object ProfileValidation {
    fun age(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 10..100 }

    fun heightCm(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 100..250 }

    fun weightKg(text: String): Float? =
        text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 30f..300f }

    /** Un campo facoltativo è valido se vuoto oppure se contiene un valore plausibile. */
    fun optionalHeightOk(text: String): Boolean = text.isBlank() || heightCm(text) != null

    fun optionalWeightOk(text: String): Boolean = text.isBlank() || weightKg(text) != null
}
