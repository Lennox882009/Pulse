package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pulse.MainViewModel
import app.pulse.data.Bucket
import app.pulse.data.Period
import app.pulse.data.PeriodSpan
import app.pulse.data.Tally
import app.pulse.data.WorkoutFilter
import app.pulse.data.WorkoutHistory
import app.pulse.data.WorkoutItem
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Il colore degli sport diversi dalla palestra, che usa l'arancio dell'allenamento. */
fun otherSportColor(): Color = if (C.isLight) Color(0xFF0284C7) else Color(0xFF38BDF8)

fun sportColor(w: WorkoutItem): Color = if (WorkoutHistory.isGym(w)) C.strain else otherSportColor()

private val rowDay = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)
private val rowDayMonth = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
private val rowTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)
private val dayTitle = DateTimeFormatter.ofPattern("EEEE d", Locale.ITALIAN)
private val weekDay = DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN)
private val monthLong = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)
private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALIAN)

private fun String.cap() = replaceFirstChar { it.uppercase() }

/** Come si scrive il giorno sotto il titolo di un allenamento. */
enum class RowDate { NONE, SHORT, LONG }

private fun rowSubtitle(w: WorkoutItem, date: RowDate): String {
    val start = w.start.atZone(ZoneId.systemDefault())
    return listOfNotNull(
        when (date) {
            RowDate.NONE -> null
            RowDate.SHORT -> rowDay.format(start)
            RowDate.LONG -> rowDayMonth.format(start)
        },
        rowTime.format(start),
        "${Duration.between(w.start, w.end).toMinutes()} min",
    ).joinToString(" · ")
}

/** Riga di un allenamento: barretta del colore (palestra o altri sport), nome, quando, sforzo. */
@Composable
fun WorkoutRow(vm: MainViewModel, w: WorkoutItem, date: RowDate, onClick: () -> Unit) {
    val during = vm.injuriesDuring(w)
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(5.dp).height(36.dp).clip(RoundedCornerShape(3.dp)).background(sportColor(w)))
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(w.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(rowSubtitle(w, date), color = C.dim, fontSize = 12.sp)
                if (during.isNotEmpty()) DuringTag(during)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("%.1f".format(w.strain), color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("sforzo", color = C.dim, fontSize = 11.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}

@Composable
internal fun TopicFullScreen(title: String, color: Color, onDismiss: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SystemBarsFollowTheme()
        Column(Modifier.fillMaxSize().background(pageTint(color)).systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Chiudi", onDismiss)
                Text(title, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp, top = 4.dp),
                content = content,
            )
        }
    }
}

/** Tutti gli allenamenti di una categoria, raggruppati per mese. */
@Composable
fun WorkoutListScreen(vm: MainViewModel, filter: WorkoutFilter, onDismiss: () -> Unit) {
    var openId by remember { mutableStateOf<String?>(null) }
    val zone = ZoneId.systemDefault()
    val all = vm.calendarWorkouts()
    val shown = WorkoutHistory.filter(all, filter)
    val byMonth = shown.groupBy { WorkoutHistory.day(it, zone).withDayOfMonth(1) }
    TopicFullScreen(if (filter == WorkoutFilter.GYM) "Palestra" else "Altri sport", C.strain, onDismiss) {
        if (shown.isEmpty()) item { Text("Nessun allenamento di questo tipo.", color = C.dim, fontSize = 14.sp) }
        byMonth.forEach { (month, list) ->
            item(key = "m$month") { TopicHeader(monthYear.format(month).cap(), C.strain, hint = list.size.toString()) }
            items(list, key = { it.id }) { w -> WorkoutRow(vm, w, RowDate.SHORT) { openId = w.id } }
        }
    }
    all.firstOrNull { it.id == openId }?.let { w -> WorkoutDetailScreen(vm, w) { openId = null } }
}

/** Lo Storico: per settimana, mese o anno, con il calendario e i totali del periodo. */
@Composable
fun WorkoutHistoryScreen(vm: MainViewModel, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadWorkoutDays() }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    var filter by remember { mutableStateOf(WorkoutFilter.ALL) }
    var period by remember { mutableStateOf(WorkoutHistory.period(PeriodSpan.MONTH, today)) }
    // Il giorno scelto nel calendario: null = tutto il mese. All'apertura, l'ultimo giorno con un allenamento.
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    var wholeMonth by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm.historyRequest) {
        vm.historyRequest?.let { r ->
            filter = r.filter
            period = r.period
            picked = null
            wholeMonth = false
            vm.historyRequest = null
        }
    }

    val all = vm.calendarWorkouts()
    val shown = WorkoutHistory.filter(all, filter)
    val inside = WorkoutHistory.inPeriod(shown, period, zone)
    val total = WorkoutHistory.tally(inside)
    val comparison = WorkoutHistory.comparison(all, shown, period, today, zone)
    val first = all.minOfOrNull { WorkoutHistory.day(it, zone) }
    val previous = WorkoutHistory.shift(period, -1)
    val day = if (wholeMonth) null else picked?.takeIf { d -> d in period && inside.any { WorkoutHistory.day(it, zone) == d } }
        ?: inside.firstOrNull()?.let { WorkoutHistory.day(it, zone) }

    fun show(p: Period) {
        period = p
        picked = null
        wholeMonth = false
    }

    TopicFullScreen("Storico", C.strain, onDismiss) {
        item {
            PillSelector(
                listOf("Tutti", "Palestra", "Altri sport"), filter.ordinal,
                { filter = WorkoutFilter.entries[it]; picked = null; wholeMonth = false },
                color = C.text, onColor = C.bg, itemHeight = 40.dp,
            )
        }
        item {
            PillSelector(
                listOf("Settimana", "Mese", "Anno"), period.span.ordinal,
                { i ->
                    val span = PeriodSpan.entries[i]
                    if (span != period.span) show(WorkoutHistory.period(span, minOf(period.end, today)))
                },
                modifier = Modifier.padding(top = 10.dp), color = C.strain, onColor = onTopic(), itemHeight = 40.dp,
            )
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                ArrowButton("‹", "Periodo precedente", first != null && !previous.end.isBefore(first), C.strain) { show(previous) }
                Text(
                    WorkoutHistory.title(period), color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                ArrowButton("›", "Periodo successivo", period.end.isBefore(today), C.strain) { show(WorkoutHistory.shift(period, 1)) }
            }
        }
        item {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(total.count.toString(), color = C.text, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Black)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(if (total.count == 1) "allenamento" else "allenamenti", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (comparison != null) Text(comparison, color = topicText(C.strain), fontSize = 13.sp)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Figure(hours(total.minutes), "tempo totale", Modifier.weight(1f))
                if (filter == WorkoutFilter.ALL) {
                    Figure(total.gym.toString(), "palestra", Modifier.weight(1f))
                    Figure(total.other.toString(), "altri sport", Modifier.weight(1f))
                } else {
                    Figure(if (total.count == 0) "--" else "${total.minutes / total.count} min", "durata media", Modifier.weight(1f))
                    Figure(if (inside.isEmpty()) "--" else "%.1f".format(inside.map { it.strain }.average()), "sforzo medio", Modifier.weight(1f))
                }
            }
        }

        when (period.span) {
            PeriodSpan.MONTH -> {
                item {
                    MonthGrid(period, inside, day) { d ->
                        if (d == day) wholeMonth = true else { picked = d; wholeMonth = false }
                    }
                }
                item { SportLegend(filter) }
                if (inside.isNotEmpty()) item {
                    Text(
                        "Tocca un giorno per vedere solo quello.", color = C.dim, fontSize = 12.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                if (day != null) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { TopicHeader(dayTitle.format(day).cap(), C.strain) }
                            TextButton(onClick = { wholeMonth = true }) { Text("Tutto il mese", color = C.accent, fontSize = 13.sp) }
                        }
                    }
                    items(inside.filter { WorkoutHistory.day(it, zone) == day }.sortedBy { it.start }, key = { it.id }) { w ->
                        WorkoutRow(vm, w, RowDate.NONE) { openId = w.id }
                    }
                } else if (inside.isNotEmpty()) {
                    item { Box(Modifier.padding(top = 16.dp)) { TopicHeader("Tutto il mese", C.strain) } }
                    items(inside, key = { it.id }) { w -> WorkoutRow(vm, w, RowDate.SHORT) { openId = w.id } }
                }
                item {
                    Column(Modifier.padding(top = 20.dp)) {
                        TopicHeader("Allenamenti per settimana", C.strain)
                        val weeks = WorkoutHistory.weeks(shown, period, zone)
                        StackedBars(weeks, weeks.map { if (it.start == it.end) "${it.start.dayOfMonth}" else "${it.start.dayOfMonth}–${it.end.dayOfMonth}" }, "settimana")
                    }
                }
            }
            PeriodSpan.WEEK -> {
                item {
                    val days = WorkoutHistory.days(shown, period.start, period.end, zone)
                    StackedBars(days, days.map { weekDay.format(it.start) }, "giorno")
                }
                item { SportLegend(filter) }
                if (inside.isNotEmpty()) item { Box(Modifier.padding(top = 16.dp)) { TopicHeader("Tutta la settimana", C.strain) } }
                items(inside, key = { it.id }) { w -> WorkoutRow(vm, w, RowDate.LONG) { openId = w.id } }
            }
            PeriodSpan.YEAR -> {
                val months = WorkoutHistory.months(shown, period, zone)
                item {
                    TopicHeader("Allenamenti per mese", C.strain)
                    StackedBars(months, months.map { monthLong.format(it.start).take(1).uppercase() }, "mese")
                }
                item { SportLegend(filter) }
                val busy = months.filter { it.tally.count > 0 }.reversed()
                if (busy.isNotEmpty()) item { Box(Modifier.padding(top = 16.dp)) { TopicHeader("Mese per mese", C.strain) } }
                items(busy, key = { it.start.toString() }) { m ->
                    MonthLine(m) { show(WorkoutHistory.period(PeriodSpan.MONTH, m.start)) }
                }
            }
        }
        if (inside.isEmpty()) item {
            Text("Nessun allenamento in questo periodo.", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
    all.firstOrNull { it.id == openId }?.let { w -> WorkoutDetailScreen(vm, w) { openId = null } }
}

private fun hours(minutes: Int): String = if (minutes >= 100 * 60) "${minutes / 60}h" else fmtMin(minutes)

@Composable
internal fun ArrowButton(glyph: String, label: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(topicFill(color))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = if (enabled) C.text else C.dim.copy(alpha = 0.4f), fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = C.dim, fontSize = 12.sp)
    }
}

@Composable
private fun SportLegend(filter: WorkoutFilter) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
        if (filter != WorkoutFilter.OTHER) LegendDot(C.strain, "Palestra")
        if (filter != WorkoutFilter.GYM) LegendDot(otherSportColor(), "Altri sport")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, color = C.dim, fontSize = 12.sp)
    }
}

/** Griglia del mese da lunedì: ogni giorno prende il colore di quello che hai fatto, diviso se sono stati entrambi. */
@Composable
private fun MonthGrid(month: Period, workouts: List<WorkoutItem>, selected: LocalDate?, onPick: (LocalDate) -> Unit) {
    val zone = ZoneId.systemDefault()
    val byDay = workouts.groupBy { WorkoutHistory.day(it, zone) }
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
                    if (d == null) Spacer(Modifier.weight(1f)) else DayCell(d, byDay[d].orEmpty(), d == selected, Modifier.weight(1f)) { onPick(d) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, list: List<WorkoutItem>, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val gym = list.any(WorkoutHistory::isGym)
    val other = list.any { !WorkoutHistory.isGym(it) }
    val orange = C.strain
    val blue = otherSportColor()
    val fill = when {
        gym && other -> Brush.linearGradient(0f to orange, 0.5f to orange, 0.5f to blue, 1f to blue)
        gym -> Brush.linearGradient(listOf(orange, orange))
        other -> Brush.linearGradient(listOf(blue, blue))
        else -> Brush.linearGradient(listOf(topicFill(orange), topicFill(orange)))
    }
    val spoken = "${d.dayOfMonth}: " + when {
        list.isEmpty() -> "nessun allenamento"
        gym && other -> "palestra e altro sport"
        gym -> "palestra"
        else -> "altro sport"
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(fill)
            .then(if (selected) Modifier.border(3.dp, C.text, shape) else Modifier)
            .clickable(enabled = list.isNotEmpty(), onClick = onClick)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            d.dayOfMonth.toString(),
            color = if (list.isEmpty()) C.dim else onTopic(),
            fontSize = 13.sp, fontWeight = if (list.isEmpty()) FontWeight.Normal else FontWeight.Bold,
        )
    }
}

/** Barre con palestra sotto e altri sport sopra, il numero in cima e l'etichetta in basso. */
@Composable
private fun StackedBars(buckets: List<Bucket>, labels: List<String>, unit: String) {
    val max = buckets.maxOfOrNull { it.tally.count }?.coerceAtLeast(1) ?: 1
    val tight = buckets.size > 7
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain))
            .padding(horizontal = if (tight) 8.dp else 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        buckets.forEachIndexed { i, b ->
            val t: Tally = b.tally
            val spoken = "$unit ${labels[i]}: ${t.count} allenamenti, ${t.gym} in palestra, ${t.other} di altri sport"
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (t.count > 0) Text(t.count.toString(), color = C.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                val bar = Modifier.fillMaxWidth(if (tight) 0.85f else 0.75f)
                if (t.count == 0) {
                    Box(bar.height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.dim.copy(alpha = 0.2f)))
                } else {
                    Column(bar.clip(RoundedCornerShape(7.dp))) {
                        if (t.other > 0) Box(Modifier.fillMaxWidth().height((120f * t.other / max).dp).background(otherSportColor()))
                        if (t.gym > 0) Box(Modifier.fillMaxWidth().height((120f * t.gym / max).dp).background(C.strain))
                    }
                }
                Text(labels[i], color = C.dim, fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun MonthLine(m: Bucket, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(monthLong.format(m.start).cap(), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "${m.tally.count} " + (if (m.tally.count == 1) "allenamento" else "allenamenti") + " · ${fmtMin(m.tally.minutes)}",
                color = C.dim, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
            Text("›", color = C.dim, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}
