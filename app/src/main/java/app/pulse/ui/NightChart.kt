package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.NightPoint
import app.pulse.data.NightSeries
import app.pulse.data.NightSignal
import app.pulse.data.SleepSummary
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun signalColor(s: NightSignal): Color = when (s) {
    NightSignal.HR -> C.bad
    NightSignal.HRV -> C.recovery
    NightSignal.RESP -> C.sleep
    NightSignal.SPO2 -> C.warn
}

/** Grafico della notte con le linguette FC / HRV / FR / SpO2; una linguetta senza misure lo dice. */
@Composable
fun NightChartSection(vm: MainViewModel, sleep: SleepSummary) {
    LaunchedEffect(sleep.start) { vm.loadNightSeries(sleep) }
    var tab by rememberSaveable { mutableStateOf(NightSignal.HR.name) }
    val signal = NightSignal.entries.firstOrNull { it.name == tab } ?: NightSignal.HR
    val series = vm.nightSeries?.takeIf { it.first == sleep.start }?.second
    Column {
        TopicHeader("Durante il sonno", C.sleep)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NightSignal.entries.forEach { s ->
                val on = s == signal
                val c = signalColor(s)
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.copy(alpha = 0.22f) else topicFill(C.sleep))
                        .clickable { tab = s.name }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s.label, color = if (on) C.text else C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            series == null -> Text("Leggo le misure della notte…", color = C.dim, fontSize = 13.sp)
            series.of(signal).isEmpty() -> Text(
                "Nessuna misura di ${signal.label} in questa notte: il dispositivo non la fornisce o il permesso non è stato concesso.",
                color = C.dim, fontSize = 13.sp, lineHeight = 18.sp,
            )
            else -> NightSignalChart(signal, series.of(signal), sleep)
        }
    }
}

@Composable
private fun NightSignalChart(signal: NightSignal, raw: List<NightPoint>, sleep: SleepSummary) {
    val color = signalColor(signal)
    val pts = NightSeries.downsample(raw)
    val mean = NightSeries.mean(raw) ?: return
    val lo = raw.minOf { it.value }
    val hi = raw.maxOf { it.value }
    val fmt = if (signal == NightSignal.HR || signal == NightSignal.HRV) "%.0f" else "%.1f"
    Row(verticalAlignment = Alignment.Bottom) {
        Text(fmt.format(mean), color = C.text, fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text(" ${signal.unit} in media", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
    }
    Text(if (raw.size == 1) "un solo valore per la notte" else "da ${fmt.format(lo)} a ${fmt.format(hi)} · ${raw.size} misure", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
    val span = (hi - lo).coerceAtLeast(1.0)
    val t0 = sleep.start.toEpochMilli().toDouble()
    val dt = (sleep.end.toEpochMilli() - sleep.start.toEpochMilli()).coerceAtLeast(1L).toDouble()
    // Con un solo valore non c'è un andamento da disegnare.
    if (raw.size == 1) return
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val pad = 8.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        fun x(p: NightPoint) = pad + (((p.time.toEpochMilli() - t0) / dt).toFloat().coerceIn(0f, 1f)) * w
        fun y(p: NightPoint) = pad + (1f - ((p.value - lo) / span).toFloat()) * h
        drawLine(C.line, Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad), strokeWidth = 1.dp.toPx())
        pts.forEach { drawCircle(color.copy(alpha = 0.35f), radius = 2.dp.toPx(), center = Offset(x(it), y(it))) }
        if (pts.size > 1) {
            // linea mobile su 7 punti per vedere l'andamento senza il rumore delle singole misure
            val path = Path()
            pts.forEachIndexed { i, p ->
                val from = (i - 3).coerceAtLeast(0)
                val to = (i + 3).coerceAtMost(pts.lastIndex)
                val avg = (from..to).sumOf { pts[it].value } / (to - from + 1)
                val yy = pad + (1f - ((avg - lo) / span).toFloat()) * h
                if (i == 0) path.moveTo(x(p), yy) else path.lineTo(x(p), yy)
            }
            drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
    val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(clock.format(sleep.start), color = C.dim, fontSize = 12.sp)
        Text(clock.format(sleep.end), color = C.dim, fontSize = 12.sp)
    }
}
