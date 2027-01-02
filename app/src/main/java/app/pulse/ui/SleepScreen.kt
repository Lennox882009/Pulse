package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.HistoryRange
import app.pulse.data.SleepPlanner
import app.pulse.data.SleepText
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
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            // Una notte aperta dallo storico si vede dall'inizio della pagina.
            LaunchedEffect(vm.sleepNightRequest) {
                if (vm.sleepNightRequest) { scroll.scrollTo(0); vm.sleepNightRequest = false }
            }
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
                SleepHero(sl, (vm.prefs.sleepTargetH * 60).toInt()) { onOpenDetail(TrendMetric.SLEEP) }
            }

            LaunchedEffect(Unit) { vm.loadSleepPlan() }
            if (vm.selectedDate == null) TonightCard(vm)

            if (sl != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopicHeader("La notte", C.sleep)
                    if (sl.hasStages && sl.stages.isNotEmpty()) {
                        Hypnogram(sl.stages, sl.start, sl.end)
                    } else if (!sl.hasStages) {
                        Text("Il dispositivo non ha fornito le fasi del sonno: vedi solo la durata complessiva.", color = C.dim, fontSize = 13.sp)
                    }
                    if (sl.hasStages) PhaseTiles(phasesOf(sl)) { phase = it }
                }
                NightChartSection(vm, sl)
                SleepJudgmentsSection(sl, (vm.prefs.sleepTargetH * 60).toInt(), m.sleepHrDip)
            }

            SleepWeek(vm)

            if (sl != null && (vm.googleHealthConnected || vm.googleScoreField)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TopicHeader("Confronto con Google", C.sleep)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.sleep)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (vm.googleHealthConnected) GoogleSleepContent(vm, sl)
                        if (vm.googleHealthConnected && vm.googleScoreField) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                        if (vm.googleScoreField) ScoreNoteContent(vm, sl)
                    }
                }
            }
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

/** Durata grande, anello del punteggio, orari e quanto manca all'obiettivo. */
@Composable
private fun SleepHero(sl: SleepSummary, targetMin: Int, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().pressScale(onOpen), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                val shown = rememberSpringValue(sl.asleepMin.toFloat(), "sleep-dur")
                Text(fmtMin(shown.toInt()), color = C.text, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Black)
                val eff = if (sl.inBedMin > 0) sl.asleepMin * 100 / sl.inBedMin else 0
                Text("${clock.format(sl.start)} – ${clock.format(sl.end)} · efficienza\u00A0$eff\u00A0%", color = C.dim, fontSize = 14.sp)
            }
            Ring(sl.score / 100f, C.sleep, 96.dp, stroke = 9.dp, animationId = "sleep-score-ring") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${sl.score}", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("punteggio", color = C.dim, fontSize = 10.sp)
                }
            }
        }
        AnimatedBar(sl.asleepMin.toFloat() / targetMin.coerceAtLeast(1), C.sleep, "sleep-goal", height = 10.dp)
        Text(SleepText.goalDelta(sl.asleepMin, targetMin), color = C.dim, fontSize = 13.sp)
    }
}

/** A che ora andare a letto stanotte, con il perché. */
@Composable
private fun TonightCard(vm: MainViewModel) {
    val p = vm.sleepPlan() ?: return
    var changing by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(C.sleep.copy(alpha = if (C.isLight) 0.14f else 0.22f).compositeOver(C.card))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Stanotte", color = C.text.copy(alpha = 0.8f), fontSize = 13.sp)
        Text("A letto entro le ${SleepPlanner.fmt(p.bedtimeMin)}", color = C.text, fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black)
        Text(
            "Sveglia alle ${SleepPlanner.fmt(p.wakeMin)} (${p.wakeReason}) · dormi ${fmtMin(p.needMin)}" +
                if (p.extraMin > 0) ", ${p.extraMin} min in più per recuperare" else "",
            color = C.text, fontSize = 14.sp,
        )
        Text(
            if (p.standardOnly) SleepPlanner.STANDARD_NOTE
            else if (p.debtMin == 0) "Nessun debito di sonno negli ultimi ${p.nights} giorni con dati."
            else "Debito di sonno: ${SleepPlanner.debtText(p.debtMin)} rispetto all'obiettivo negli ultimi ${p.nights} giorni con dati.",
            color = if (p.debtMin >= 120) C.warn else C.text.copy(alpha = 0.8f), fontSize = 13.sp,
        )
        Text(if (p.wakeSet) SleepPlanner.SET_NOTE else SleepPlanner.PLAN_NOTE, color = C.text.copy(alpha = 0.7f), fontSize = 11.sp)
        WakeButton(vm) { changing = true }
    }
    if (changing) WakeSheet(vm) { changing = false }
}

/** Le quattro fasi in quadrati due per due; un tocco apre la spiegazione. */
@Composable
private fun PhaseTiles(phases: List<Phase>, onOpen: (Phase) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        phases.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { p ->
                    val share = share(p, phases)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(topicFill(C.sleep))
                            .clickable { onOpen(p) }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(p.color))
                            Text(p.name, color = C.dim, fontSize = 13.sp)
                        }
                        Text(fmtMin(p.min), color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        AnimatedBar(share / 100f, p.color, "tile-${p.name}", height = 5.dp)
                        Text("$share % · ".replace(" %", "\u00a0%") + (if (p.typical.startsWith("fino")) p.typical else "tipico ${p.typical}").replace(" %", "\u00a0%"), color = C.dim, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Il sonno degli ultimi 7 giorni (o di una settimana passata), pisolini compresi. */
@Composable
private fun SleepWeek(vm: MainViewModel) {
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopicHeader(if (offset == 0) "Ultimi 7 giorni" else "Settimana", C.sleep, hint = "obiettivo ${"%.1f".format(vm.prefs.sleepTargetH)} h")
        picked?.let { hist.getOrNull(it) }?.let { sel ->
            Text(
                "${sel.first.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN)} ${sel.first.dayOfMonth}: ${if (sel.second > 0) fmtMin(sel.second) else "nessun dato"}" +
                    (naps[sel.first]?.let { n -> if (night[sel.first] == null) " (solo riposo)" else " (di cui ${fmtMin(n)} di riposo a parte)" } ?: ""),
                color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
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
                .clip(RoundedCornerShape(24.dp))
                .background(topicFill(C.sleep))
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
                    Box(Modifier.size(width = 20.dp, height = h.dp).clip(RoundedCornerShape(6.dp)).background(color))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ITALIAN).uppercase(),
                        color = if (on) C.text else C.dim,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        if (hist.any { it.first in naps }) Text(
            "Le barre includono pisolini e riposi a parte: si colorano in pieno solo se la notte da sola raggiunge l'obiettivo.",
            color = C.dim, fontSize = 11.sp,
        )
    }
    // Il Coach può chiedere di aprire lo storico su un periodo preciso.
    LaunchedEffect(vm.sleepHistoryRequest) { if (vm.sleepHistoryRequest != null) explore = true }
    if (explore) SleepHistoryScreen(vm) { explore = false }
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
