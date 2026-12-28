package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.DayMetrics
import app.pulse.data.HealthMonitor
import app.pulse.data.MonitorState
import app.pulse.data.MonitorTile
import app.pulse.data.MonitorTone
import java.time.LocalDate

private fun toneColor(t: MonitorTone): Color = when (t) {
    MonitorTone.GOOD -> C.recovery
    MonitorTone.WARN -> C.warn
    MonitorTone.NEUTRAL -> C.text.copy(alpha = 0.75f)
    MonitorTone.NONE -> C.dim
}

private fun TrendTarget(tile: MonitorTile): TrendMetric = when (tile) {
    MonitorTile.RESP -> TrendMetric.RESP
    MonitorTile.RHR -> TrendMetric.RHR
    MonitorTile.HRV -> TrendMetric.HRV
    MonitorTile.SPO2 -> TrendMetric.SPO2
    MonitorTile.TEMP -> TrendMetric.TEMP
    MonitorTile.SLEEP -> TrendMetric.SLEEP
}

private fun valueOf(tile: MonitorTile, m: DayMetrics): Double? = when (tile) {
    MonitorTile.RESP -> m.respiratoryRate
    MonitorTile.RHR -> m.rhr
    MonitorTile.HRV -> m.hrv
    MonitorTile.SPO2 -> m.spo2
    MonitorTile.TEMP -> m.skinTempDelta
    MonitorTile.SLEEP -> m.sleep?.asleepMin?.takeIf { it > 0 }?.toDouble()
}

/** Monitor della salute: ogni riquadro confronta il dato del giorno con la tua norma dei 28 giorni precedenti. */
@Composable
fun MonitorCard(vm: MainViewModel, m: DayMetrics, onOpenDetail: (TrendMetric) -> Unit) {
    val tiles = vm.monitorTiles()
    if (tiles.isEmpty()) return
    val date = vm.selectedDate ?: LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Monitor della salute", "rispetto alla tua norma")
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { tile ->
                    val s = HealthMonitor.state(tile, valueOf(tile, m), date, vm.history, vm.sickDays)
                    MonitorTileView(s, Modifier.weight(1f)) { onOpenDetail(TrendTarget(tile)) }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MonitorTileView(s: MonitorState, modifier: Modifier, onClick: () -> Unit) {
    val color = toneColor(s.tone)
    Row(
        modifier
            .pressScale(onClick)
            .glass(RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.tile.label, color = C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (s.value != null) {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                    val shown = rememberSpringValue(s.value.toFloat(), "mon-${s.tile.name}")
                    Text(s.tile.format(shown.toDouble()), color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (s.tile.unit.isNotEmpty()) Text(" " + s.tile.unit, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
            Text(
                s.word, color = color, fontSize = if (s.value == null) 18.sp else 14.sp,
                fontWeight = FontWeight.SemiBold, lineHeight = 18.sp,
                modifier = Modifier.padding(top = if (s.value == null) 8.dp else 2.dp),
            )
        }
        PositionBar(s.position, color)
    }
}

/** Barra verticale: la fascia centrale è la tua norma, il punto dice dove sei oggi (in alto = sopra la norma). */
@Composable
private fun PositionBar(position: Float?, color: Color) {
    val h = 72.dp
    val dot = 12.dp
    Box(
        Modifier.width(14.dp).height(h).clip(RoundedCornerShape(7.dp)).background(C.dim.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        // fascia di norma: |z| < Z_WORD su un'ampiezza totale di 2 × Z_SPAN
        val band = h * (2 * HealthMonitor.Z_WORD / (2 * HealthMonitor.Z_SPAN)).toFloat()
        if (position != null) Box(Modifier.fillMaxWidth().height(band).background(C.recovery.copy(alpha = 0.28f)))
        if (position != null) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (h - dot) * (1f - position))
                    .size(dot)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/** Impostazioni del Monitor: quali riquadri mostrare in Oggi e in che ordine (anche dal Coach). */
@Composable
fun MonitorSettings(vm: MainViewModel) {
    val shown = vm.monitorTiles()
    val hidden = HealthMonitor.DEFAULT_ORDER.filter { it !in shown }
    PCard {
        Text("Monitor della salute", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Riquadri in Oggi, nell'ordine scelto.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
        shown.forEachIndexed { i, t ->
            MonitorSettingsRow(
                t, on = true,
                canUp = i > 0, canDown = i < shown.lastIndex,
                onToggle = { vm.setMonitorTiles(shown - t) },
                onUp = { vm.setMonitorTiles(shown.toMutableList().also { l -> l.removeAt(i); l.add(i - 1, t) }) },
                onDown = { vm.setMonitorTiles(shown.toMutableList().also { l -> l.removeAt(i); l.add(i + 1, t) }) },
            )
        }
        hidden.forEach { t ->
            MonitorSettingsRow(t, on = false, canUp = false, canDown = false, onToggle = { vm.setMonitorTiles(shown + t) }, onUp = {}, onDown = {})
        }
    }
}

@Composable
private fun MonitorSettingsRow(t: MonitorTile, on: Boolean, canUp: Boolean, canDown: Boolean, onToggle: () -> Unit, onUp: () -> Unit, onDown: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        PulseSwitch(checked = on, onCheckedChange = { onToggle() })
        Text(t.label, color = if (on) C.text else C.dim, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
        androidx.compose.material3.TextButton(onClick = onUp, enabled = canUp) { Text("▲", color = if (canUp) C.text else C.dim.copy(alpha = 0.4f)) }
        androidx.compose.material3.TextButton(onClick = onDown, enabled = canDown) { Text("▼", color = if (canDown) C.text else C.dim.copy(alpha = 0.4f)) }
    }
}
