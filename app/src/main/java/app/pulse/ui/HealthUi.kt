package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.BodySide
import app.pulse.data.DurationSource
import app.pulse.data.HealthIssue
import app.pulse.data.HealthRules
import app.pulse.data.Hevy
import app.pulse.data.IssueStatus
import app.pulse.data.IssueType
import app.pulse.data.PainLog
import app.pulse.data.PainTrend

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
private val dayMonthFmt = DateTimeFormatter.ofPattern("d MMMM", Locale.ITALIAN)
private val shortMonthFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
private val shortDayFmt = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)
private fun dateText(iso: String) = runCatching { LocalDate.parse(iso).format(dateFmt) }.getOrDefault(iso)
private fun typeName(t: String) = when (t) { IssueType.INJURY -> "Infortunio"; IssueType.ILLNESS -> "Malessere"; else -> "Altro" }
private fun sideName(s: String) = when (s) { BodySide.LEFT -> "Sinistro"; BodySide.RIGHT -> "Destro"; else -> "Bilaterale" }
private fun severityColor(i: HealthIssue) = if (i.status == IssueStatus.CLOSED) C.dim else if (i.severity >= 4) C.bad else C.warn

/** Colore di ogni scheda di Salute: sonno, malanni, recupero. */
fun healthColor(section: Int): Color = when (section) {
    0 -> C.sleep
    1 -> C.illness
    else -> C.recovery
}

/** Scheda Salute: selettore Sonno | Malanni | Recupero. */
@Composable
fun HealthScreen(vm: MainViewModel, onRequest: () -> Unit, onOpenDetail: (TrendMetric) -> Unit) {
    LaunchedEffect(vm.healthRequest) { vm.healthRequest?.let { vm.healthSection = it; vm.healthRequest = null } }
    val section = vm.healthSection
    Column(Modifier.fillMaxSize()) {
        PillSelector(
            listOf("Sonno", "Malanni", "Recupero"), section, { vm.healthSection = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = healthColor(section), onColor = onTopic(), itemHeight = 40.dp,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                0 -> SleepScreen(vm, onRequest, onOpenDetail)
                1 -> IssuesSection(vm)
                else -> RecoverySection(vm)
            }
        }
    }
}

/** I malanni: quelli in corso in grande, poi i conclusi. */
@Composable
fun IssuesSection(vm: MainViewModel) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<HealthIssue?>(null) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var painId by remember { mutableStateOf<Long?>(null) }
    var healingId by remember { mutableStateOf<Long?>(null) }
    val today = LocalDate.now()
    val open = vm.healthIssues.filter { it.status != IssueStatus.CLOSED }
    val closed = vm.healthIssues.filter { it.status == IssueStatus.CLOSED }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.healthIssues.isEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.illness)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nessun malanno registrato", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Registra un infortunio o un malessere con la zona, la gravità e per quanto tempo pensi di dover recuperare. Puoi anche chiedere al Coach di aggiungerlo, modificarlo o chiuderlo.",
                        color = C.dim, fontSize = 14.sp,
                    )
                }
            }
            if (open.isNotEmpty()) TopicHeader("In corso", C.illness)
            open.forEach { i -> key(i.id) { OpenIssueCard(vm, i, today, onOpen = { openId = i.id }, onPain = { painId = i.id }, onHealed = { healingId = i.id }) } }
            DashedButton("Nuovo malanno", C.illness) { adding = true }
        }
        if (closed.isNotEmpty()) {
            Column {
                TopicHeader("Conclusi", C.illness)
                closed.forEach { i -> ClosedIssueRow(i, today) { openId = i.id } }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(topicFill(C.illness)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Il coach può vedere i malanni", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                PulseSwitch(checked = vm.coachSeesHealth, onCheckedChange = { vm.changeCoachSeesHealth(it) })
            }
            Text(
                "Se è attivo il coach conosce malanni, zone e diario del dolore per consigliarti meglio. Se lo spegni non li vede e non ne tiene conto. Le chiavi e gli altri dati non cambiano.",
                color = C.dim, fontSize = 13.sp,
            )
        }
        Box(Modifier.height(24.dp))
    }
    if (adding) IssueFormSheet(vm, null) { adding = false }
    editing?.let { e -> IssueFormSheet(vm, e) { editing = null } }
    openId?.let { id ->
        vm.healthIssues.firstOrNull { it.id == id }?.let { IssueDetailSheet(vm, it, onEdit = { openId = null; editing = it }) { openId = null } }
    }
    painId?.let { id ->
        vm.healthIssues.firstOrNull { it.id == id }?.let { PainSheet(vm, it) { painId = null } }
    }
    healingId?.let { id ->
        vm.healthIssues.firstOrNull { it.id == id }?.let { i ->
            val start = runCatching { LocalDate.parse(i.startDate) }.getOrDefault(today)
            HealedDialog(start, { vm.closeIssue(i.id, it) }) { healingId = null }
        }
    }
}

/** Un malanno in corso: a che punto è, quanto è grave, come va il dolore e le due azioni più usate. */
@Composable
private fun OpenIssueCard(vm: MainViewModel, i: HealthIssue, today: LocalDate, onOpen: () -> Unit, onPain: () -> Unit, onHealed: () -> Unit) {
    val due = HealthRules.isDue(i, today)
    val flow = remember(i.id) { vm.painLogs(i.id) }
    val logs by flow.collectAsState(initial = emptyList())
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.illness)).clickable(onClick = onOpen).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(i.title, color = C.text, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black)
                Text(
                    (listOf(typeName(i.type)) + i.zoneList().map { Hevy.muscleName(it) }).joinToString(" · "),
                    color = C.dim, fontSize = 13.sp,
                )
            }
            Text("Dettagli ›", color = C.dim, fontSize = 13.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (due) "Periodo previsto finito" else "Giorno ${HealthRules.dayNumber(i, today)} di ${i.plannedDays}",
                color = if (due) C.warn else C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            AnimatedBar(HealthRules.dayNumber(i, today).toFloat() / i.plannedDays.coerceAtLeast(1), C.illness, "open-${i.id}", height = 10.dp)
            Text(
                "Fine prevista " + runCatching { LocalDate.parse(i.expectedEnd()).format(dayMonthFmt) }.getOrDefault(i.expectedEnd()) +
                    if (due) ": tocca per prolungare o segnare la guarigione" else "",
                color = C.dim, fontSize = 12.sp,
            )
        }
        i.coachEstimateDays?.takeIf { it != i.plannedDays }?.let { Text("Il coach stima $it giorni: tocca per decidere.", color = C.warn, fontSize = 13.sp) }
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Gravità ${i.severity} su 5" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Gravità", color = C.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            repeat(5) { n -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (n < i.severity) C.illness else C.dim.copy(alpha = 0.22f))) }
        }
        val trend = PainTrend.recent(logs)
        if (trend.isEmpty()) {
            Text("Nessuna voce nel diario del dolore.", color = C.dim, fontSize = 13.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Dolore nelle ultime annotazioni (da 1 a 5)", color = C.dim, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    trend.forEach { (day, pain) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("$pain", color = C.text, fontSize = 12.sp)
                            Box(Modifier.width(22.dp).height((pain.coerceIn(1, 5) * 11).dp).clip(RoundedCornerShape(6.dp)).background(C.illness))
                            Text(day.format(shortDayFmt), color = C.dim, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        // Con il testo grande "Segna il dolore" va su due righe: i due tasti restano alti uguali.
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPain, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("Segna il dolore", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
            OutlinedButton(onClick = onHealed, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) { Text("Guarito", color = C.text) }
        }
    }
}

/** Voce veloce nel diario del dolore, direttamente dalla scheda del malanno. */
@Composable
private fun PainSheet(vm: MainViewModel, i: HealthIssue, onDismiss: () -> Unit) {
    var pain by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    DetailSheet(onDismiss) {
        Text("Dolore di oggi", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(i.title, color = C.dim, fontSize = 13.sp)
        Text("Com'è oggi? (1 poco, 5 molto)", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        RatingButtons(pain) { pain = it }
        GlassField(note, { note = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Nota (facoltativa)") })
        Button(
            onClick = { pain?.let { if (vm.logPain(i.id, it, note)) onDismiss() } },
            enabled = pain != null,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Aggiungi", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ClosedIssueRow(i: HealthIssue, today: LocalDate, onClick: () -> Unit) {
    val end = i.closedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val days = end?.let { e -> runCatching { ChronoUnit.DAYS.between(LocalDate.parse(i.startDate), e).toInt() + 1 }.getOrNull() }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(10.dp).border(2.dp, C.dim, CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(i.title, color = C.text, fontSize = 15.sp)
                Text(typeName(i.type) + (days?.let { if (it == 1) " · 1 giorno" else " · $it giorni" } ?: ""), color = C.dim, fontSize = 12.sp)
            }
            Text(end?.let { it.format(if (it.year == today.year) shortMonthFmt else dateFmt) } ?: "?", color = C.dim, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, first: LocalDate? = null, onDismiss: () -> Unit) {
    val firstDay = first?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
    val lastDay = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val st = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in firstDay..lastDay
            override fun isSelectableYear(year: Int) = year <= LocalDate.now().year && (first == null || year >= first.year)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onDismiss() }) { Text("Conferma") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    ) { DatePicker(st) }
}

/** «Quando sei guarito?»: oggi, ieri o un altro giorno passato, mai prima dell'inizio. */
@Composable
private fun HealedDialog(start: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    var other by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    if (other) {
        DateDialog(today, onPick, start, onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quando sei guarito?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onPick(today); onDismiss() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Oggi", color = C.text) }
                if (!today.minusDays(1).isBefore(start)) {
                    OutlinedButton(onClick = { onPick(today.minusDays(1)); onDismiss() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Ieri", color = C.text) }
                }
                OutlinedButton(onClick = { other = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Un altro giorno", color = C.text) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

/** Nuovo malanno o modifica di uno esistente. */
@Composable
private fun IssueFormSheet(vm: MainViewModel, original: HealthIssue?, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(original?.type ?: IssueType.INJURY) }
    var title by remember { mutableStateOf(original?.title.orEmpty()) }
    var zones by remember { mutableStateOf(original?.zoneList().orEmpty().toSet()) }
    var side by remember { mutableStateOf(original?.side ?: BodySide.BOTH) }
    var severity by remember { mutableStateOf(original?.severity ?: 3) }
    var start by remember { mutableStateOf(original?.startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()) }
    var days by remember { mutableStateOf((original?.plannedDays ?: 7).toString()) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    DetailSheet(onDismiss) {
        Text(if (original == null) "Nuovo malanno" else "Modifica malanno", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Tipo", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        PillSelector(IssueType.all.map(::typeName), IssueType.all.indexOf(type).coerceAtLeast(0), { type = IssueType.all[it] })
        GlassField(title, { title = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Nome (es. Ginocchio destro, Influenza)") }, singleLine = true)
        Text("Zona del corpo", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        ZonePicker(zones, { z -> zones = if (z in zones) zones - z else zones + z })
        if (type == IssueType.INJURY) {
            Text("Lato", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            PillSelector(BodySide.all.map(::sideName), BodySide.all.indexOf(side).coerceAtLeast(0), { side = BodySide.all[it] })
        }
        Text("Gravità (1 lieve, 5 forte)", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        RatingButtons(severity) { severity = it }
        Text("Inizio", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(start.format(dateFmt), color = C.text) }
        GlassField(
            days, { days = it.filter { c -> c.isDigit() }.take(3) }, Modifier.fillMaxWidth().padding(top = 10.dp),
            label = { Text("Giorni di recupero previsti") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        GlassField(notes, { notes = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Note (facoltative)") })
        SheetNote("La durata la decidi tu. Pulse non fa diagnosi: serve a ricordarti cosa proteggere mentre recuperi.")
        Button(
            onClick = {
                val d = days.toIntOrNull() ?: 0
                val ok = if (original == null) vm.addIssue(type, title, zones.toList(), side, severity, start, d, notes)
                else vm.updateIssue(original.copy(type = type, title = title.trim(), zones = zones.joinToString(","), side = side, severity = severity, startDate = start.toString(), plannedDays = d, notes = notes.trim()))
                if (ok) onDismiss()
            },
            enabled = title.isNotBlank() && (days.toIntOrNull() ?: 0) in 1..365,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
    }
    if (pickDate) DateDialog(start, { start = it }) { pickDate = false }
}

/** Dettaglio: stato, durata, guarigione/ricaduta e diario del dolore. */
@Composable
private fun IssueDetailSheet(vm: MainViewModel, i: HealthIssue, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    val closed = i.status == IssueStatus.CLOSED
    val due = !closed && HealthRules.isDue(i, today)
    val logs by vm.painLogs(i.id).collectAsState(initial = emptyList())
    var editingLog by remember { mutableStateOf<PainLog?>(null) }
    var pain by remember { mutableStateOf(3) }
    var note by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var healing by remember { mutableStateOf(false) }
    DetailSheet(onDismiss) {
        SheetHeader(
            typeName(i.type), i.title, severityColor(i),
            if (closed) "Concluso il ${i.closedDate?.let(::dateText) ?: "?"}" else if (due) "Periodo previsto finito" else "Giorno ${HealthRules.dayNumber(i, today)} di ${i.plannedDays}",
        )
        if (!closed) AnimatedBar(HealthRules.dayNumber(i, today).toFloat() / i.plannedDays.coerceAtLeast(1), severityColor(i), "issue-${i.id}", Modifier.padding(top = 10.dp))
        if (due) {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Il periodo previsto è finito. Come va?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Button(
                    onClick = { healing = true }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                ) { Text("Sono guarito", fontWeight = FontWeight.Bold) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.extendIssue(i.id, 3) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("Altri 3 giorni", color = C.text) }
                    OutlinedButton(onClick = { vm.extendIssue(i.id, 7) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("Altri 7 giorni", color = C.text) }
                }
            }
        }
        i.coachEstimateDays?.takeIf { !closed && it != i.plannedDays }?.let { est ->
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Il coach stima $est giorni, tu ne hai scelti ${i.plannedDays}. Decidi tu quale tenere.", color = C.text, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.useEstimate(i.id) }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                    ) { Text("Usa la stima", fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { vm.discardEstimate(i.id) }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) { Text("Tieni la mia", color = C.text) }
                }
            }
        }
        if (!closed && vm.coachSeesHealth) {
            OutlinedButton(onClick = { onDismiss(); vm.askCoachAboutIssue(i) }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(46.dp), shape = RoundedCornerShape(14.dp)) { Text("Chiedi una stima al coach", color = C.text) }
        }
        Column(Modifier.padding(top = 14.dp)) {
            DataList {
                DataRow("Gravità", "${i.severity}/5")
                RowDivider()
                DataRow("Zone", i.zoneList().joinToString(", ") { Hevy.muscleName(it) }.ifBlank { "Non indicate" })
                if (i.type == IssueType.INJURY) { RowDivider(); DataRow("Lato", sideName(i.side)) }
                RowDivider()
                DataRow("Inizio", dateText(i.startDate))
                RowDivider()
                if (closed) {
                    DataRow("Guarito il", i.closedDate?.let(::dateText) ?: "?", "Tocca per correggere", onClick = { healing = true })
                    RowDivider()
                }
                DataRow("Fine prevista", dateText(i.expectedEnd()), if (closed) null else if (due) "scaduta" else "tra ${HealthRules.daysLeft(i, today)} giorni", if (due) C.warn else C.dim)
                RowDivider()
                DataRow(if (i.durationSource == DurationSource.COACH) "Durata (stima del coach)" else "Durata scelta da te", "${i.plannedDays} giorni")
                i.coachEstimateDays?.takeIf { it != i.plannedDays }?.let { RowDivider(); DataRow("Stima del coach", "$it giorni") }
                if (i.reopenedCount > 0) { RowDivider(); DataRow("Ricadute", "${i.reopenedCount}") }
                if (i.notes.isNotBlank()) { RowDivider(); DataRow("Note", i.notes) }
            }
        }
        // Diario del dolore
        Text("Diario del dolore", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (editingLog == null) "Com'è oggi? (1 poco, 5 molto)" else "Correggi la voce del ${dateText(editingLog!!.date)}", color = C.dim, fontSize = 12.sp)
            RatingButtons(pain) { pain = it }
            GlassField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Nota (facoltativa)") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val e = editingLog
                        if (e == null) vm.logPain(i.id, pain, note) else vm.editPain(e, pain, note)
                        editingLog = null; note = ""
                    },
                    modifier = Modifier.weight(1f).height(44.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                ) { Text(if (editingLog == null) "Aggiungi" else "Salva", fontWeight = FontWeight.Bold) }
                if (editingLog != null) {
                    OutlinedButton(onClick = { vm.deletePain(editingLog!!.id); editingLog = null; note = "" }, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(44.dp)) { Text("Elimina", color = C.bad) }
                    TextButton(onClick = { editingLog = null; note = "" }) { Text("Annulla") }
                }
            }
        }
        if (logs.isEmpty()) Text("Ancora nessuna voce.", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        else Column(Modifier.padding(top = 8.dp)) {
            DataList {
                logs.take(30).forEachIndexed { n, l ->
                    if (n > 0) RowDivider()
                    DataRow(dateText(l.date), "${l.pain}/5", l.note.ifBlank { null }, onClick = { editingLog = l; pain = l.pain; note = l.note })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) { Text("Modifica", color = C.text) }
            if (closed) OutlinedButton(onClick = { vm.reopenIssue(i.id, 7) }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) { Text("Ricaduta", color = C.text) }
            else OutlinedButton(onClick = { healing = true }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) { Text("Guarito", color = C.text) }
        }
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Elimina il malanno", color = C.bad) }
        if (closed) SheetNote("\"Ricaduta\" lo riapre per 7 giorni da oggi: puoi cambiare la durata da Modifica.")
    }
    if (healing) {
        val start = runCatching { LocalDate.parse(i.startDate) }.getOrDefault(today)
        HealedDialog(start, { vm.closeIssue(i.id, it) }) { healing = false }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Eliminare ${i.title}?") },
        text = { Text("Vengono eliminati anche tutte le voci del diario del dolore.") },
        confirmButton = { TextButton(onClick = { vm.deleteIssue(i.id); confirmDelete = false; onDismiss() }) { Text("Elimina", color = C.bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
    )
}

/** Etichetta "Durante: <infortunio>" per gli allenamenti fatti con un infortunio in corso. */
@Composable
fun DuringTag(issues: List<HealthIssue>) {
    if (issues.isEmpty()) return
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(C.warn.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(C.warn))
        Text("Durante: " + issues.joinToString(", ") { it.title }, color = C.text, fontSize = 12.sp)
    }
}
