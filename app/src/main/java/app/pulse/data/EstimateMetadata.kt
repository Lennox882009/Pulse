package app.pulse.data

/** Quanto un valore stimato si regge sui dati disponibili. */
enum class Sufficiency { INSUFFICIENT, STANDARD, CALIBRATING, CALIBRATED }

enum class Confidence { LOW, MEDIUM, HIGH }

data class EstimateMetadata(
    val sufficiency: Sufficiency,
    val confidence: Confidence,
    val contributingDays: Int,
    val requiredDays: Int,
    val effectiveVotes: Double,
    val requiredVotes: Int,
    /** Da cosa dipende, in italiano semplice (es. «HRV, FC a riposo e sonno»). */
    val sourceSummary: String,
    /** Frase da mostrare all'utente. */
    val displayMessage: String,
)

/** Valore con i metadati che dicono su cosa si regge; [value] è null quando non c'è un calcolo legittimo (mai uno zero finto). */
data class ScoredValue<T>(val value: T?, val metadata: EstimateMetadata)

object EstimateInfo {
    const val BASELINE_DAYS = 7
    const val MIN_VOTES = 5

    /** Soglia di voti effettivi oltre la quale la correzione personale è considerata consolidata. */
    const val CALIBRATED_VOTES = 8.0

    fun sources(hrv: Boolean, rhr: Boolean, sleep: Boolean): String {
        val parts = listOfNotNull("HRV".takeIf { hrv }, "FC a riposo".takeIf { rhr }, "sonno".takeIf { sleep })
        return when (parts.size) {
            0 -> "nessun segnale disponibile"
            1 -> parts[0]
            else -> parts.dropLast(1).joinToString(", ") + " e " + parts.last()
        }
    }

    /**
     * Metadati del Recupero. [days] = giorni con dati nella baseline, [votes] = voti del mattino validi.
     * Prima di [MIN_VOTES] voti il valore resta quello standard, e lo dice.
     */
    fun recovery(recovery: Int?, days: Int, votes: Double, hasHrv: Boolean, hasRhr: Boolean, hasSleep: Boolean): EstimateMetadata {
        val d = days.coerceIn(0, BASELINE_DAYS)
        val v = votes.coerceAtLeast(0.0)
        val shownVotes = v.toInt().coerceAtMost(MIN_VOTES)
        val signals = listOf(hasHrv, hasRhr, hasSleep).count { it }
        val sufficiency: Sufficiency
        val message: String
        when {
            recovery == null && d < BASELINE_DAYS -> {
                sufficiency = Sufficiency.INSUFFICIENT
                message = "Dati non ancora sufficienti ($d/$BASELINE_DAYS): il Recupero compare dopo $BASELINE_DAYS giorni con dati"
            }
            recovery == null -> {
                sufficiency = Sufficiency.INSUFFICIENT
                message = "Mancano i dati di stanotte: servono HRV, FC a riposo o sonno"
            }
            v < MIN_VOTES -> {
                sufficiency = Sufficiency.STANDARD
                message = "Baseline sensori attiva · Dati feedback non ancora sufficienti ($shownVotes/$MIN_VOTES) per calibrazione personale"
            }
            v < CALIBRATED_VOTES -> {
                sufficiency = Sufficiency.CALIBRATING
                message = "Calibrazione iniziale sui tuoi voti"
            }
            else -> {
                sufficiency = Sufficiency.CALIBRATED
                message = "Calibrato sui tuoi voti"
            }
        }
        val confidence = when {
            d < BASELINE_DAYS || signals == 0 -> Confidence.LOW
            signals >= 3 && v >= MIN_VOTES -> Confidence.HIGH
            signals >= 2 -> Confidence.MEDIUM
            else -> Confidence.LOW
        }
        return EstimateMetadata(sufficiency, confidence, d, BASELINE_DAYS, v, MIN_VOTES, sources(hasHrv, hasRhr, hasSleep), message)
    }
}
