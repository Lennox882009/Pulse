package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.NightGrade
import app.pulse.data.Period
import app.pulse.data.PeriodSpan
import app.pulse.data.SleepHistory
import app.pulse.data.SleepNight
import app.pulse.data.SleepTally
import app.pulse.data.WorkoutHistory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val nightTitle = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val nightTitleYear = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN)
private val clockTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)
private val shortWeekDay = DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN)
private val shortMonth = DateTimeFormatter.ofPattern("LLL", Locale.ITALIAN)
private val longMonth = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)

private fun String.upperFirst() = replaceFirstChar { it.uppercase() }
private fun hm(minutes: Int) = "${minutes / 60}:%02d".format(minutes % 60)

private fun gradeColor(g: NightGrade): Color = when (g) {
    NightGrade.GOOD -> topicText(C.sleep)
    NightGrade.FAIR -> C.sleep.copy(alpha = 0.4f).compositeOver(C.card)
    NightGrade.POOR -> C.warn
    NightGrade.UNRATED -> C.dim.copy(alpha = 0.35f).compositeOver(C.card)
}

private fun onGrade(g: NightGrade): Color = when (g) {
    NightGrade.GOOD, NightGrade.POOR -> onTopic()
    else -> C.text
}

private fun gradeName(g: NightGrade): String = when (g) {
    NightGrade.GOOD -> "Buona, ${SleepHistory.GOOD_FROM} o più"
    NightGrade.FAIR -> "Discreta, ${SleepHistory.FAIR_FROM}-${SleepHistory.GOOD_FROM - 1}"
    NightGrade.POOR -> "Scarsa, sotto ${SleepHistory.FAIR_FROM}"
    NightGrade.UNRATED -> "Senza punteggio"
}

private fun spoken(n: SleepNight): String =
    "${n.date.dayOfMonth}: ${fmtMin(n.totalMin)}" + (n.score?.takeIf { n.grade != NightGrade.UNRATED }?.let { ", punteggio $it" } ?: "")

/** Lo Storico del sonno: per settimana, mese o anno, con le notti buone e cattive e il confronto con prima. */
@Composable
fun SleepHistoryScreen(vm: MainViewModel, startWithScore: Boolean = false, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    val target = (vm.prefs.sleepTargetH * 60).toInt()
    var period by remember { mutableStateOf(WorkoutHistory.period(PeriodSpan.MONTH, today)) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    var showScore by remember { mutableStateOf(startWithScore) }
    LaunchedEffect(vm.sleepHistoryRequest) {
        vm.sleepHistoryRequest?.let {
            period = it
            picked = null
            vm.sleepHistoryRequest = null
        }
    }

    val nights = vm.sleepNights()
    val inside = SleepHistory.inPeriod(nights, period)
    val tally = SleepHistory.tally(inside)
    val previousRange = SleepHistory.previousRange(period, today)
    val previousInside = SleepHistory.inPeriod(nights, previousRange)
    val previous = SleepHistory.tally(previousInside)
    val first = nights.keys.minOrNull()
    val selected = picked?.let { nights[it] }?.takeIf { it.date in period } ?: inside.lastOrNull()

    fun show(p: Period) {
        period = p
        picked = null
    }

    fun open(n: SleepNight) {
        onDismiss()
        vm.openSleepNight(n.date)
    }

    TopicFullScreen("Storico del sonno", C.sleep, onDismiss) {
        item {
            PillSelector(
                listOf("Settimana", "Mese", "Anno"), period.span.ordinal,
                { i ->
                    val span = PeriodSpan.entries[i]
                    if (span != period.span) show(WorkoutHistory.period(span, minOf(period.end, today)))
                },
                color = C.sleep, onColor = onTopic(), itemHeight = 40.dp,
            )
        }
        item {
            val before = WorkoutHistory.shift(period, -1)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                ArrowButton("‹", "Periodo precedente", first != null && !before.end.isBefore(first), C.sleep) { show(before) }
                Text(
                    WorkoutHistory.title(period), color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                ArrowButton("›", "Periodo successivo", period.end.isBefore(today), C.sleep) { show(WorkoutHistory.shift(period, 1)) }
            }
        }
        if (inside.isEmpty()) {
            item {
                Text("Nessuna notte registrata in questo periodo.", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp))
            }
            return@TopicFullScreen
        }
        item {
            Column(Modifier.padding(top = 16.dp)) {
                Text(fmtMin(tally.avgMin ?: 0), color = C.text, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Black)
                Text(
                    if (tally.napped) "in media al giorno, riposi inclusi" else "in media a notte",
                    color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                SleepHistory.comparison(tally, previous, period, today)?.let { Text(it, color = topicText(C.sleep), fontSize = 14.sp) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(tally.avgScore?.toString() ?: "--", "punteggio medio", Modifier.weight(1f))
                Figure(tally.good.toString(), if (tally.good == 1) "notte buona" else "notti buone", Modifier.weight(1f))
                Figure(tally.poor.toString(), if (tally.poor == 1) "notte scarsa" else "notti scarse", Modifier.weight(1f))
            }
        }
        when (period.span) {
            PeriodSpan.MONTH -> {
                item { NightGrid(period, nights, selected?.date) { picked = it } }
                item { GradeLegend(inside) }
                selected?.let { n -> item { NightCard(n, today) { open(n) } } }
                item { Trend(period, inside, target, showScore, selected?.date) { showScore = it } }
            }
            PeriodSpan.WEEK -> {
                item { WeekBars(period, nights, target, selected?.date) { picked = it } }
                item { GradeLegend(inside) }
                selected?.let { n -> item { NightCard(n, today) { open(n) } } }
            }
            PeriodSpan.YEAR -> {
                val months = SleepHistory.months(nights, period)
                item { MonthBars(period, months.associate { it.start.monthValue to it.tally }, target, showScore) { showScore = it } }
                item { YearNights(period, nights) }
                item { GradeLegend(inside) }
                item { Box(Modifier.padding(top = 20.dp)) { TopicHeader("Mese per mese", C.sleep) } }
                months.asReversed().forEach { m ->
                    item(key = m.start.toString()) {
                        SleepMonthLine(m.start, m.tally, m.deltaMin) { show(WorkoutHistory.period(PeriodSpan.MONTH, m.start)) }
                    }
                }
            }
        }
        if (previous.nights > 0) item {
            Compare(period, previousRange, tally, previous)
        }
    }
}

/** Il calendario del mese: ogni notte ha il colore di come è andata. */
@Composable
private fun NightGrid(month: Period, nights: Map<LocalDate, SleepNight>, selected: LocalDate?, onPick: (LocalDate) -> Unit) {
    val cells: List<LocalDate?> = List(month.start.dayOfWeek.value - 1) { null } +
        (1..month.end.dayOfMonth).map { month.start.withDayOfMonth(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("lun", "mar", "mer", "gio", "ven", "sab", "dom").forEach {
                Text(it, color = C.dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    if (d == null) {
                        Spacer(Modifier.weight(1f))
                        continue
                    }
                    val n = nights[d]
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(if (n == null) topicFill(C.sleep) else gradeColor(n.grade))
                            .then(if (d == selected) Modifier.border(3.dp, C.text, shape) else Modifier)
                            .clickable(enabled = n != null) { onPick(d) }
                            .semantics { contentDescription = n?.let { spoken(it) } ?: "${d.dayOfMonth}: nessun dato" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            d.dayOfMonth.toString(),
                            color = if (n == null) C.dim else onGrade(n.grade),
                            fontSize = 13.sp, fontWeight = if (n == null) FontWeight.Normal else FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradeLegend(shown: List<SleepNight>) {
    val grades = listOf(NightGrade.GOOD, NightGrade.FAIR, NightGrade.POOR) +
        listOfNotNull(NightGrade.UNRATED.takeIf { shown.any { n -> n.grade == NightGrade.UNRATED } })
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        grades.forEach { g ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(gradeColor(g)))
                Text(gradeName(g), color = C.dim, fontSize = 12.sp)
            }
        }
    }
}

/** La notte scelta, con il modo di aprirla per intero. */
@Composable
private fun NightCard(n: SleepNight, today: LocalDate, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(24.dp)).background(topicFill(C.sleep)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val title = (if (n.date.year == today.year) nightTitle else nightTitleYear).format(n.date)
        Text("Risveglio di $title", color = C.dim, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(fmtMin(n.minutes), color = C.text, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(
                if (n.grade == NightGrade.UNRATED) "senza punteggio" else "punteggio ${n.score}",
                color = topicText(C.sleep), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
        }
        val start = n.startMs
        val end = n.endMs
        if (start != null && end != null && end > start) {
            val zone = ZoneId.systemDefault()
            Text(
                "A letto dalle ${clockTime.format(Instant.ofEpochMilli(start).atZone(zone))} alle ${clockTime.format(Instant.ofEpochMilli(end).atZone(zone))}",
                color = C.dim, fontSize = 13.sp,
            )
        }
        if (n.napMin > 0) Text("In più ${fmtMin(n.napMin)} di riposo a parte, contato nelle medie.", color = C.dim, fontSize = 13.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, topicText(C.sleep).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .clickable(onClick = onOpen)
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Apri la notte", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun TrendTitle(showScore: Boolean, onScore: (Boolean) -> Unit, unit: String) {
    TopicHeader("Andamento", C.sleep)
    PillSelector(
        listOf("Ore dormite", "Punteggio"), if (showScore) 1 else 0, { onScore(it == 1) },
        color = C.sleep, onColor = onTopic(), itemHeight = 40.dp,
    )
    Text(
        if (showScore) "Punteggio $unit. Tratteggio: notte buona, ${SleepHistory.GOOD_FROM}." else "Ore $unit. Tratteggio: il tuo obiettivo.",
        color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

/** La linea delle notti del mese, con l'obiettivo tratteggiato. */
@Composable
private fun Trend(month: Period, inside: List<SleepNight>, target: Int, showScore: Boolean, selected: LocalDate?, onScore: (Boolean) -> Unit) {
    val points = inside.mapNotNull { n ->
        val v = if (showScore) n.score?.takeIf { n.grade != NightGrade.UNRATED } else n.totalMin
        v?.let { n.date.dayOfMonth to it }
    }
    Column(Modifier.padding(top = 24.dp)) {
        TrendTitle(showScore, onScore, "di ogni notte")
        if (points.isEmpty()) {
            Text("Nessun punteggio in questo mese.", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
            return@Column
        }
        val goal = if (showScore) SleepHistory.GOOD_FROM else target
        // Gradini tondi: ore intere per la durata, decine per il punteggio.
        val unit = if (showScore) 10 else 60
        val lo = (minOf(points.minOf { it.second }, goal) / unit - 1).coerceAtLeast(0) * unit
        val ceiled = (maxOf(points.maxOf { it.second }, goal) + unit - 1) / unit * unit
        val hi = if (showScore) minOf(ceiled, 100) else ceiled
        val measurer = rememberTextMeasurer()
        val line = topicText(C.sleep)
        val dim = C.dim
        val grid = C.line
        val dot = C.text
        val days = month.end.dayOfMonth
        val spokenText = "Andamento del mese: " + points.joinToString(", ") { "${it.first}: " + if (showScore) "${it.second}" else fmtMin(it.second) }
        Canvas(Modifier.fillMaxWidth().height(170.dp).padding(top = 10.dp).semantics { contentDescription = spokenText }) {
            val style = TextStyle(color = dim, fontSize = 11.sp)
            val labels = listOf(lo, (lo + hi) / 2, hi).map { v -> v to measurer.measure(if (showScore) "$v" else hm(v), style) }
            val xLabelH = measurer.measure("31", style).size.height + 4.dp.toPx()
            val left = labels.maxOf { it.second.size.width } + 8.dp.toPx()
            val right = size.width - 8.dp.toPx()
            val top = labels.first().second.size.height / 2f
            val bottom = size.height - xLabelH - top
            fun x(day: Int) = left + (right - left) * (day - 1) / (days - 1)
            fun y(v: Int) = bottom - (bottom - top) * (v - lo) / (hi - lo).coerceAtLeast(1)
            labels.forEach { (v, text) ->
                drawLine(grid, Offset(left, y(v)), Offset(size.width, y(v)), 1.dp.toPx())
                drawText(text, topLeft = Offset(0f, y(v) - text.size.height / 2f))
            }
            drawLine(
                dim, Offset(left, y(goal)), Offset(size.width, y(goal)), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
            )
            val path = Path()
            points.forEachIndexed { i, (day, v) -> if (i == 0) path.moveTo(x(day), y(v)) else path.lineTo(x(day), y(v)) }
            drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (points.size == 1) drawCircle(line, 4.dp.toPx(), Offset(x(points[0].first), y(points[0].second)))
            points.firstOrNull { selected?.dayOfMonth == it.first }?.let { drawCircle(dot, 5.dp.toPx(), Offset(x(it.first), y(it.second))) }
            listOf(1, 8, 15, 22, days).forEach { d ->
                val text = measurer.measure("$d", style)
                drawText(text, topLeft = Offset((x(d) - text.size.width / 2f).coerceIn(0f, size.width - text.size.width), size.height - text.size.height))
            }
        }
    }
}

/** Le sette notti della settimana a barre, colorate come nel calendario. */
@Composable
private fun WeekBars(week: Period, nights: Map<LocalDate, SleepNight>, target: Int, selected: LocalDate?, onPick: (LocalDate) -> Unit) {
    val days = (0L..6L).map { week.start.plusDays(it) }
    val top = maxOf(target, days.maxOf { nights[it]?.totalMin ?: 0 }).coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.sleep)).padding(horizontal = 8.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { d ->
                val n = nights[d]
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = n != null) { onPick(d) }
                        .semantics(mergeDescendants = true) { contentDescription = n?.let { spoken(it) } ?: "${d.dayOfMonth}: nessun dato" }
                        .then(if (d == selected) Modifier.background(C.text.copy(alpha = 0.1f)) else Modifier)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(n?.let { hm(it.totalMin) } ?: "--", color = C.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false)
                    GoalBar(140, n?.let { it.totalMin.toFloat() / top } ?: 0f, target.toFloat() / top, n?.let { gradeColor(it.grade) })
                    Text(shortWeekDay.format(d), color = C.dim, fontSize = 11.sp, softWrap = false)
                    Text("${d.dayOfMonth}", color = C.dim, fontSize = 11.sp, softWrap = false)
                }
            }
        }
        Text("Tratteggio: il tuo obiettivo, ${fmtMin(target)}.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, start = 6.dp))
    }
}

/** Una barra che parte da zero, con il tratto dell'obiettivo alla sua altezza. */
@Composable
private fun GoalBar(height: Int, share: Float, goalShare: Float, color: Color?, inside: String? = null, insideColor: Color = C.text) {
    val dash = C.dim
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .drawWithContent {
                drawContent()
                val y = size.height * (1 - goalShare.coerceIn(0f, 1f))
                drawLine(
                    dash, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (color == null) {
            Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.dim.copy(alpha = 0.2f)))
        } else {
            Box(
                Modifier.fillMaxWidth(0.85f).height((height * share.coerceIn(0f, 1f)).dp).clip(RoundedCornerShape(6.dp)).background(color),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (inside != null) Text(
                    inside, color = insideColor, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, softWrap = false, modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** La media di ogni mese dell'anno. */
@Composable
private fun MonthBars(year: Period, months: Map<Int, SleepTally>, target: Int, showScore: Boolean, onScore: (Boolean) -> Unit) {
    val values = (1..12).map { m -> months[m]?.let { if (showScore) it.avgScore else it.avgMin } }
    val goal = if (showScore) SleepHistory.GOOD_FROM else target
    val top = (if (showScore) 100 else maxOf(goal, values.maxOf { it ?: 0 })).coerceAtLeast(1)
    Column {
        TrendTitle(showScore, onScore, "in media, mese per mese")
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(24.dp)).background(topicFill(C.sleep))
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            values.forEachIndexed { i, v ->
                val month = longMonth.format(year.start.plusMonths(i.toLong()))
                val said = "$month: " + (v?.let { if (showScore) "punteggio $it" else fmtMin(it) } ?: "nessun dato")
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = said },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GoalBar(
                        130, (v ?: 0).toFloat() / top, goal.toFloat() / top, if (v == null) null else topicText(C.sleep),
                        inside = v?.let { if (showScore) "$it" else "${it / 60}h\n%02d".format(it % 60) }, insideColor = onTopic(),
                    )
                    Text(month.take(1).uppercase(), color = C.dim, fontSize = 11.sp, softWrap = false)
                }
            }
        }
    }
}

/** Un quadretto per ogni notte dell'anno, un mese per riga. */
@Composable
private fun YearNights(year: Period, nights: Map<LocalDate, SleepNight>) {
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        TopicHeader("Tutte le notti", C.sleep, hint = "un quadretto per notte")
        val empty = topicFill(C.sleep)
        (0L..11L).forEach { i ->
            val month = year.start.plusMonths(i)
            val list = (1..month.lengthOfMonth()).map { nights[month.withDayOfMonth(it)] }
            val colors = list.map { n -> n?.let { gradeColor(it.grade) } ?: empty }
            val said = "${longMonth.format(month)}: ${list.count { it?.grade == NightGrade.GOOD }} notti buone, " +
                "${list.count { it?.grade == NightGrade.POOR }} scarse, ${list.count { it != null }} registrate"
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = said },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(shortMonth.format(month), color = C.dim, fontSize = 11.sp, modifier = Modifier.width(34.dp), softWrap = false)
                Canvas(Modifier.weight(1f).height(13.dp)) {
                    val slot = size.width / 31
                    val gap = 1.5.dp.toPx()
                    colors.forEachIndexed { d, c ->
                        drawRoundRect(c, Offset(slot * d, 0f), Size(slot - gap, size.height), CornerRadius(2.5.dp.toPx()))
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepMonthLine(month: LocalDate, t: SleepTally, deltaMin: Int?, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(longMonth.format(month).upperFirst(), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(
                        t.avgScore?.let { "punteggio $it" },
                        "${t.good} " + if (t.good == 1) "notte buona" else "notti buone",
                        "${t.nights} " + if (t.nights == 1) "registrata" else "registrate",
                    ).joinToString(" · "),
                    color = C.dim, fontSize = 12.sp,
                )
            }
            Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End) {
                Text(fmtMin(t.avgMin ?: 0), color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                deltaMin?.let {
                    Text(
                        (if (it > 0) "+" else if (it < 0) "−" else "±") + SleepHistory.span(it),
                        color = if (it >= 0) C.recovery else C.warn, fontSize = 12.sp,
                    )
                }
            }
            Text("›", color = C.dim, fontSize = 18.sp, modifier = Modifier.padding(start = 10.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}

/** Le due misure affiancate: il periodo scelto e quello prima. */
@Composable
private fun Compare(period: Period, before: Period, now: SleepTally, then: SleepTally) {
    val title = when (period.span) {
        PeriodSpan.WEEK -> "Rispetto alla settimana prima"
        PeriodSpan.MONTH -> "Rispetto a ${SleepHistory.previousName(period)}"
        PeriodSpan.YEAR -> "Rispetto al ${SleepHistory.previousName(period)}"
    }
    val a = SleepHistory.shortName(period)
    val b = SleepHistory.shortName(before)
    Column(Modifier.padding(top = 24.dp)) {
        TopicHeader(title, C.sleep)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.sleep)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val longest = maxOf(now.avgMin ?: 0, then.avgMin ?: 0).coerceAtLeast(1)
            CompareBlock(
                "Ore di sonno", a, b,
                (now.avgMin ?: 0).toFloat() / longest, (then.avgMin ?: 0).toFloat() / longest,
                fmtMin(now.avgMin ?: 0), fmtMin(then.avgMin ?: 0),
            )
            if (now.avgScore != null && then.avgScore != null) CompareBlock(
                "Punteggio medio", a, b, now.avgScore / 100f, then.avgScore / 100f, "${now.avgScore}", "${then.avgScore}",
            )
            // Quante notti buone sul totale registrato: i due periodi possono avere un numero di notti diverso.
            CompareBlock(
                "Notti buone", a, b,
                now.good.toFloat() / now.nights.coerceAtLeast(1), then.good.toFloat() / then.nights.coerceAtLeast(1),
                "${now.good} su ${now.nights}", "${then.good} su ${then.nights}",
            )
            if (before.end.isBefore(WorkoutHistory.period(before.span, before.start).end)) {
                Text("Del periodo prima contano solo gli stessi giorni.", color = C.dim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CompareBlock(title: String, a: String, b: String, shareA: Float, shareB: Float, valueA: String, valueB: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        CompareRow(a, shareA, valueA, topicText(C.sleep), C.text)
        CompareRow(b, shareB, valueB, C.dim.copy(alpha = 0.5f), C.dim)
    }
}

@Composable
private fun CompareRow(label: String, share: Float, value: String, bar: Color, text: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = C.dim, fontSize = 12.sp, modifier = Modifier.width(92.dp))
        Box(Modifier.weight(1f).height(10.dp)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(bar))
        }
        Text(value, color = text, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
    }
}
