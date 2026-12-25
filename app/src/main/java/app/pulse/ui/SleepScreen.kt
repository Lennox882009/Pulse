package app.pulse.ui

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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.HistoryRange
import app.pulse.data.SleepSummary
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

private class Phase(val name: String, val min: Int, val color: Color, val about: String, val typical: String)

@Composable
fun SleepScreen(vm: MainViewModel, onRequest: () -> Unit, onOpenDetail: (TrendMetric) -> Unit = {}) {
    val scroll = rememberScrollState()
    HealthGate(vm, onRequest, dayNav = true) { m ->
        // legge settingsRev per ricomporre se cambia l'obiettivo
        @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
        val sl = m.sleep
        var phase by remember { mutableStateOf<Phase?>(null) }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SleepDoubtCards(vm)
            if (sl == null) {
                PCard(Modifier) {
                    Text("Nessun dato di sonno per stanotte", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Sincronizza il tuo dispositivo con Health Connect e riapri l'app.",
                        color = C.dim,
                        fontSize = 13.sp,
                    )
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressScale { onOpenDetail(TrendMetric.SLEEP) }
                        .glass(RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Durata", color = C.dim, fontSize = 13.sp)
                        val shown = rememberSpringValue(sl.asleepMin.toFloat(), "sleep-dur")
                        Text(fmtMin(shown.toInt()), color = C.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        val eff = if (sl.inBedMin > 0) sl.asleepMin * 100 / sl.inBedMin else 0
                        Text("Efficienza $eff % · obiettivo ${"%.1f".format(vm.prefs.sleepTargetH)} h", color = C.dim, fontSize = 12.sp)
                    }
                    Box(Modifier.size(width = 1.dp, height = 56.dp).background(C.line))
                    Column(Modifier.padding(start = 20.dp), horizontalAlignment = Alignment.Start) {
                        Text("Punteggio", color = C.dim, fontSize = 13.sp)
                        val shown = rememberSpringValue(sl.score.toFloat(), "sleep-score")
                        Text("${shown.toInt()}", color = C.sleep, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (sl.hasStages && sl.stages.isNotEmpty()) {
                    PCard(Modifier) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ipnogramma", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${clock.format(sl.start)} – ${clock.format(sl.end)}", color = C.dim, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Hypnogram(sl.stages, sl.start, sl.end)
                    }
                } else if (!sl.hasStages) {
                    PCard(Modifier) {
                        Text("Il dispositivo non ha fornito le fasi del sonno: vedi solo la durata complessiva.", color = C.dim, fontSize = 13.sp)
                    }
                }
                NightChartCard(vm, sl)
                if (sl.hasStages) {
                    val phases = phasesOf(sl)
                    Box(Modifier) {
                        DataList {
                            phases.forEachIndexed { i, p ->
                                if (i > 0) RowDivider()
                                DataRow(p.name, fmtMin(p.min), "${share(p, phases)} %", dot = p.color) { phase = p }
                            }
                        }
                    }
                }
            }

            sl?.let { GoogleSleepCard(vm, it) }
            sl?.let { ScoreNoteCard(vm, it) }
            sl?.let { SleepJudgmentsCard(it, (vm.prefs.sleepTargetH * 60).toInt(), m.sleepHrDip) }
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadSleepPlan() }
            vm.sleepPlan()?.let { p ->
                PCard(Modifier) {
                    Text("Stanotte", color = C.dim, fontSize = 12.sp)
                    Text("A letto entro le ${app.pulse.data.SleepPlanner.fmt(p.bedtimeMin)}", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Sveglia alle ${app.pulse.data.SleepPlanner.fmt(p.wakeMin)} (${p.wakeReason}) · dormi ${fmtMin(p.needMin)}" +
                            if (p.extraMin > 0) ", ${p.extraMin} min in più per recuperare" else "",
                        color = C.dim, fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (p.standardOnly) app.pulse.data.SleepPlanner.STANDARD_NOTE else
                        if (p.debtMin == 0) "Nessun debito di sonno negli ultimi ${p.nights} giorni con dati."
                        else "Debito di sonno: ${app.pulse.data.SleepPlanner.debtText(p.debtMin)} rispetto all'obiettivo negli ultimi ${p.nights} giorni con dati.",
                        color = if (p.debtMin >= 120) C.warn else C.dim, fontSize = 13.sp,
                    )
                    Text(app.pulse.data.SleepPlanner.PLAN_NOTE, color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            val target = (vm.prefs.sleepTargetH * 60).toInt()
            var picked by remember { mutableStateOf<Int?>(null) }
            var offset by remember { mutableStateOf(0) }
            var explore by remember { mutableStateOf(false) }
            val today = java.time.LocalDate.now()
            val night = vm.sleepMinutes()
            val naps = vm.napMinutes()
            // Totale del giorno: notte più pisolini. La notte resta distinta nel testo e nel colore della barra.
            val minutes = (night.keys + naps.keys).associateWith { (night[it] ?: 0) + (naps[it] ?: 0) }
            val oldest = vm.oldestDataDate()
            val maxOffset = HistoryRange.maxOffset(today, oldest, 7)
            val end = HistoryRange.windowEnd(today, offset, 7)
            val hist = (6 downTo 0).map { back -> end.minusDays(back.toLong()).let { it to (minutes[it] ?: 0) } }
            Box(Modifier) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sel = picked?.let { hist.getOrNull(it) }
                    SectionHeader(
                        if (offset == 0) "Ultimi 7 giorni" else "Settimana",
                        sel?.let { "${it.first.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN)} ${it.first.dayOfMonth}: ${if (it.second > 0) fmtMin(it.second) else "nessun dato"}" + (naps[it.first]?.let { n -> if (night[it.first] == null) " (solo riposo)" else " (di cui ${fmtMin(n)} di riposo a parte)" } ?: "") }
                            ?: "obiettivo ${"%.1f".format(vm.prefs.sleepTargetH)} h",
                    )
                    PeriodHeader(
                        HistoryRange.label(end, 7, today), canPrev = offset < maxOffset, canNext = offset > 0,
                        onPrev = { picked = null; offset++ }, onNext = { picked = null; offset-- },
                        onNow = if (offset > 0) ({ picked = null; offset = 0 }) else null,
                        onExpand = { explore = true },
                    )
                    val top = max(target, hist.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .periodSwipe(onPrev = { if (offset < maxOffset) { picked = null; offset++ } }, onNext = { if (offset > 0) { picked = null; offset-- } })
                            .glass(RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .height(132.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        hist.forEachIndexed { i, (date, min) ->
                            val on = picked == i
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { picked = if (on) null else i },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                val h = rememberSpringValue((90f * min / top).coerceAtLeast(if (min > 0) 4f else 2f), "sleep-bar-$offset-$i-$min")
                                val color = when {
                                    on -> C.accent
                                    (night[date] ?: 0) >= target -> C.sleep
                                    else -> C.sleep.copy(alpha = 0.4f)
                                }
                                Box(Modifier.size(width = 16.dp, height = h.dp).clip(RoundedCornerShape(5.dp)).background(color))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ITALIAN).uppercase(),
                                    color = if (on) C.text else C.dim,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            if (hist.any { it.first in naps }) Text(
                "Le barre includono pisolini e riposi a parte: si colorano in pieno solo se la notte da sola raggiunge l'obiettivo.",
                color = C.dim, fontSize = 11.sp,
            )
            if (explore) HistoryExplorer(
                if (naps.isEmpty()) "Sonno" else "Sonno, riposi inclusi", C.sleep, fullSeries(oldest, today, minutes.mapValues { it.value.toDouble() }),
                fmt = { fmtMin(it.toInt()) }, goal = target.toDouble(), initialScale = 1, onDismiss = { explore = false },
            )
            Spacer(Modifier.height(12.dp))
        }
        phase?.let { p ->
            val all = sl?.let { phasesOf(it) } ?: emptyList()
            DetailSheet({ phase = null }) {
                SheetHeader(p.name, fmtMin(p.min), p.color, "${share(p, all)} % della notte · tipico ${p.typical}")
                AnimatedBar(share(p, all) / 100f, p.color, "phase-${p.name}", height = 8.dp)
                SheetNote(p.about)
            }
        }
    }
}

private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.systemDefault())

private fun phasesOf(sl: SleepSummary): List<Phase> = listOf(
    Phase("Profondo", sl.deepMin, C.deep, "Il sonno più riposante: il corpo si ripara, rafforza le difese e recupera la fatica fisica. Si concentra nella prima metà della notte.", "13–23 %"),
    Phase("REM", sl.remMin, C.rem, "Serve a memoria, apprendimento ed equilibrio emotivo. Aumenta verso il mattino.", "20–25 %"),
    Phase("Leggero", sl.lightMin, C.light, "È la fase di passaggio e occupa la parte più lunga della notte. Un valore alto da solo non è un problema.", "45–55 %"),
    Phase("Sveglio", sl.awakeMin, C.awake, "Brevi risvegli durante la notte sono normali e spesso non te ne accorgi.", "fino al 5–8 %"),
)

private fun share(p: Phase, all: List<Phase>): Int {
    val total = all.sumOf { it.min }
    return if (total > 0) (p.min * 100f / total).toInt() else 0
}
