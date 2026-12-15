package app.pulse.data

/** Fasce del Recupero (0-100). Una sola fonte per etichetta, colore, obiettivo di sforzo, tempi dei muscoli e consigli. */
enum class RecoveryBand { LOW, FAIR, GOOD }

object PulseThresholds {
    /** Sotto questo valore il Recupero è «Basso». */
    const val LOW_MAX_EXCLUSIVE = 34

    /** Da questo valore in su il Recupero è «Ottimo». */
    const val GOOD_MIN = 67

    fun band(score: Int): RecoveryBand = when {
        score < LOW_MAX_EXCLUSIVE -> RecoveryBand.LOW
        score < GOOD_MIN -> RecoveryBand.FAIR
        else -> RecoveryBand.GOOD
    }

    fun label(score: Int): String = when (band(score)) {
        RecoveryBand.LOW -> "Basso"
        RecoveryBand.FAIR -> "Discreto"
        RecoveryBand.GOOD -> "Ottimo"
    }

    fun isLow(score: Int?): Boolean = score != null && band(score) == RecoveryBand.LOW
}
