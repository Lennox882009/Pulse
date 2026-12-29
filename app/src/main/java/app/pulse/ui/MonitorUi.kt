package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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

/** Un riquadro della sezione Corpo: nome, valore, una parola e, per i dati del Monitor, dove sei rispetto alla norma. */
private class BodyTile(
    val label: String,
    val value: String?,
    val unit: String,
    val word: String,
    val wordColor: Color,
    val position: Float?,
    val bar: Boolean,
    val onClick: () -> Unit,
)

/**
 * Sezione Corpo di Oggi: i riquadri del Monitor (ogni dato del giorno contro la tua norma dei 28 giorni precedenti),
 * più HRV e FC a riposo se non sono tra i riquadri scelti, passi e calorie attive.
 */
@Composable
fun BodyTiles(
    vm: MainViewModel,
    m: DayMetrics,
    onOpenDetail: (TrendMetric) -> Unit,
    onOpenSteps: () -> Unit,
    onOpenKcal: () -> Unit,
) {
    val date = vm.selectedDate ?: LocalDate.now()
    val chosen = vm.monitorTiles()
    // HRV e FC a riposo restano sempre in Oggi, anche se tolti dal Monitor.
    val shown = chosen + listOf(MonitorTile.HRV, MonitorTile.RHR).filter { it !in chosen }
    val tiles = shown.map { tile ->
        val s = HealthMonitor.state(tile, valueOf(tile, m), date, vm.history, vm.sickDays)
        val value = androidx.compose.runtime.key(tile) {
            s.value?.let { s.tile.format(rememberSpringValue(it.toFloat(), "mon-${s.tile.name}").toDouble()) }
        }
        BodyTile(s.tile.label, value, s.tile.unit, s.word, toneColor(s.tone), s.position, bar = true) { onOpenDetail(TrendTarget(tile)) }
    } + listOf(
        BodyTile("Passi", "%,d".format(m.steps), "", "${(m.steps * 100 / 10_000).coerceAtMost(999)} % di 10.000", C.dim, null, bar = false, onOpenSteps),
        BodyTile("Calorie attive", "${m.activeKcal}", "kcal", "bruciate col movimento", C.dim, null, bar = false, onOpenKcal),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { BodyTileView(it, Modifier.weight(1f).fillMaxHeight()) }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BodyTileView(t: BodyTile, modifier: Modifier) {
    Row(
        modifier
            .pressScale(t.onClick)
            .clip(RoundedCornerShape(18.dp))
            .background(topicFill(C.body))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.label, color = C.dim, fontSize = 13.sp)
            if (t.value != null) {
                Text(t.value, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Black)
                if (t.unit.isNotEmpty()) Text(t.unit, color = C.dim, fontSize = 12.sp)
            }
            Text(
                t.word, color = t.wordColor, fontSize = if (t.value == null) 16.sp else 12.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp),
            )
        }
        // Senza una norma con cui confrontarsi la barra vuota non dice niente.
        if (t.bar && t.position != null) PositionBar(t.position, t.wordColor)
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
        Text("Riquadri nella sezione Corpo di Oggi, nell'ordine scelto. HRV e FC a riposo restano comunque.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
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
