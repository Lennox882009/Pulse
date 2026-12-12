package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.CalendarStats
import app.pulse.data.DateSpan
import app.pulse.data.WorkoutItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALIAN)
private val dayTitleFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val shortFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

private fun mins(w: WorkoutItem) = java.time.Duration.between(w.start, w.end).toMinutes().toInt()
private fun hoursText(min: Int) = if (min < 60) "$min min" else "${min / 60} h" + (if (min % 60 != 0) " ${min % 60} min" else "")
private fun spanText(s: DateSpan) = if (s.from == s.to) shortFmt.format(s.from) else "${shortFmt.format(s.from)} – ${shortFmt.format(s.to)}"

/** Pagina Calendario: mese con gli allenamenti, elenco del giorno e conteggi per tipo. */
@Composable
fun CalendarPageScreen(vm: MainViewModel) {
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf<LocalDate?>(today) }
    LaunchedEffect(Unit) { vm.loadWorkoutDays() }
    LaunchedEffect(vm.calendarRequest) {
        vm.calendarRequest?.let { r ->
            runCatching { LocalDate.parse(r) }.getOrNull()?.let { month = YearMonth.from(it); selected = it }
                ?: runCatching { YearMonth.parse(r) }.getOrNull()?.let { month = it; selected = null }
            vm.calendarRequest = null
        }
    }
    val workouts = vm.calendarWorkouts()
    val planned by produceState(emptyList<app.pulse.data.CalendarEvent>(), month, vm.settingsRev, vm.calendarStatus) {
        value = vm.plannedWorkouts(month.atDay(1).minusDays(7), month.atEndOfMonth().plusDays(7))
    }
    // Il pianificato conta solo da ora in poi: il passato è già negli allenamenti registrati.
    val future = planned.filter { it.endMillis > System.currentTimeMillis() }
    val days = CalendarStats.byDay(workouts, future)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MonthCard(vm, month, selected, days, today, { month = it }) { selected = it } }
        item { DayCard(vm, selected, days[selected]) }
        item { KindCounts(vm, workouts, month, selected ?: today) }
    }
}

@Composable
private fun MonthCard(
    vm: MainViewModel, month: YearMonth, selected: LocalDate?, days: Map<LocalDate, app.pulse.data.DayInfo>, today: LocalDate,
    onMonth: (YearMonth) -> Unit, onSelect: (LocalDate) -> Unit,
) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMonth(month.minusMonths(1)) }) { Text("‹", color = C.accent, fontSize = 22.sp) }
            Text(
                month.format(monthFmt).replaceFirstChar { it.uppercase() }, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clickable { onMonth(YearMonth.from(today)) },
            )
            TextButton(onClick = { onMonth(month.plusMonths(1)) }) { Text("›", color = C.accent, fontSize = 22.sp) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "G", "V", "S", "D").forEach { Text(it, color = C.dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val cells = lead + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val idx = r * 7 + c - lead
                    if (idx < 0 || idx >= month.lengthOfMonth()) Box(Modifier.weight(1f).height(54.dp))
                    else {
                        val d = month.atDay(idx + 1)
                        DayCell(vm, d, days[d], d == selected, d == today, Modifier.weight(1f)) { onSelect(d) }
                    }
                }
            }
        }
        Text(
            "Il colore del giorno segue lo sforzo; i pallini sono i tipi (pieno = fatto, vuoto = pianificato nel calendario).",
            color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun DayCell(vm: MainViewModel, d: LocalDate, info: app.pulse.data.DayInfo?, selected: Boolean, isToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val strain = info?.strain ?: 0.0
    val bg = if (strain > 0) C.strain.copy(alpha = 0.14f + 0.5f * (strain / 21.0).toFloat().coerceIn(0f, 1f)) else C.dim.copy(alpha = 0.06f)
    Box(
        modifier.height(54.dp).padding(2.dp).clip(RoundedCornerShape(10.dp)).background(bg)
            .then(if (selected) Modifier.border(2.dp, C.accent, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 5.dp)) {
            Text(d.dayOfMonth.toString(), color = if (isToday) C.accent else C.text, fontSize = 14.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 4.dp)) {
                val done = info?.workouts.orEmpty().map { vm.kindOf(it) }.distinct().take(3)
                done.forEach { k -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (k != null) kindColor(k) else C.text.copy(alpha = 0.5f))) }
                if (done.size < 3) info?.planned.orEmpty().take(3 - done.size).forEach { _ ->
                    Box(Modifier.size(7.dp).border(1.5.dp, C.text.copy(alpha = 0.7f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun DayCard(vm: MainViewModel, day: LocalDate?, info: app.pulse.data.DayInfo?) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (day == null) {
            Text("Tocca un giorno per vedere gli allenamenti.", color = C.dim, fontSize = 14.sp)
            return@Column
        }
        Text(day.format(dayTitleFmt).replaceFirstChar { it.uppercase() }, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (info == null || (info.workouts.isEmpty() && info.planned.isEmpty())) {
            Text("Nessun allenamento in questo giorno.", color = C.dim, fontSize = 14.sp)
            return@Column
        }
        info.workouts.forEach { w ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.dim.copy(alpha = 0.08f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(w.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("%.1f".format(w.strain), color = C.strain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                vm.kindOf(w)?.let { KindTag(it) }
                DuringTag(vm.injuriesDuring(w))
                Text(timeFmt.format(w.start) + " – " + timeFmt.format(w.end) + " · " + hoursText(mins(w)), color = C.dim, fontSize = 13.sp)
                Text(
                    listOfNotNull(w.avgHr?.let { "FC media $it bpm" }, w.maxHr?.let { "max $it" }, w.kcal?.let { "$it kcal" }, w.distanceM?.let { app.pulse.data.WorkoutStats.distanceText(it) }).joinToString(" · ").ifBlank { "Nessun dato cardio per questa sessione" },
                    color = C.dim, fontSize = 12.sp,
                )
            }
        }
        info.planned.forEach { e ->
            val s = Instant.ofEpochMilli(e.startMillis); val en = Instant.ofEpochMilli(e.endMillis)
            val guess = vm.kindOf(WorkoutItem(e.title, s, en, null, null, 0.0, null, id = "plan-${e.id}"))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, C.dim.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Pianificato · ${e.title}", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                guess?.let { KindTag(it) }
                Text(timeFmt.format(s) + " – " + timeFmt.format(en), color = C.dim, fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(initial: DateSpan?, onDone: (DateSpan) -> Unit, onDismiss: () -> Unit) {
    fun ms(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val st = rememberDateRangePickerState(initialSelectedStartDateMillis = initial?.from?.let(::ms), initialSelectedEndDateMillis = initial?.to?.let(::ms))
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = st.selectedStartDateMillis != null && st.selectedEndDateMillis != null,
                onClick = {
                    val a = Instant.ofEpochMilli(st.selectedStartDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    val b = Instant.ofEpochMilli(st.selectedEndDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    onDone(DateSpan(a, b))
                },
            ) { Text("Conferma") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    ) { DateRangePicker(st, Modifier.height(500.dp)) }
}

private fun shortSpan(s: DateSpan): String {
    val f = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
    return when {
        s.from == s.to -> f.format(s.from)
        s.from.year == s.to.year && s.from.month == s.to.month -> "${s.from.dayOfMonth}–${f.format(s.to)}"
        s.from.year == s.to.year -> "${f.format(s.from)} – ${f.format(s.to)}"
        else -> "${shortFmt.format(s.from)} – ${shortFmt.format(s.to)}"
    }
}

@Composable
private fun PeriodChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (on) C.onAccent else C.text, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) C.accent else C.dim.copy(alpha = 0.16f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Una colonna della tabella: numero grande e ore sotto. */
@Composable
private fun CountCell(count: Int?, minutes: Int?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(count?.toString() ?: "–", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(minutes?.let { hoursText(it) } ?: "", color = C.dim, fontSize = 11.sp)
    }
}

/** Quanti allenamenti per tipo, in un periodo a scelta, con confronto con un altro periodo. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun KindCounts(vm: MainViewModel, workouts: List<WorkoutItem>, month: YearMonth, ref: LocalDate) {
    var period by remember { mutableStateOf(1) }
    var custom by remember { mutableStateOf<DateSpan?>(null) }
    var compare by remember { mutableStateOf(false) }
    var cmp by remember { mutableStateOf(0) } // 0 = periodo precedente, 1 = date a scelta
    var cmpCustom by remember { mutableStateOf<DateSpan?>(null) }
    var picking by remember { mutableStateOf(0) } // 1 = periodo, 2 = confronto
    val today = LocalDate.now()
    val span = when (period) {
        0 -> CalendarStats.week(ref)
        1 -> DateSpan(month.atDay(1), month.atEndOfMonth())
        2 -> CalendarStats.season(month.atDay(1))
        3 -> DateSpan(workouts.minOfOrNull { it.start.atZone(ZoneId.systemDefault()).toLocalDate() } ?: today, today)
        else -> custom ?: DateSpan(today.minusDays(29), today)
    }
    val other: DateSpan? = if (!compare) null else if (cmp == 0) CalendarStats.previous(span) else (cmpCustom ?: CalendarStats.previous(span))
    val cur = CalendarStats.counts(workouts, span, vm::kindOf)
    val old = other?.let { CalendarStats.counts(workouts, it, vm::kindOf) }
    val delta = old?.let { CalendarStats.delta(cur, it) }
    val keys = (cur.map { it.key } + (old?.map { it.key }.orEmpty())).distinct()
    val label = { k: String -> (cur + old.orEmpty()).first { it.key == k } }
    val ordered = keys.sortedWith(compareBy({ it.isEmpty() }, { -(cur.firstOrNull { c -> c.key == it }?.count ?: 0) }, { label(it).label }))

    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Allenamenti per tipo", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Periodo", color = C.dim, fontSize = 12.sp)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Settimana", "Mese", "Stagione", "Sempre").forEachIndexed { i, l -> PeriodChip(l, period == i) { period = i } }
                PeriodChip("Date…", period == 4) { period = 4; picking = 1 }
            }
            Text(spanText(span), color = C.text, fontSize = 14.sp, modifier = Modifier.clickable(enabled = period == 4) { picking = 1 })
            if (period == 4) Text("Tocca le date per cambiarle", color = C.dim, fontSize = 11.sp)
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Confronta con un altro periodo", color = C.text, fontSize = 14.sp)
                Text("Per vedere se ne fai più o meno di prima", color = C.dim, fontSize = 11.sp)
            }
            androidx.compose.material3.Switch(checked = compare, onCheckedChange = { compare = it })
        }
        if (compare && other != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodChip("Periodo prima", cmp == 0) { cmp = 0 }
                PeriodChip("Date…", cmp == 1) { cmp = 1; picking = 2 }
            }
            Text(spanText(other), color = C.text, fontSize = 14.sp, modifier = Modifier.clickable(enabled = cmp == 1) { picking = 2 })
            if (cmp == 0) Text("Stessa durata, subito prima del periodo scelto", color = C.dim, fontSize = 11.sp)
        }

        // Tabella
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("Tipo", color = C.dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            if (other == null) {
                Text("Quanti · ore", color = C.dim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
            } else {
                Column(Modifier.width(78.dp), horizontalAlignment = Alignment.End) {
                    Text("Periodo", color = C.dim, fontSize = 11.sp); Text(shortSpan(span), color = C.dim, fontSize = 10.sp, textAlign = TextAlign.End)
                }
                Column(Modifier.width(78.dp), horizontalAlignment = Alignment.End) {
                    Text("Confronto", color = C.dim, fontSize = 11.sp); Text(shortSpan(other), color = C.dim, fontSize = 10.sp, textAlign = TextAlign.End)
                }
                Text("Diff.", color = C.dim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
            }
        }
        androidx.compose.material3.HorizontalDivider(color = C.dim.copy(alpha = 0.25f))
        if (ordered.isEmpty()) {
            Text("Nessun allenamento in questo periodo.", color = C.dim, fontSize = 14.sp)
        } else {
            ordered.forEach { k ->
                val c = cur.firstOrNull { it.key == k }
                val o = old?.firstOrNull { it.key == k }
                val l = label(k)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(l.color?.let { androidx.compose.ui.graphics.Color(it) } ?: C.dim))
                        Text(l.label, color = C.text, fontSize = 15.sp)
                    }
                    if (other == null) {
                        CountCell(c?.count ?: 0, c?.minutes ?: 0, Modifier.width(88.dp))
                    } else {
                        CountCell(c?.count ?: 0, c?.minutes ?: 0, Modifier.width(78.dp))
                        CountCell(o?.count ?: 0, o?.minutes ?: 0, Modifier.width(78.dp))
                        val d = delta?.get(k) ?: 0
                        Text(
                            if (d > 0) "+$d" else if (d < 0) "$d" else "=", color = if (d > 0) C.recovery else if (d < 0) C.warn else C.dim,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(40.dp),
                        )
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider(color = C.dim.copy(alpha = 0.25f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Totale", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val tc = cur.sumOf { it.count }; val tm = cur.sumOf { it.minutes }
                if (other == null) CountCell(tc, tm, Modifier.width(88.dp))
                else {
                    val oc = old?.sumOf { it.count } ?: 0; val om = old?.sumOf { it.minutes } ?: 0
                    CountCell(tc, tm, Modifier.width(78.dp)); CountCell(oc, om, Modifier.width(78.dp))
                    val d = tc - oc
                    Text(if (d > 0) "+$d" else if (d < 0) "$d" else "=", color = if (d > 0) C.recovery else if (d < 0) C.warn else C.dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                }
            }
        }
        if (vm.workoutKinds.isEmpty()) Text("Per dividere gli allenamenti crea i tuoi tipi in Impostazioni → Collegamenti → Tipi di allenamento.", color = C.dim, fontSize = 12.sp)
    }
    if (picking == 1) RangeDialog(custom ?: span, { custom = it; picking = 0 }) { picking = 0 }
    if (picking == 2) RangeDialog(cmpCustom ?: CalendarStats.previous(span), { cmpCustom = it; picking = 0 }) { picking = 0 }
}
