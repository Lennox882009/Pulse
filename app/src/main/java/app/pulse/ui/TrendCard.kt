package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
}

/** Serie degli ultimi [days] giorni per una metrica, con null dove manca il dato. */
fun trendSeries(history: List<DailyPoint>, metric: TrendMetric, days: Int, today: LocalDate = LocalDate.now()): List<ChartPoint> {
    val byDate = history.associate { it.date to metric.pick(it) }
    return ChartMath.fillDays(days, today, byDate).map { (d, v) -> ChartPoint(d, v) }
}

@Composable
fun TrendCard(history: List<DailyPoint>, modifier: Modifier = Modifier, initial: TrendMetric = TrendMetric.RECOVERY) {
    var metricIdx by rememberSaveable { mutableIntStateOf(initial.ordinal) }
    var days by rememberSaveable { mutableIntStateOf(30) }
    val metric = TrendMetric.entries[metricIdx]
    val series = remember(history, metric, days) { trendSeries(history, metric, days) }
    PCard(modifier) {
        Text("Tendenze", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrendMetric.entries.forEach { m ->
                FilterChip(selected = m == metric, onClick = { metricIdx = m.ordinal }, label = { Text(m.label) })
            }
        }
        Spacer(Modifier.height(4.dp))
        RangeSelector(days, { days = it })
        Spacer(Modifier.height(12.dp))
        if (series.none { it.value != null }) {
            Text(
                "Ancora nessun dato per questo periodo. L'importazione dello storico può richiedere qualche minuto.",
                color = C.dim,
                fontSize = 13.sp,
            )
        } else if (metric.bars) {
            BarChart(series, metric.color, "trend-${metric.name}", fmt = metric.fmt)
        } else {
            LineChart(series, metric.color, "trend-${metric.name}", fmt = metric.fmt)
        }
    }
}
