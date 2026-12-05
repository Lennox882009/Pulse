package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ChartMath
import app.pulse.data.DayMetrics
import app.pulse.data.Scores
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

private val rangeDays = listOf(7, 30, 90, 365)

/** Dettaglio di una metrica: valore, scelta dell'intervallo, grafico, riepilogo e spiegazione. */
@Composable
fun MetricDetailScreen(metric: TrendMetric, vm: MainViewModel, onBack: () -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(30) }
    val calibration = vm.calibration
    val series = remember(vm.history, calibration, metric, days) { trendSeries(vm.personalHistory(), metric, days) }
    val summary = ChartMath.summary(series.map { it.value })
    val m = vm.metrics
    val latest = series.lastOrNull { it.value != null }?.value

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.cascade(0), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", onBack)
            Text(metric.label, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        Row(Modifier.cascade(1).padding(horizontal = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
            val shown = latest?.let { rememberSpringValue(it.toFloat(), "detail-num-${metric.name}") }
            Text(
                shown?.let { metric.fmt(it.toDouble()) } ?: "--",
                color = metric.color, fontSize = 48.sp, fontWeight = FontWeight.Bold,
            )
            summary?.let {
                Text(
                    "  media ${metric.fmt(it.avg)}",
                    color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
        PillSelector(
            listOf("7 g", "30 g", "90 g", "Tutto"),
            rangeDays.indexOf(days).coerceAtLeast(0),
            { days = rangeDays[it] },
            Modifier.cascade(2),
        )
        PCard(Modifier.cascade(3)) {
            if (summary == null) {
                Text(
                    "Nessun dato per questo periodo. L'importazione dello storico può richiedere qualche minuto.",
                    color = C.dim,
                    fontSize = 13.sp,
                )
            } else if (metric.bars) {
                BarChart(series, metric.color, "detail-${metric.name}-$days", fmt = metric.fmt)
            } else {
                LineChart(series, metric.color, "detail-${metric.name}-$days", fmt = metric.fmt)
            }
        }
        summary?.let {
            DataList(Modifier.cascade(4)) {
                DataRow("Media del periodo", metric.fmt(it.avg))
                RowDivider()
                DataRow("Più alto", metric.fmt(it.max), series.lastOrNull { p -> p.value == it.max }?.date?.format(shortDay))
                RowDivider()
                DataRow("Più basso", metric.fmt(it.min), series.lastOrNull { p -> p.value == it.min }?.date?.format(shortDay))
                RowDivider()
                DataRow("Giorni con dati", "${series.count { p -> p.value != null }} su ${series.size}")
            }
        }
        if (m != null) Box(Modifier.cascade(5)) { Explanation(metric, m) }
        Spacer(Modifier.height(12.dp))
    }
}

private val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

@Composable
private fun Explanation(metric: TrendMetric, m: DayMetrics) {
    PCard {
        Text("Oggi", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        when (metric) {
            TrendMetric.RECOVERY -> {
                Line("Recupero", m.recovery?.let { "$it% · ${Scores.recoveryLabel(it)}" } ?: "in calibrazione")
                Line("HRV", hrvText(m))
                Line("FC a riposo", rhrText(m))
                Line("Sonno", m.sleep?.let { "punteggio ${it.score} · ${fmtMin(it.asleepMin)}" } ?: "nessun dato")
                Note("Il recupero confronta HRV, battito a riposo e sonno di stanotte con la tua norma degli ultimi 28 giorni. È una stima, non una misura medica.")
            }
            TrendMetric.STRAIN -> {
                val goal = Scores.strainGoal(m.recovery)
                Line("Sforzo di oggi", "%.1f su 21".format(m.strain))
                Line("Obiettivo", "giornata ${goal.label} (${goal.low.toInt()}–${goal.high.toInt()})")
                if (m.workouts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    m.workouts.take(3).forEach {
                        Line(it.title, "${timeFmt.format(it.start)} · sforzo ${"%.1f".format(it.strain)}")
                    }
                }
                Note("Lo sforzo somma il tempo passato nelle zone cardio, pesando di più le zone alte.")
            }
            TrendMetric.SLEEP -> {
                val s = m.sleep
                Line("Punteggio", s?.score?.toString() ?: "nessun dato")
                Line("Durata", s?.let { fmtMin(it.asleepMin) } ?: "--")
                if (s != null && s.hasStages) {
                    Line("Profondo", fmtMin(s.deepMin))
                    Line("REM", fmtMin(s.remMin))
                }
                Note("Il punteggio combina durata rispetto all'obiettivo, efficienza e quota di sonno profondo e REM.")
            }
            TrendMetric.HRV -> {
                Line("HRV", hrvText(m))
                Note("L'HRV (RMSSD) è confrontata con la tua mediana a 28 giorni in scala logaritmica. Valori sopra la norma indicano in genere un buon recupero.")
            }
            TrendMetric.RHR -> {
                Line("FC a riposo", rhrText(m))
                Note("Un battito a riposo più alto del solito può indicare stanchezza, stress o malattia in arrivo.")
            }
        }
    }
}

private fun hrvText(m: DayMetrics): String =
    m.hrv?.let { v -> "%.0f ms".format(v) + (m.hrvBase?.let { " · norma %.0f ms".format(it) } ?: "") } ?: "nessun dato"

private fun rhrText(m: DayMetrics): String =
    m.rhr?.let { v -> "%.0f bpm".format(v) + (m.rhrBase?.let { " · norma %.0f bpm".format(it) } ?: "") } ?: "nessun dato"

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = C.text, fontSize = 14.sp)
        Text(value, color = C.dim, fontSize = 14.sp)
    }
}

@Composable
private fun Note(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(text, color = C.dim, fontSize = 12.sp)
}
