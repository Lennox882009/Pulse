package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ChartMath
import app.pulse.data.DayMetrics
import app.pulse.data.HrTrace
import app.pulse.data.Scores
import app.pulse.data.SickPhase
import app.pulse.data.SleepSummary
import app.pulse.data.StrainGoal
import app.pulse.data.TodayHeadline
import app.pulse.data.WorkoutItem
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Oggi, per argomento: tre anelli, una frase, le domande da rispondere e poi una sezione per tema
 * (Sonno, Allenamento, Corpo), ognuna col suo colore e il suo tipo di disegno.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(vm: MainViewModel, onRequest: () -> Unit, onOpenDetail: (TrendMetric) -> Unit = {}, onOpenSport: () -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val settingsRev = vm.settingsRev
    val scroll = rememberScrollState()
    HealthGate(vm, onRequest, dayNav = true, inbox = true) { m ->
        var sheet by remember { mutableStateOf<String?>(null) }
        val date = vm.selectedDate ?: LocalDate.now()
        val isToday = vm.selectedDate == null
        val waiting = if (m.recovery == null) vm.healthyNormWaiting(date) else null
        val calibrating = waiting != null || m.recoveryCalibrationDays in 1..6
        val phase = vm.sickDays.phase(date)
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = vm.loading,
            onRefresh = { vm.refresh(force = true) },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Column(Modifier.enterStagger(0), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    ScoreRings(m, calibrating, onOpenDetail)
                    Headline(vm, m, calibrating, waiting?.text, phase, isToday)
                }
                if (isToday) {
                    Column(Modifier.enterStagger(1), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        TonightTodayCard(vm)
                        MorningCard(vm)
                        SleepDoubtCards(vm)
                        FeedbackCard(vm)
                    }
                }
                Column(Modifier.enterStagger(2), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopicHeader("Sonno", C.sleep) { onOpenDetail(TrendMetric.SLEEP) }
                    SleepBlock(m.sleep, (vm.prefs.sleepTargetH * 60).toInt()) { onOpenDetail(TrendMetric.SLEEP) }
                }
                Column(Modifier.enterStagger(3), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopicHeader("Allenamento", C.strain, onOpen = onOpenSport)
                    WorkoutBlock(vm, m, date, isToday, Scores.strainGoal(m.recovery, phase))
                }
                Column(Modifier.enterStagger(4), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopicHeader("Corpo", C.body, hint = "rispetto alla tua norma")
                    BodyTiles(vm, m, onOpenDetail, onOpenSteps = { sheet = "steps" }, onOpenKcal = { sheet = "kcal" })
                }
                if (vm.prefs.calendarEnabled) CalendarCard(vm)
                if (isToday) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InsightsCard(vm)
                        LoadCard(vm, compact = true)
                    }
                }
                RecoveryFootnote(vm, m)
                Spacer(Modifier.height(4.dp))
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

/** I tre punteggi del giorno alla pari, ognuno col colore del suo argomento. */
@Composable
private fun ScoreRings(m: DayMetrics, calibrating: Boolean, onOpenDetail: (TrendMetric) -> Unit) {
    val rec = m.recovery.takeUnless { calibrating }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ScoreRing(
            "Recupero", rec?.let { C.recoveryColor(it) } ?: C.dim, rec?.toFloat(), 100f,
            { "${it.roundToInt()}" }, Modifier.weight(1f),
        ) { onOpenDetail(TrendMetric.RECOVERY) }
        ScoreRing(
            "Sforzo", C.strain, m.strain.toFloat(), 21f,
            { "%.1f".format(it) }, Modifier.weight(1f),
        ) { onOpenDetail(TrendMetric.STRAIN) }
        ScoreRing(
            "Sonno", C.sleep, m.sleep?.score?.toFloat(), 100f,
            { "${it.roundToInt()}" }, Modifier.weight(1f),
        ) { onOpenDetail(TrendMetric.SLEEP) }
    }
}

@Composable
private fun ScoreRing(
    label: String,
    color: Color,
    number: Float?,
    max: Float,
    format: (Float) -> String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val counted = number?.let { rememberSpringValue(it, "today-ring-value-$label") }
    val spoken = "$label ${number?.let(format) ?: "non disponibile"}"
    Column(
        modifier.pressScale(onClick).semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ring(
            progress = (number ?: 0f) / max,
            color = color,
            diameter = 100.dp,
            stroke = 10.dp,
            animationId = "today-ring-$label",
        ) {
            Text(counted?.let(format) ?: "--", color = C.text, fontSize = 28.sp, fontWeight = FontWeight.Black)
        }
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** La frase grande, il perché, e le avvertenze su quanto è affidabile il Recupero. */
@Composable
private fun Headline(vm: MainViewModel, m: DayMetrics, calibrating: Boolean, waiting: String?, phase: SickPhase?, isToday: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            TodayHeadline.compute(m.recovery, calibrating, isToday, m.strain, phase),
            color = C.text, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold,
        )
        val hrv = delta(m.hrv, m.hrvBase)
        val why = listOfNotNull(
            hrv?.let { if (it >= 0) "HRV sopra la tua media" else "HRV sotto la tua media" },
            m.sleep?.let { "${fmtMin(it.asleepMin)} di sonno" },
        ).joinToString(" e ")
        if (why.isNotEmpty()) Text("$why.", color = C.dim, fontSize = 13.sp, lineHeight = 18.sp)
        val note = when {
            waiting != null -> "$waiting. Il Recupero torna quando si può confrontare con il tuo stato normale."
            m.recoveryCalibrationDays in 1..6 -> recoveryInfo(vm, m).displayMessage
            m.recovery == null -> "Il recupero richiede HRV, FC a riposo o dati di sonno di stanotte. Indossa il dispositivo anche di notte per averlo."
            else -> null
        }
        note?.let { Text(it, color = C.dim, fontSize = 12.sp) }
        val hrvNote = when {
            m.recovery != null && m.hrv == null -> app.pulse.data.HrvNights.MISSING_TEXT
            waiting == null && m.hrv != null && m.hrvBase == null && m.hrvNights != null -> app.pulse.data.HrvBaseline.buildingText(m.hrvNights)
            else -> null
        }
        hrvNote?.let { Text(it, color = C.dim, fontSize = 12.sp) }
    }
}

private fun recoveryInfo(vm: MainViewModel, m: DayMetrics) = app.pulse.data.EstimateInfo.recovery(
    m.recovery, m.recoveryCalibrationDays, vm.calibration.morningCount.toDouble(),
    m.hrv != null, m.rhr != null, m.sleep != null,
)

/** Quanto è personale il Recupero: utile da sapere, ma non da leggere ogni mattina in cima alla pagina. */
@Composable
private fun RecoveryFootnote(vm: MainViewModel, m: DayMetrics) {
    val info = recoveryInfo(vm, m)
    val standard = m.recovery != null && m.recoveryCalibrationDays !in 1..6 && info.sufficiency == app.pulse.data.Sufficiency.STANDARD
    val preliminary = m.hrv != null && m.hrvBase != null && m.hrvBaselineStatus == app.pulse.data.HrvBaselineStatus.PRELIMINARY
    if (!standard && !preliminary) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (standard) Text(info.displayMessage, color = C.dim, fontSize = 12.sp)
        if (preliminary) Text(app.pulse.data.HrvBaseline.PRELIMINARY_TEXT, color = C.dim, fontSize = 12.sp)
    }
}

private val clockFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun clock(i: Instant): String = clockFmt.format(i.atZone(ZoneId.systemDefault()))

/** Sonno: durata grande, orari e la notte divisa in fasi. */
@Composable
private fun SleepBlock(sleep: SleepSummary?, targetMin: Int, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(onClick)
            .clip(RoundedCornerShape(24.dp))
            .background(topicFill(C.sleep))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sleep == null) Text("Nessun dato di sonno per questa notte.", color = C.dim, fontSize = 14.sp)
        else SleepNight(sleep, targetMin)
    }
}

@Composable
private fun SleepNight(sleep: SleepSummary, targetMin: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(fmtMin(sleep.asleepMin), color = C.text, fontSize = 34.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text("${clock(sleep.start)} – ${clock(sleep.end)}", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (sleep.hasStages) {
            val phases = listOf(
                Triple("Profondo", sleep.deepMin, C.deep),
                Triple("REM", sleep.remMin, C.rem),
                Triple("Leggero", sleep.lightMin, C.light),
                Triple("Sveglio", sleep.awakeMin, C.awake),
            ).filter { it.second > 0 }
            if (phases.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    phases.forEach { (_, min, color) ->
                        Box(Modifier.weight(min.toFloat()).height(22.dp).clip(RoundedCornerShape(4.dp)).background(color))
                    }
                }
                Text(legend(phases), color = C.dim, fontSize = 12.sp, lineHeight = 18.sp)
            }
        } else {
            val target = targetMin.coerceAtLeast(1)
            AnimatedBar(sleep.asleepMin.toFloat() / target, C.sleep, "today-sleep-bar", height = 10.dp)
            Text("Obiettivo ${fmtMin(target)} · fasi non disponibili per questa notte", color = C.dim, fontSize = 12.sp)
        }
    }
}

/** Legenda della barra delle fasi: un quadratino del colore di ogni fase e la sua durata. */
private fun legend(phases: List<Triple<String, Int, Color>>): AnnotatedString = buildAnnotatedString {
    phases.forEachIndexed { i, (name, min, color) ->
        if (i > 0) append("   ")
        withStyle(SpanStyle(color = color)) { append("■\u00A0") }
        // Spazi non interrompibili: nome e durata restano sulla stessa riga.
        append("$name ${fmtMin(min)}".replace(' ', '\u00A0'))
    }
}

/** Allenamento: quelli del giorno con l'andamento del battito; se oggi non ce ne sono, cosa fare. */
@Composable
private fun WorkoutBlock(vm: MainViewModel, m: DayMetrics, date: LocalDate, isToday: Boolean, goal: StrainGoal?) {
    val zone = ZoneId.systemDefault()
    val workouts = vm.allWorkouts(m.workouts).filter { it.start.atZone(zone).toLocalDate() == date }.sortedBy { it.start }
    var openId by remember { mutableStateOf<String?>(null) }
    val goalText = goal?.let { "obiettivo ${it.low.toInt()}–${it.high.toInt()} (${it.label})" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        workouts.forEach { w -> WorkoutTodayCard(vm, w) { openId = w.id } }
        if (workouts.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isToday) {
                    val advice = vm.todayAdvice()
                    Text("Cosa fare oggi", color = C.dim, fontSize = 12.sp)
                    Text(advice?.title ?: "Nessun allenamento per ora", color = C.text, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                    if (advice != null) {
                        // Al mattino la proposta di recupero ha già la sua scheda qui sotto, col tasto Avvia.
                        val tip = advice.tip
                        val text = if (tip != null && LocalTime.now().hour < 12) advice.text.removeSuffix(" " + tip.text) else advice.text
                        Text(text, color = C.text, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    Text(
                        goalText?.let { "Sforzo ${"%.1f".format(m.strain)} · $it" } ?: "Sforzo ${"%.1f".format(m.strain)} · oggi riposa",
                        color = C.dim, fontSize = 12.sp,
                    )
                } else {
                    Text("Nessun allenamento registrato in questo giorno.", color = C.dim, fontSize = 14.sp)
                }
            }
        } else {
            Text(
                "Sforzo del giorno ${"%.1f".format(m.strain)}" + (goalText?.let { " · $it" } ?: ""),
                color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (isToday) RecoveryTipCard(vm)
    }
    workouts.firstOrNull { it.id == openId }?.let { w -> WorkoutDetailSheet(vm, w) { openId = null } }
}

@Composable
private fun WorkoutTodayCard(vm: MainViewModel, w: WorkoutItem, onClick: () -> Unit) {
    LaunchedEffect(w.id, w.end, vm.metrics) { vm.loadWorkoutHr(w) }
    val samples = vm.workoutHr[w.id]
    val points = remember(samples, w.start, w.end) { HrTrace.points(samples.orEmpty(), w.start, w.end) }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(onClick)
            .clip(RoundedCornerShape(24.dp))
            .background(topicFill(C.strain))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(w.title, color = C.text, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
            Text("${clock(w.start)} · ${Duration.between(w.start, w.end).toMinutes()} min", color = C.dim, fontSize = 13.sp)
        }
        if (points.size >= 5) HrArea(points, hrGap(w), C.strain)
        val sets = vm.hevyDetail(w.id)?.workingSets?.takeIf { it > 0 }
        Text(
            listOfNotNull(
                "Sforzo ${"%.1f".format(w.strain)}",
                w.avgHr?.let { "FC media $it" },
                w.maxHr?.let { "massima $it" },
                sets?.let { if (it == 1) "1 serie" else "$it serie" },
            ).joinToString(" · "),
            color = C.dim, fontSize = 12.sp,
        )
        app.pulse.data.MechanicalStrain.badge(w.strainSource, w.standardStrain, w.type == androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING)?.let {
            Text(it, color = C.warn, fontSize = 12.sp)
        }
    }
}

/** Più di 3 minuti senza misure (o di un ventesimo, se l'allenamento è lungo) interrompono la linea. */
internal fun hrGap(w: WorkoutItem): Float =
    (180_000f / Duration.between(w.start, w.end).toMillis().coerceAtLeast(1L)).coerceAtLeast(0.05f)

/** Andamento del battito durante l'allenamento; dove mancano misure la linea si interrompe. */
@Composable
internal fun HrArea(points: List<HrTrace.Point>, maxGap: Float, color: Color, height: Dp = 56.dp) {
    val lo = points.minOf { it.bpm }
    val hi = points.maxOf { it.bpm }
    val spoken = "Battito durante l'allenamento, da ${lo.roundToInt()} a ${hi.roundToInt()} battiti al minuto"
    Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = spoken }) {
        val pad = 2.dp.toPx()
        val span = (hi - lo).coerceAtLeast(10f)
        fun at(p: HrTrace.Point) = Offset(p.x * size.width, pad + (1f - (p.bpm - lo) / span) * (size.height - 2 * pad))
        // Un buco più largo di maxGap apre un tratto nuovo.
        val runs = mutableListOf(mutableListOf(points.first()))
        points.zipWithNext { a, b -> if (b.x - a.x > maxGap) runs.add(mutableListOf(b)) else runs.last().add(b) }
        runs.filter { it.size > 1 }.forEach { run ->
            val line = Path().apply {
                moveTo(at(run.first()).x, at(run.first()).y)
                run.drop(1).forEach { lineTo(at(it).x, at(it).y) }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(at(run.last()).x, size.height)
                lineTo(at(run.first()).x, size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.22f))
            drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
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
