package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ChartMath
import app.pulse.data.DayMetrics
import app.pulse.data.Scores
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(vm: MainViewModel, onRequest: () -> Unit, onOpenDetail: (TrendMetric) -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val settingsRev = vm.settingsRev
    val scroll = rememberScrollState()
    HealthGate(vm, onRequest, dayNav = true, inbox = true) { m ->
        var sheet by remember { mutableStateOf<String?>(null) }
        val waiting = if (m.recovery == null) vm.healthyNormWaiting(vm.selectedDate ?: java.time.LocalDate.now()) else null
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = vm.loading,
            onRefresh = { vm.refresh(force = true) },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val phase = vm.sickDays.phase(vm.selectedDate ?: java.time.LocalDate.now())
                Box(Modifier.enterStagger(0)) { Hero(m, waiting != null, phase) { onOpenDetail(TrendMetric.RECOVERY) } }
                Row(Modifier.enterStagger(1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val g = Scores.strainGoal(m.recovery, phase)
                    ScoreCard(
                        "Sforzo", C.strain, m.strain.toFloat(), "%.1f".format(m.strain), " / 21",
                        (m.strain / 21.0).toFloat(), g?.let { "Obiettivo ${it.low.toInt()}–${it.high.toInt()}" } ?: "Oggi riposa",
                        Modifier.weight(1f),
                    ) { onOpenDetail(TrendMetric.STRAIN) }
                    val sl = m.sleep
                    val target = (vm.prefs.sleepTargetH * 60).toInt().coerceAtLeast(1)
                    ScoreCard(
                        "Sonno", C.sleep, sl?.asleepMin?.toFloat(), sl?.let { fmtMin(it.asleepMin) } ?: "--", "",
                        (sl?.asleepMin ?: 0).toFloat() / target, sl?.let { "Punteggio ${it.score}" } ?: "Nessun dato",
                        Modifier.weight(1f),
                    ) { onOpenDetail(TrendMetric.SLEEP) }
                }
                Column(Modifier.enterStagger(2), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MonitorCard(vm, m, onOpenDetail)
                    if (vm.prefs.calendarEnabled) CalendarCard(vm)
                    MorningCard(vm)
                    if (vm.selectedDate == null) SleepDoubtCards(vm)
                    FeedbackCard(vm)
                    RecoveryTipCard(vm)
                }
                if (vm.selectedDate == null) {
                    Column(Modifier.enterStagger(3), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InsightsCard(vm)
                        LoadCard(vm, compact = true)
                    }
                }
                Box(Modifier.enterStagger(4)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Dati di oggi", "tocca per i dettagli")
                        DataList {
                            val hrvDelta = delta(m.hrv, m.hrvBase)
                            DataRow(
                                "HRV", m.hrv?.let { "%.0f ms".format(it) } ?: "--",
                                hrvDelta?.let { arrow(it) }, if ((hrvDelta ?: 0) >= 0) C.recovery else C.bad,
                            ) { onOpenDetail(TrendMetric.HRV) }
                            RowDivider()
                            val rhrDelta = delta(m.rhr, m.rhrBase)
                            DataRow(
                                "Frequenza a riposo", m.rhr?.let { "%.0f bpm".format(it) } ?: "--",
                                rhrDelta?.let { arrow(it) }, if ((rhrDelta ?: 0) <= 0) C.recovery else C.bad,
                            ) { onOpenDetail(TrendMetric.RHR) }
                            RowDivider()
                            DataRow("Passi", "%,d".format(m.steps), "${(m.steps * 100 / 10_000).coerceAtMost(999)} %") { sheet = "steps" }
                            RowDivider()
                            DataRow("Calorie attive", "${m.activeKcal} kcal") { sheet = "kcal" }
                        }
                    }
                }
                val recInfo = app.pulse.data.EstimateInfo.recovery(
                    m.recovery, m.recoveryCalibrationDays, vm.calibration.morningCount.toDouble(),
                    m.hrv != null, m.rhr != null, m.sleep != null,
                )
                if (waiting != null) {
                    Text("${waiting.text}. Il Recupero torna quando si può confrontare con il tuo stato normale.", color = C.dim, fontSize = 12.sp)
                } else if (m.recoveryCalibrationDays in 1..6) {
                    Text(recInfo.displayMessage, color = C.dim, fontSize = 12.sp)
                } else if (m.recovery != null && recInfo.sufficiency == app.pulse.data.Sufficiency.STANDARD) {
                    Text(recInfo.displayMessage, color = C.dim, fontSize = 12.sp)
                } else if (m.recovery == null) {
                    Text(
                        "Il recupero richiede HRV, FC a riposo o dati di sonno di stanotte. Indossa il dispositivo anche di notte per averlo.",
                        color = C.dim,
                        fontSize = 12.sp,
                    )
                }
                if (m.recovery != null && m.hrv == null) Text(app.pulse.data.HrvNights.MISSING_TEXT, color = C.dim, fontSize = 12.sp)
                else if (waiting == null && m.hrv != null && m.hrvBase == null && m.hrvNights != null) Text(app.pulse.data.HrvBaseline.buildingText(m.hrvNights), color = C.dim, fontSize = 12.sp)
                else if (m.hrv != null && m.hrvBaselineStatus == app.pulse.data.HrvBaselineStatus.PRELIMINARY) Text(app.pulse.data.HrvBaseline.PRELIMINARY_TEXT, color = C.dim, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
            }
        }
        when (sheet) {
            "steps" -> StepsSheet(vm, m) { sheet = null }
            "kcal" -> KcalSheet(m) { sheet = null }
        }
    }
}

private fun delta(v: Double?, base: Double?): Int? =
    if (v != null && base != null && base > 0) ((v - base) / base * 100).roundToInt() else null

private fun arrow(pct: Int): String = when {
    pct > 0 -> "▲ $pct %"
    pct < 0 -> "▼ ${-pct} %"
    else -> "="
}

@Composable
private fun Hero(m: DayMetrics, afterSickness: Boolean, phase: app.pulse.data.SickPhase?, onClick: () -> Unit) {
    val rec = m.recovery
    val calibrating = afterSickness || m.recoveryCalibrationDays in 1..6
    val color = rec?.let { C.recoveryColor(it) } ?: C.dim
    val counted = if (!calibrating && rec != null) rememberSpringValue(rec.toFloat(), "today-hero") else null
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(onClick)
            .glass(RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Ring(
            progress = if (calibrating) 0f else (rec ?: 0) / 100f,
            color = color,
            diameter = 132.dp,
            stroke = 12.dp,
            animationId = "today-hero-ring",
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    counted?.let { "${it.toInt()}" } ?: "--",
                    color = C.text, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                )
                Text("Recupero", color = C.dim, fontSize = 12.sp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    calibrating -> "IN CALIBRAZIONE"
                    rec == null -> "NESSUN DATO"
                    else -> Scores.recoveryLabel(rec).uppercase()
                },
                color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
            )
            Text(
                when {
                    phase == app.pulse.data.SickPhase.ILL -> "Stai poco bene: riposa."
                    phase == app.pulse.data.SickPhase.RECOVERING -> "Riprendi con calma."
                    calibrating || rec == null -> "Servono ancora dati."
                    app.pulse.data.PulseThresholds.band(rec) == app.pulse.data.RecoveryBand.GOOD -> "Puoi spingere oggi."
                    app.pulse.data.PulseThresholds.band(rec) == app.pulse.data.RecoveryBand.FAIR -> "Vai con equilibrio."
                    else -> "Oggi punta a recuperare."
                },
                color = C.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
            val hrv = delta(m.hrv, m.hrvBase)
            val why = listOfNotNull(
                hrv?.let { if (it >= 0) "HRV sopra la tua media" else "HRV sotto la tua media" },
                m.sleep?.let { "${fmtMin(it.asleepMin)} di sonno" },
            ).joinToString(" e ")
            if (why.isNotEmpty()) Text(why + ".", color = C.dim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun ScoreCard(
    label: String,
    color: Color,
    number: Float?,
    value: String,
    unit: String,
    fraction: Float,
    caption: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val counted = number?.let { rememberSpringValue(it, "today-score-$label") }
    val shown = if (counted == null) value else when (label) {
        "Sforzo" -> "%.1f".format(counted)
        else -> fmtMin(counted.toInt())
    }
    Column(
        modifier
            .pressScale(onClick)
            .glass(RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.size(8.dp))
            Text(label, color = C.dim, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
            Text(shown, color = C.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) Text(unit, color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
        }
        AnimatedBar(fraction, color, "today-bar-$label", Modifier.padding(top = 8.dp), height = 5.dp)
        Text(caption, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun StepsSheet(vm: MainViewModel, m: DayMetrics, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    val byDate = remember(vm.history) { vm.history.associate { it.date to it.steps.toDouble().takeIf { s -> s > 0 } } }
    val series = remember(byDate) { ChartMath.fillDays(14, today, byDate).map { (d, v) -> ChartPoint(d, v) } }
    val avg = series.mapNotNull { it.value }.average().takeIf { !it.isNaN() }
    var explore by remember { mutableStateOf(false) }
    DetailSheet(onDismiss) {
        SheetHeader("Passi", "%,d".format(m.steps), C.accent, "${(m.steps * 100 / 10_000).coerceAtMost(999)} % dell'obiettivo di 10.000")
        BarChart(series, C.accent, "steps-sheet", goal = 10_000.0, fmt = { "%,.0f".format(it) })
        avg?.let { SheetNote("Media degli ultimi 14 giorni: %,.0f passi. Tocca una barra per vedere il giorno.".format(it)) }
        androidx.compose.material3.TextButton(onClick = { explore = true }) { Text("Tutto lo storico ⤢", color = C.accent, fontSize = 13.sp) }
        if (explore) HistoryExplorer(
            "Passi", C.accent, fullSeries(vm.oldestDataDate(), today, byDate),
            fmt = { "%,.0f".format(it) }, goal = 10_000.0, initialScale = 1, onDismiss = { explore = false },
        )
    }
}

@Composable
private fun KcalSheet(m: DayMetrics, onDismiss: () -> Unit) {
    DetailSheet(onDismiss) {
        SheetHeader("Calorie attive", "${m.activeKcal} kcal", C.strain)
        val workoutKcal = m.workouts.sumOf { it.kcal ?: 0 }
        DataList {
            DataRow("Totale di oggi", "${m.activeKcal} kcal")
            RowDivider()
            DataRow("Allenamenti recenti", "$workoutKcal kcal")
        }
        SheetNote("Le calorie attive sono quelle bruciate col movimento, senza il metabolismo di base. Arrivano dal dispositivo tramite Health Connect.")
    }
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
                        .format(Instant.ofEpochMilli(event.startMillis)).let { start ->
                        if (event.endMillis > event.startMillis) start + "–" + DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(event.endMillis)) else start
                    }
                }
                Text(time, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}


@Composable
private fun MorningCard(vm: MainViewModel) {
    val given = vm.morningRatingToday()
    var note by remember(given?.date) { mutableStateOf(given?.note.orEmpty()) }
    var editing by remember { mutableStateOf(false) }
    if (java.time.LocalDate.now() in vm.sickDays) {
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Giorni di malessere", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Non ti chiedo come ti senti e questi giorni non entrano nella tua norma. Riprendo ${app.pulse.data.SickDays.AFTER_HEALED} giorni " +
                    "dopo che hai chiuso il malanno. Se sei già guarito, chiudilo in Salute scegliendo il giorno in cui sei guarito.",
                color = C.dim, fontSize = 12.sp,
            )
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Come ti senti stamattina?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        RatingButtons(given?.rating) { vm.rateMorning(it, note) }
        Text(RECOVERY_LEGEND, color = C.dim, fontSize = 12.sp)
        Text(
            if (given != null) "Oggi: ${feelingWord(given.rating)}. Aiuta Pulse a tarare il recupero su di te."
            else "Facoltativo: calibra il recupero su di te.",
            color = C.dim, fontSize = 12.sp,
        )
        if (given != null) {
            if (editing) {
                GlassField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Nota (facoltativa)") }, singleLine = true)
                androidx.compose.material3.TextButton(onClick = { vm.rateMorning(given.rating, note); editing = false }) { Text("Salva nota", color = C.accent) }
            } else {
                androidx.compose.material3.TextButton(onClick = { editing = true }) { Text(if (given.note.isBlank()) "Aggiungi nota" else "Nota: ${given.note}", color = C.accent) }
            }
        }
    }
}
