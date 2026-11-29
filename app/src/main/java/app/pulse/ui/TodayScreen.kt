package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.DayMetrics
import app.pulse.data.Scores
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.size

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(vm: MainViewModel, onRequest: () -> Unit, onOpenDetail: (TrendMetric) -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val settingsRev = vm.settingsRev
    HealthGate(vm, onRequest, dayNav = true) { m ->
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = vm.loading,
            onRefresh = { vm.refresh(force = true) },
        ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.cascade(0)) { ThreeRings(m, onOpenDetail) }
            StrainGoalLine(m)
            if (vm.prefs.calendarEnabled) CalendarCard(vm)
            Row(Modifier.cascade(1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    "HRV",
                    m.hrv?.let { "%.0f ms".format(it) } ?: "--",
                    m.hrvBase?.let { "mediana 28g: %.0f ms".format(it) },
                    Modifier.weight(1f).pressScale { onOpenDetail(TrendMetric.HRV) },
                )
                StatTile(
                    "FC a riposo",
                    m.rhr?.let { "%.0f bpm".format(it) } ?: "--",
                    m.rhrBase?.let { "mediana 28g: %.0f bpm".format(it) },
                    Modifier.weight(1f).pressScale { onOpenDetail(TrendMetric.RHR) },
                )
            }
            Row(Modifier.cascade(2), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Passi", "%,d".format(m.steps), null, Modifier.weight(1f))
                StatTile("Calorie attive", "${m.activeKcal} kcal", null, Modifier.weight(1f))
            }
            TrendCard(vm.history, Modifier.cascade(3))
            if (m.recoveryCalibrationDays in 1..6) {
                Text(
                    "Recupero in calibrazione: ${m.recoveryCalibrationDays}/7 giorni con dati personali.",
                    color = C.dim,
                    fontSize = 12.sp,
                )
            } else if (m.recovery == null) {
                Text(
                    "Il recupero richiede HRV, FC a riposo o dati di sonno di stanotte. Indossa il dispositivo anche di notte per averlo.",
                    color = C.dim,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        }
    }
}

@Composable
private fun ThreeRings(m: DayMetrics, onOpenDetail: (TrendMetric) -> Unit) {
    PCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            val rec = m.recovery
            val calibrating = m.recoveryCalibrationDays in 1..6
            RingItem(
                onClick = { onOpenDetail(TrendMetric.RECOVERY) },
                label = "Recupero",
                progress = (rec ?: 0) / 100f,
                color = rec?.let { C.recoveryColor(it) } ?: C.dim,
                value = if (calibrating) "--" else rec?.let { "$it%" } ?: "--",
                number = if (calibrating) null else rec?.toFloat(),
                format = { "${it.toInt()}%" },
                caption = if (calibrating) "in calibrazione" else rec?.let { Scores.recoveryLabel(it) } ?: "",
            )
            RingItem(
                onClick = { onOpenDetail(TrendMetric.STRAIN) },
                goalArc = Scores.strainGoal(m.recovery).let { (it.low / 21f)..(it.high / 21f) },
                label = "Sforzo",
                progress = (m.strain / 21.0).toFloat(),
                color = C.strain,
                value = "%.1f".format(m.strain),
                number = m.strain.toFloat(),
                format = { "%.1f".format(it) },
                caption = "su 21",
            )
            val sl = m.sleep
            RingItem(
                onClick = { onOpenDetail(TrendMetric.SLEEP) },
                label = "Sonno",
                progress = (sl?.score ?: 0) / 100f,
                color = C.sleep,
                value = sl?.score?.toString() ?: "--",
                number = sl?.score?.toFloat(),
                format = { it.toInt().toString() },
                caption = sl?.let { fmtMin(it.asleepMin) } ?: "",
            )
        }
    }
}

@Composable
private fun RingItem(
    label: String,
    progress: Float,
    color: Color,
    value: String,
    caption: String,
    number: Float? = null,
    format: (Float) -> String = { it.toString() },
    onClick: () -> Unit = {},
    goalArc: ClosedFloatingPointRange<Float>? = null,
) {
    val counted = number?.let { rememberSpringValue(it, "today-num-$label") }
    val shownValue = if (counted != null) format(counted) else value
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.pressScale(onClick)) {
        Ring(progress = progress, color = color, diameter = 92.dp, stroke = 9.dp, animationId = "today-ring-$label", goalArc = goalArc) {
            Text(shownValue, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(caption, color = C.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StrainGoalLine(m: DayMetrics) {
    val g = Scores.strainGoal(m.recovery)
    Text(
        "Obiettivo di oggi: giornata ${g.label}, sforzo tra ${g.low.toInt()} e ${g.high.toInt()} (arco tratteggiato). Valori di partenza, da calibrare sui tuoi dati.",
        color = C.dim,
        fontSize = 12.sp,
    )
}

@Composable
private fun CalendarCard(vm: MainViewModel) {
    PCard {
        Text("Calendario · prossime 24 ore", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (vm.calendarStatus.isNotBlank()) {
            Text(vm.calendarStatus, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        vm.upcomingEvents.forEach { event ->
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(event.title, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                val time = if (event.allDay) {
                    "Tutto il giorno"
                } else {
                    DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ITALIAN)
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(event.startMillis))
                }
                Text(time, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
