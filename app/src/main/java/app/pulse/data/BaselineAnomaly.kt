package app.pulse.data

import java.time.LocalDate
import kotlin.math.abs

/** Segnali che possono entrare nel confronto con la propria baseline. Respirazione, temperatura e SpO2 compaiono solo se il dispositivo li fornisce. */
enum class BaselineSignal(val label: String, val group: String, val min: Double, val max: Double) {
    HRV("HRV", "cuore", 5.0, 300.0),
    RHR("frequenza a riposo", "cuore", 30.0, 120.0),
    SLEEP("durata del sonno", "sonno", 60.0, 960.0),
    RESP("frequenza respiratoria", "respiro", 6.0, 40.0),
    /** Il Fitbit Air dà la temperatura cutanea come scostamento dalla tua norma (°C): mai soglie assolute. */
    SKIN_TEMP("scostamento della temperatura cutanea", "temperatura", -5.0, 5.0),
    SPO2("SpO2", "ossigeno", 80.0, 100.0),
}

data class BaselineReport(
    val available: List<BaselineSignal>,
    val missing: List<BaselineSignal>,
    /** Segnali fuori dal solito: giorni anomali. */
    val flagged: Map<BaselineSignal, List<LocalDate>>,
    val alert: Boolean,
    val preliminary: Boolean,
)

/**
 * Confronto di ogni segnale con la propria mediana degli ultimi 28 giorni (escluso il giorno valutato), con z robusto
 * `0,6745 × (x − mediana) / MAD`; anomalo se |z| ≥ 3. Avviso solo se almeno due gruppi di segnali diversi (cuore, sonno,
 * respiro, temperatura, ossigeno) sono anomali nello stesso giorno (oggi o ieri) oppure un segnale lo è da 3 giorni di fila.
 * Non è una diagnosi: dice solo che qualcosa si discosta dal tuo solito.
 */
object BaselineAnomaly {
    const val WINDOW = 28
    const val MIN_PRELIMINARY = 7
    const val MIN_FULL = 14
    const val Z_LIMIT = 3.0

    private fun median(v: List<Double>): Double { val s = v.sorted(); val n = s.size; return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2 }

    /** z robusto di [x] rispetto a [history]; con MAD zero si usa lo scarto medio assoluto, e se anche quello è zero non c'è informazione (null). */
    fun robustZ(x: Double, history: List<Double>): Double? {
        if (history.size < 2) return null
        val med = median(history)
        val mad = median(history.map { abs(it - med) })
        if (mad <= 1e-9) {
            val mean = history.sumOf { abs(it - med) } / history.size
            if (mean <= 1e-9) return null
            return (x - med) / (1.2533 * mean)
        }
        return 0.6745 * (x - med) / mad
    }

    fun detect(series: Map<BaselineSignal, Map<LocalDate, Double>>, today: LocalDate, zLimit: Double = Z_LIMIT, sick: SickDays = SickDays()): BaselineReport {
        val flagged = LinkedHashMap<BaselineSignal, List<LocalDate>>()
        val available = ArrayList<BaselineSignal>()
        var preliminary = false
        BaselineSignal.values().forEach { s ->
            val all = series[s].orEmpty().filterValues { it in s.min..s.max }
            if (all.size < MIN_PRELIMINARY) return@forEach
            available += s
            val days = (0..2).map { today.minusDays(it.toLong()) }
            val anomalous = days.filter { d ->
                val x = all[d] ?: return@filter false
                val hist = all.filterKeys { it < d && it >= d.minusDays(WINDOW.toLong()) && it !in sick }.values.toList()
                if (hist.size < MIN_PRELIMINARY) return@filter false
                if (hist.size < MIN_FULL) preliminary = true
                robustZ(x, hist)?.let { abs(it) >= zLimit } ?: false
            }
            if (anomalous.isNotEmpty()) flagged[s] = anomalous
        }
        // due gruppi anomali nello stesso giorno
        val sameDay = (0..1).any { back ->
            val d = today.minusDays(back.toLong())
            flagged.filter { (_, ds) -> d in ds }.keys.map { it.group }.toSet().size >= 2
        }
        val persistent = flagged.any { (_, ds) -> (0..2).all { today.minusDays(it.toLong()) in ds } }
        return BaselineReport(available, BaselineSignal.values().filter { it !in available }, flagged, sameDay || persistent, preliminary)
    }
}
