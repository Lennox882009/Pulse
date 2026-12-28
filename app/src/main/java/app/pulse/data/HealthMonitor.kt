package app.pulse.data

import java.time.LocalDate
import kotlin.math.abs

/**
 * I riquadri del Monitor della salute. Ognuno confronta il valore del giorno con la tua norma degli ultimi 28 giorni
 * (stesso z robusto e stessi intervalli plausibili dell'avviso di possibile malattia).
 * [badHigh]/[badLow]: quale scostamento è sfavorevole (arancione); l'altro è solo segnalato, mai colorato come un problema.
 */
enum class MonitorTile(
    val label: String,
    val unit: String,
    val lowWord: String,
    val highWord: String,
    val badHigh: Boolean,
    val badLow: Boolean,
    val signal: BaselineSignal,
) {
    RESP("Respirazione", "giri/min", "Più lenta", "Più elevata", true, false, BaselineSignal.RESP),
    RHR("FC a riposo", "bpm", "Più bassa", "Più elevata", true, false, BaselineSignal.RHR),
    HRV("HRV", "ms", "Più ridotta", "Più elevata", false, true, BaselineSignal.HRV),
    SPO2("SpO2", "%", "Più bassa", "Più alta", false, true, BaselineSignal.SPO2),
    TEMP("Temperatura", "°C", "Più bassa", "Più alta", true, false, BaselineSignal.SKIN_TEMP),
    SLEEP("Sonno", "", "Più breve", "Più lungo", false, true, BaselineSignal.SLEEP),
    ;

    /** Il valore del giorno in [p], o null se il dispositivo non lo dà. */
    fun pick(p: DailyPoint): Double? = when (this) {
        RESP -> p.respiratoryRate
        RHR -> p.rhr
        HRV -> p.hrv
        SPO2 -> p.spo2
        TEMP -> p.skinTempDelta
        SLEEP -> p.asleepMin?.takeIf { it > 0 }?.toDouble()
    }

    fun format(v: Double): String = when (this) {
        SLEEP -> "${(v / 60).toInt()} h ${(v % 60).toInt()} min"
        TEMP -> "%+.1f".format(v)
        RESP, SPO2 -> "%.1f".format(v)
        else -> "%.0f".format(v)
    }
}

enum class MonitorTone { GOOD, WARN, NEUTRAL, NONE }

data class MonitorState(
    val tile: MonitorTile,
    val value: Double?,
    /** Parola sotto il valore: «Normale», «Più elevata», «In costruzione», «Nessun dato». */
    val word: String,
    /** Posizione sulla barra, 0 = molto sotto la norma, 0,5 = norma, 1 = molto sopra; null se non si può giudicare. */
    val position: Float?,
    val tone: MonitorTone,
)

object HealthMonitor {
    const val WINDOW = 28
    /** Oltre quanto, in z robusto, un valore non è più «normale». Valore scelto, senza base verificabile. */
    const val Z_WORD = 1.0
    /** A che z la barra arriva a fondo scala (come la soglia dell'avviso). */
    const val Z_SPAN = 3.0

    fun state(tile: MonitorTile, today: Double?, date: LocalDate, points: List<DailyPoint>, sick: SickDays = SickDays()): MonitorState {
        if (today == null) return MonitorState(tile, null, "Nessun dato", null, MonitorTone.NONE)
        val hist = points
            .filter { it.date < date && it.date >= date.minusDays(WINDOW.toLong()) && it.date !in sick }
            .mapNotNull { p -> tile.pick(p)?.takeIf { it in tile.signal.min..tile.signal.max } }
        if (hist.size < BaselineAnomaly.MIN_PRELIMINARY) return MonitorState(tile, today, "In costruzione", null, MonitorTone.NEUTRAL)
        val z = BaselineAnomaly.robustZ(today, hist) ?: return MonitorState(tile, today, "In costruzione", null, MonitorTone.NEUTRAL)
        val pos = (((z.coerceIn(-Z_SPAN, Z_SPAN) + Z_SPAN) / (2 * Z_SPAN))).toFloat()
        return when {
            abs(z) < Z_WORD -> MonitorState(tile, today, "Normale", pos, MonitorTone.GOOD)
            z > 0 -> MonitorState(tile, today, tile.highWord, pos, if (tile.badHigh) MonitorTone.WARN else MonitorTone.NEUTRAL)
            else -> MonitorState(tile, today, tile.lowWord, pos, if (tile.badLow) MonitorTone.WARN else MonitorTone.NEUTRAL)
        }
    }

    val DEFAULT_ORDER: List<MonitorTile> = listOf(MonitorTile.RESP, MonitorTile.RHR, MonitorTile.HRV, MonitorTile.SPO2, MonitorTile.TEMP, MonitorTile.SLEEP)

    /** Riquadri salvati («» = tutti nell'ordine standard, «nessuno» = nessuno), nell'ordine scelto. */
    fun parse(saved: String): List<MonitorTile> {
        val s = saved.trim()
        if (s.isEmpty()) return DEFAULT_ORDER
        if (s.equals("nessuno", true)) return emptyList()
        return s.split(',').mapNotNull { find(it) }.distinct()
    }

    fun format(tiles: List<MonitorTile>): String = if (tiles.isEmpty()) "nessuno" else tiles.joinToString(",") { it.name }

    /** Un riquadro dal nome interno o dall'etichetta, senza badare a maiuscole. */
    fun find(name: String): MonitorTile? {
        val n = name.trim().lowercase()
        return MonitorTile.entries.firstOrNull { it.name.lowercase() == n || it.label.lowercase() == n }
    }

    /** Da testo del Coach: «tutti», «nessuno» oppure nomi separati da virgola nell'ordine voluto; null se non ne riconosce nessuno. */
    fun fromCoach(text: String): List<MonitorTile>? {
        val t = text.trim().lowercase()
        if (t == "tutti") return DEFAULT_ORDER
        if (t == "nessuno") return emptyList()
        val list = t.split(',').mapNotNull { find(it) }.distinct()
        return list.takeIf { it.isNotEmpty() }
    }
}
