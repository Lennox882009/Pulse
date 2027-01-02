package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.runtime.mutableStateOf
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

private val rangeDays = listOf(7, 30, 90, -1)

/** Dettaglio di una metrica: valore, scelta dell'intervallo, grafico, riepilogo e spiegazione. */
@Composable
fun MetricDetailScreen(metric: TrendMetric, vm: MainViewModel, onBack: () -> Unit) {
    var picked by rememberSaveable { mutableIntStateOf(30) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var explore by remember { mutableStateOf(false) }
    val today = java.time.LocalDate.now()
    val oldest = vm.oldestDataDate()
    val allDays = oldest?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today).toInt() + 1 }?.coerceAtLeast(7) ?: 30
    val days = if (picked < 0) allDays else picked
    val maxOffset = if (picked < 0) 0 else app.pulse.data.HistoryRange.maxOffset(today, oldest, days)
    val end = app.pulse.data.HistoryRange.windowEnd(today, offset.coerceAtMost(maxOffset), days)
    val calibration = vm.calibration
    val series = remember(vm.history, calibration, vm.showRawHistory, metric, days, end) { trendSeries(vm.personalHistory(), metric, days, end) }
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
        Row(Modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", onBack)
            Text(metric.label, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        if (metric == TrendMetric.STRAIN || metric == TrendMetric.RECOVERY) CalibrationChip(vm)
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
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
            rangeDays.indexOf(picked).coerceAtLeast(0),
            { picked = rangeDays[it]; offset = 0 },
            Modifier,
        )
        if (picked > 0) PeriodHeader(
            app.pulse.data.HistoryRange.label(end, days, today), canPrev = offset < maxOffset, canNext = offset > 0,
            onPrev = { offset++ }, onNext = { offset-- },
            onNow = if (offset > 0) ({ offset = 0 }) else null,
            onExpand = { explore = true },
        ) else androidx.compose.material3.TextButton(onClick = { explore = true }, modifier = Modifier.align(androidx.compose.ui.Alignment.End)) {
            Text("Tutto lo storico ⤢", color = C.accent, fontSize = 13.sp)
        }
        PCard(Modifier.periodSwipe(onPrev = { if (picked > 0 && offset < maxOffset) offset++ }, onNext = { if (offset > 0) offset-- })) {
            if (summary == null) {
                Text(
                    "Nessun dato per questo periodo. L'importazione dello storico può richiedere qualche minuto.",
                    color = C.dim,
                    fontSize = 13.sp,
                )
            } else if (metric.bars) {
                BarChart(series, metric.color, "detail-${metric.name}-$days-$offset", fmt = metric.fmt)
            } else {
                LineChart(series, metric.color, "detail-${metric.name}-$days-$offset", sick = vm.sickDays, fmt = metric.fmt)
            }
        }
        summary?.let {
            DataList(Modifier) {
                DataRow("Media del periodo", metric.fmt(it.avg))
                RowDivider()
                DataRow("Più alto", metric.fmt(it.max), series.lastOrNull { p -> p.value == it.max }?.date?.format(shortDay))
                RowDivider()
                DataRow("Più basso", metric.fmt(it.min), series.lastOrNull { p -> p.value == it.min }?.date?.format(shortDay))
                RowDivider()
                DataRow("Giorni con dati", "${series.count { p -> p.value != null }} su ${series.size}")
            }
        }
        if (m != null) Box(Modifier) { Explanation(metric, m, vm.recoveryNote(), vm.sickDays.phase(today)) }
        // Sforzo e sonno hanno il loro Storico, lo stesso che si apre dalle altre pagine.
        if (explore && metric == TrendMetric.STRAIN) WorkoutHistoryScreen(vm) { explore = false }
        if (explore && metric == TrendMetric.SLEEP) SleepHistoryScreen(vm, startWithScore = true) { explore = false }
        if (explore && metric != TrendMetric.STRAIN && metric != TrendMetric.SLEEP) {
            val full = remember(vm.history, calibration, vm.showRawHistory, metric, allDays) { trendSeries(vm.personalHistory(), metric, allDays, today).map { it.date to it.value } }
            HistoryExplorer(metric.label, metric.color, full, metric.fmt, bars = metric.bars, sum = false, onDismiss = { explore = false })
        }
        Spacer(Modifier.height(12.dp))
    }
}

private val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

@Composable
private fun Explanation(metric: TrendMetric, m: DayMetrics, healthNote: String? = null, phase: app.pulse.data.SickPhase? = null) {
    PCard {
        Text("Oggi", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        when (metric) {
            TrendMetric.RECOVERY -> {
                Line("Recupero", m.recovery?.let { "$it% · ${Scores.recoveryLabel(it)}" } ?: "in calibrazione")
                Line("HRV", hrvText(m))
                Line("FC a riposo", rhrText(m))
                Line("Sonno", m.sleep?.let { "punteggio ${it.score} · ${fmtMin(it.asleepMin)}" } ?: "nessun dato")
                if (healthNote != null) Note("Oggi il punteggio può essere influenzato da: $healthNote. Il calcolo non cambia, è solo una nota.")
                Note("Il recupero confronta HRV, battito a riposo e sonno di stanotte con la tua norma degli ultimi 28 giorni. È una stima, non una misura medica.")
            }
            TrendMetric.STRAIN -> {
                val goal = Scores.strainGoal(m.recovery, phase)
                Line("Sforzo di oggi", "%.1f su 21".format(m.strain))
                Line("Obiettivo", goal?.let { "giornata ${it.label} (${it.low.toInt()}–${it.high.toInt()})" } ?: "oggi riposa (malessere)")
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
            TrendMetric.RESP -> {
                Line("Respirazione", m.respiratoryRate?.let { "%.1f giri/min".format(it) } ?: "nessun dato")
                Note("Frequenza respiratoria della notte, confrontata con la tua norma. Se il dispositivo non la dà, il riquadro resta vuoto.")
            }
            TrendMetric.SPO2 -> {
                Line("SpO2", m.spo2?.let { "%.1f%%".format(it) } ?: "nessun dato")
                Note("Saturazione di ossigeno misurata di notte. Non è disponibile su tutti i dispositivi e in tutte le regioni.")
            }
            TrendMetric.TEMP -> {
                Line("Temperatura cutanea", m.skinTempDelta?.let { "%+.1f °C rispetto alla tua norma".format(it) } ?: "nessun dato")
                Note("È uno scostamento dalla tua norma, non una temperatura assoluta, e non è una misura medica.")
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

/** Avvisa che i valori dello storico sono ricalibrati sul profilo e permette di confrontarli con i grezzi. */
@Composable
fun CalibrationChip(vm: MainViewModel) {
    if (!vm.calibrationShown) return
    Text(
        if (vm.showRawHistory) "Valori grezzi, senza calibrazione. Tocca per tornare ai valori calibrati"
        else "Valori ricalibrati sul tuo profilo (V2). Tocca per confrontare i grezzi",
        color = C.dim, fontSize = 12.sp,
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(C.cardHi)
            .clickable { vm.showRawHistory = !vm.showRawHistory }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
