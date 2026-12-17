package app.pulse.ui

import androidx.compose.ui.graphics.Color
import app.pulse.data.ChartMath
import app.pulse.data.DailyPoint
import java.time.LocalDate

enum class TrendMetric(
    val label: String,
    val color: Color,
    val bars: Boolean,
    val fmt: (Double) -> String,
    val pick: (DailyPoint) -> Double?,
) {
    RECOVERY("Recupero", C.recovery, false, { "%.0f%%".format(it) }, { it.recovery?.toDouble() }),
    STRAIN("Sforzo", C.strain, true, { "%.1f".format(it) }, { it.strain.takeIf { s -> s > 0 } }),
    SLEEP("Sonno", C.sleep, false, { "%.0f".format(it) }, { it.sleepScore?.toDouble() }),
    HRV("HRV", C.recovery, false, { "%.0f ms".format(it) }, { it.hrv }),
    RHR("FC a riposo", C.bad, false, { "%.0f bpm".format(it) }, { it.rhr }),
    RESP("Respirazione", C.recovery, false, { "%.1f giri/min".format(it) }, { it.respiratoryRate }),
    SPO2("SpO2", C.sleep, false, { "%.1f%%".format(it) }, { it.spo2 }),
    TEMP("Temperatura cutanea", C.warn, false, { "%+.1f °C".format(it) }, { it.skinTempDelta }),
}

/** Serie degli ultimi [days] giorni per una metrica, con null dove manca il dato. */
fun trendSeries(history: List<DailyPoint>, metric: TrendMetric, days: Int, today: LocalDate = LocalDate.now()): List<ChartPoint> {
    val byDate = history.associate { it.date to metric.pick(it) }
    return ChartMath.fillDays(days, today, byDate).map { (d, v) -> ChartPoint(d, v) }
}
