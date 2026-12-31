package app.pulse.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.WorkoutFilter
import app.pulse.data.WorkoutHistory
import app.pulse.data.WorkoutItem
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ITALIAN).withZone(ZoneId.systemDefault())

private fun minutesOf(w: WorkoutItem) = Duration.between(w.start, w.end).toMinutes().toInt()

@Composable
fun WorkoutsScreen(vm: MainViewModel, onRequest: () -> Unit, onRequestWrite: () -> Unit = {}) {
    HealthGate(vm, onRequest) { m ->
        var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
        LaunchedEffect(vm.hiddenWorkoutCount(), m.workouts.size) { vm.loadWorkoutDays() }
        var history by remember { mutableStateOf(false) }
        LaunchedEffect(vm.historyRequest) { if (vm.historyRequest != null) history = true }
        if (history) WorkoutHistoryScreen(vm) { history = false }
        Column(Modifier.fillMaxSize()) {
            PillSelector(
                listOf("Allenamenti", "Muscoli"), section.coerceIn(0, 1), { section = it },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = C.strain, onColor = onTopic(), itemHeight = 40.dp,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (section == 1) MusclesTab(vm, m.workouts) else SessionsTab(vm, onRequestWrite) { history = true }
            }
        }
    }
}

/** La scheda Allenamenti: l'ultimo, il carico della settimana, gli elenchi per categoria e il mese. */
@Composable
private fun SessionsTab(vm: MainViewModel, onRequestWrite: () -> Unit, onHistory: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val zone = ZoneId.systemDefault()
    val all = vm.calendarWorkouts()
    var openId by remember { mutableStateOf<String?>(null) }
    var list by remember { mutableStateOf<WorkoutFilter?>(null) }
    var add by remember { mutableStateOf(false) }
    var loadOpen by remember { mutableStateOf(false) }
    val load = vm.trainingLoad()
    val dupes = vm.duplicateCandidates()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (vm.kindQuestions(all).isNotEmpty()) item { KindQuestionCards(vm, all) }
        items(dupes.size) { i -> DuplicateCard(vm, dupes[i].first, dupes[i].second) }
        val last = all.firstOrNull()
        if (last == null) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nessun allenamento", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Quelli di Health Connect e di Hevy compaiono qui. Puoi anche registrarne uno a mano.", color = C.dim, fontSize = 14.sp)
                }
            }
        } else {
            item { TopicHeader("Ultimo allenamento", C.strain) { openId = last.id } }
            item { LastWorkoutCard(vm, last) { openId = last.id } }
            if (load != null) {
                item { TopicHeader("Carico ultimi 7 giorni", C.strain) { loadOpen = true } }
                item { WeekLoadCard(vm, load, all, onHistory) }
            }
            item { TopicHeader("Allenamenti", C.strain) }
            listOf(WorkoutFilter.GYM to "Palestra", WorkoutFilter.OTHER to "Altri sport").forEach { (filter, name) ->
                val group = WorkoutHistory.filter(all, filter)
                item {
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (group.isNotEmpty()) androidx.compose.material3.TextButton(onClick = { list = filter }) {
                                Text("Tutti (${group.size})", color = C.accent, fontSize = 13.sp)
                            }
                        }
                        if (group.isEmpty()) Text(
                            if (filter == WorkoutFilter.GYM) "Nessuna seduta in palestra: collega Hevy nelle impostazioni e comparirà qui."
                            else "Nessun altro sport registrato.",
                            color = C.dim, fontSize = 13.sp,
                        )
                        group.take(3).forEach { w -> WorkoutRow(vm, w, RowDate.SHORT) { openId = w.id } }
                    }
                }
            }
        }
        item { DashedButton("Registra allenamento", C.strain) { add = true } }
        if (all.isNotEmpty()) item { MonthSection(vm, all, zone) }
        if (vm.hiddenWorkoutCount() > 0) item {
            androidx.compose.material3.TextButton(onClick = { vm.restoreHiddenWorkouts() }) {
                Text("Ripristina i ${vm.hiddenWorkoutCount()} allenamenti nascosti", color = C.accent, fontSize = 13.sp)
            }
        }
    }
    list?.let { f -> WorkoutListScreen(vm, f) { list = null } }
    if (add) AddWorkoutSheet(vm, onRequestWrite) { add = false }
    if (loadOpen && load != null) LoadSheet(vm, load) { loadOpen = false }
    all.firstOrNull { it.id == openId }?.let { w -> WorkoutDetailSheet(vm, w) { openId = null } }
}

private fun whenText(w: WorkoutItem): String {
    val zone = ZoneId.systemDefault()
    val day = w.start.atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now()
    return when (day) {
        today -> "Oggi alle ${endFmt.format(w.start)}"
        today.minusDays(1) -> "Ieri alle ${endFmt.format(w.start)}"
        else -> fmt.format(w.start)
    }
}

@Composable
private fun LastWorkoutCard(vm: MainViewModel, w: WorkoutItem, onClick: () -> Unit) {
    LaunchedEffect(w.id, w.end, vm.metrics) { vm.loadWorkoutHr(w) }
    val samples = vm.workoutHr[w.id]
    val points = remember(samples, w.start, w.end) { app.pulse.data.HrTrace.points(samples.orEmpty(), w.start, w.end) }
    val kind = vm.kindOf(w)?.label ?: "Palestra".takeIf { WorkoutHistory.isGym(w) }
    Column(
        Modifier.fillMaxWidth().pressScale(onClick).clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(w.title, color = C.text, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(whenText(w), "${minutesOf(w)} min", kind).joinToString(" · "), color = C.dim, fontSize = 13.sp)
        }
        if (points.size >= 5) HrArea(points, hrGap(w), C.strain, height = 72.dp)
        val sets = vm.hevyDetail(w.id)?.workingSets?.takeIf { it > 0 }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("%.1f".format(w.strain), "sforzo", Modifier.weight(1f))
            Stat(w.avgHr?.toString() ?: "--", "FC media", Modifier.weight(1f))
            Stat(w.maxHr?.toString() ?: "--", "FC massima", Modifier.weight(1f))
            when {
                sets != null -> Stat(sets.toString(), "serie", Modifier.weight(1f))
                w.distanceM != null -> Stat(app.pulse.data.WorkoutStats.distanceText(w.distanceM), "distanza", Modifier.weight(1f))
                else -> Stat(w.kcal?.toString() ?: "--", "kcal", Modifier.weight(1f))
            }
        }
        val during = vm.injuriesDuring(w)
        if (during.isNotEmpty()) DuringTag(during)
        app.pulse.data.MechanicalStrain.badge(w.strainSource, w.standardStrain, w.type == androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING)?.let {
            Text(it, color = C.warn, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = C.dim, fontSize = 12.sp)
    }
}

/** Il carico della settimana con lo sforzo di ogni giorno; da qui si apre lo storico. */
@Composable
private fun WeekLoadCard(vm: MainViewModel, l: app.pulse.data.LoadSummary, all: List<WorkoutItem>, onHistory: () -> Unit) {
    val today = java.time.LocalDate.now()
    val days = WorkoutHistory.lastSevenStrain(all, today, ZoneId.systemDefault())
    val max = days.maxOf { it.second }.coerceAtLeast(1.0)
    val color = if (l.warning) C.warn else C.strain
    val versus = l.ratio?.let {
        val pct = Math.round((it - 1) * 100).toInt()
        when {
            pct > 0 -> "$pct\u00A0% in più della tua media"
            pct < 0 -> "${-pct}\u00A0% in meno della tua media"
            else -> "In linea con la tua media"
        }
    } ?: "Nessuna settimana precedente con cui confrontare"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("%.0f".format(l.current.load), color = if (l.warning) C.warn else C.text, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Black)
            Column(Modifier.padding(start = 14.dp)) {
                val n = l.current.sessions
                Text("sforzo totale, $n " + if (n == 1) "allenamento" else "allenamenti", color = C.dim, fontSize = 13.sp)
                Text(versus, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (l.warning) Text("Stai aumentando il carico più in fretta del consueto: occhio al recupero.", color = C.warn, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
            days.forEach { (d, v) ->
                val name = weekName.format(d)
                val spoken = "$name: " + if (v > 0) "sforzo ${"%.1f".format(v)}" else "nessun allenamento"
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = spoken },
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (v > 0) Text("%.1f".format(v), color = C.dim, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    Box(
                        Modifier.fillMaxWidth(0.6f).height(if (v > 0) (60.0 * v / max).coerceAtLeast(8.0).dp else 6.dp)
                            .clip(RoundedCornerShape(if (v > 0) 7.dp else 3.dp))
                            .background(if (v > 0) color else C.dim.copy(alpha = 0.2f)),
                    )
                    Text(name, color = if (d == today) C.text else C.dim, fontSize = 12.sp, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        androidx.compose.material3.OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
            Text("Apri lo storico", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private val weekName = DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN)

/** Dettaglio di un allenamento: sforzo, dati, tipo, voto. Usato da Sport e dalla sezione Corpo. */
@Composable
fun WorkoutDetailSheet(vm: MainViewModel, w: WorkoutItem, onDismiss: () -> Unit) {
    DetailSheet(onDismiss) {
        SheetHeader(
            w.title, "%.1f".format(w.strain), C.strain,
            "sforzo su 21 · ${fmt.format(w.start)}" +
                if (kotlin.math.abs(w.standardStrain - w.strain) >= 0.05) " · standard ${"%.1f".format(w.standardStrain)}" else "",
        )
        app.pulse.data.MechanicalStrain.badge(w.strainSource, w.standardStrain, w.type == androidx.health.connect.client.records.ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING)?.let {
            Text(it, color = C.dim, fontSize = 12.sp)
        }
        AnimatedBar((w.strain / 21.0).toFloat(), C.strain, "workout-${w.id}", height = 8.dp)
        WorkoutHrChart(vm, w)
        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        DataList {
            DataRow("Durata", fmtMin(minutesOf(w)))
            RowDivider()
            DataRow("FC media", w.avgHr?.let { "$it bpm" } ?: "--")
            RowDivider()
            DataRow("FC massima", w.maxHr?.let { "$it bpm" } ?: "--")
            RowDivider()
            DataRow("Calorie", w.kcal?.let { "$it kcal" } ?: "--")
        }
        if (w.id.startsWith("hevy-")) HevyWorkoutDetail(vm, w)
        KindPicker(vm, w)
        WorkoutExtras(vm, w)
        if (vm.isOwnWorkout(w)) OwnWorkoutTools(vm, w) { onDismiss() }
        var note by remember(w.id) { mutableStateOf(vm.workoutRating(w.id)?.note.orEmpty()) }
        val given = vm.workoutRating(w.id)
        Text("Com'è andata?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        RatingButtons(given?.rating) { vm.rateWorkout(w, it, note) }
        if (vm.sickDays.contains(w.end.toEpochMilli(), java.time.ZoneId.systemDefault())) {
            Text("Giorni di malessere: il voto resta salvato ma non entra nella calibrazione.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Text(EFFORT_LEGEND, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Text(
            if (given != null) "Fatica: ${effortWord(given.rating)}. Il voto aiuta Pulse a tararsi su di te."
            else "Facoltativo: serve a calibrare lo sforzo su di te.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
        )
        if (given != null) {
            GlassField(note, { note = it }, Modifier.padding(top = 8.dp), label = { Text("Nota (facoltativa)") }, singleLine = true)
            androidx.compose.foundation.layout.Row {
                androidx.compose.material3.TextButton(onClick = { vm.rateWorkout(w, given.rating, note) }) { Text("Salva nota", color = C.accent) }
                androidx.compose.material3.TextButton(onClick = { vm.removeWorkoutRating(w.id) }) { Text("Togli voto", color = C.dim) }
            }
        }
        SheetNote("Lo sforzo della sessione somma il tempo passato nelle zone cardio, pesando di più le zone alte.")
    }
}

/** Il battito durante l'allenamento, come nella scheda di Oggi; senza abbastanza misure non compare. */
@Composable
private fun WorkoutHrChart(vm: MainViewModel, w: WorkoutItem) {
    LaunchedEffect(w.id, w.end, vm.metrics) { vm.loadWorkoutHr(w) }
    val samples = vm.workoutHr[w.id]
    val points = remember(samples, w.start, w.end) { app.pulse.data.HrTrace.points(samples.orEmpty(), w.start, w.end) }
    if (points.size < 5) return
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Battito · da ${points.minOf { it.bpm }.roundToInt()} a ${points.maxOf { it.bpm }.roundToInt()} bpm",
            color = C.dim, fontSize = 12.sp,
        )
        HrArea(points, hrGap(w), C.strain, height = 140.dp)
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(endFmt.format(w.start), color = C.dim, fontSize = 12.sp)
            Text(endFmt.format(w.end), color = C.dim, fontSize = 12.sp)
        }
    }
}

private val addDayFmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

private val endFmt: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.systemDefault())

/** Due sessioni che si sovrappongono: chiede quale tenere. Quella con più dati è consigliata. */
@Composable
private fun DuplicateCard(vm: MainViewModel, a: WorkoutItem, b: WorkoutItem) {
    val better = if (app.pulse.data.WorkoutDuplicates.richness(b) > app.pulse.data.WorkoutDuplicates.richness(a)) b else a
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Possibile allenamento doppio", color = C.warn, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Queste due sessioni si sovrappongono: potrebbero essere la stessa uscita registrata da due app. Lo sforzo e il carico le contano tutte e due finché non scegli.", color = C.dim, fontSize = 13.sp)
        listOf(a, b).forEach { w ->
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(12.dp)) {
                Text("${w.title} · ${app.pulse.data.WorkoutDuplicates.sourceName(w.source)}" + if (w === better) " · consigliata" else "", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    fmt.format(w.start) + " – " + endFmt.format(w.end) + " · " + listOfNotNull(
                        w.distanceM?.let { app.pulse.data.WorkoutStats.distanceText(it) },
                        w.avgHr?.let { "FC $it" },
                        w.kcal?.let { "$it kcal" },
                        if (w.route.isNotEmpty() || w.routeNeedsConsent) "percorso" else null,
                    ).joinToString(" · ").ifEmpty { "pochi dati" },
                    color = C.dim, fontSize = 12.sp,
                )
                androidx.compose.material3.TextButton(onClick = { vm.keepWorkout(w.id, (if (w === a) b else a).id) }) { Text("Tieni questa", color = C.accent) }
            }
        }
        androidx.compose.material3.TextButton(onClick = { vm.keepBothWorkouts(a.id, b.id) }) { Text("Sono due allenamenti diversi", color = C.dim) }
    }
}


/** Rinomina o elimina un allenamento scritto da Pulse (Health Connect lo permette solo per i propri dati). */
@Composable
private fun OwnWorkoutTools(vm: MainViewModel, w: WorkoutItem, onClose: () -> Unit) {
    var name by remember(w.id) { mutableStateOf(w.title) }
    var confirm by remember(w.id) { mutableStateOf(false) }
    Text("Registrato da Pulse", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
    GlassField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
    Row {
        androidx.compose.material3.TextButton(onClick = { vm.renameWorkout(w.id, name) }, enabled = name.isNotBlank() && name.trim() != w.title) { Text("Rinomina", color = C.accent) }
        androidx.compose.material3.TextButton(onClick = { confirm = true }) { Text("Elimina", color = C.bad) }
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Eliminare l'allenamento?") },
        text = { Text("Viene tolto anche da Health Connect.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.deleteOwnWorkout(w.id); confirm = false; onClose() }) { Text("Elimina", color = C.bad) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text("Annulla") } },
    )
}

/** Registra a mano un allenamento fatto (il Coach usa la stessa scrittura con la scheda di conferma). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddWorkoutSheet(vm: MainViewModel, onRequestWrite: () -> Unit, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    var sport by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    // Un'ora fa: data e ora vanno calcolate insieme, altrimenti dopo mezzanotte l'inizio finirebbe nel futuro.
    val defaultStart = remember { java.time.LocalDateTime.now().minusHours(1).withSecond(0).withNano(0) }
    var date by remember { mutableStateOf(defaultStart.toLocalDate().toString()) }
    var time by remember { mutableStateOf(defaultStart.toLocalTime().toString().take(5)) }
    var minutes by remember { mutableStateOf("60") }
    var saving by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    DetailSheet(onDismiss) {
        Text("Registra allenamento", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Si scrive su Health Connect e puoi rinominarlo o eliminarlo.", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            app.pulse.data.HealthWriter.sportTypes.forEachIndexed { i, (label, _) ->
                androidx.compose.material3.FilterChip(selected = sport == i, onClick = { sport = i }, label = { Text(label) })
            }
        }
        GlassField(title, { title = it }, Modifier.padding(top = 12.dp), label = { Text("Nome (facoltativo)") }, singleLine = true)
        Text("Inizio", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(
                onClick = { pickDate = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
            ) { Text(java.time.LocalDate.parse(date).format(addDayFmt), color = C.text) }
            TimeButton(time, { time = it }, Modifier.weight(0.6f))
        }
        GlassField(minutes, { minutes = it.filter(Char::isDigit) }, Modifier.padding(top = 8.dp), label = { Text("Durata (minuti)") }, singleLine = true)
        androidx.compose.foundation.layout.Row {
            androidx.compose.material3.TextButton(onClick = onRequestWrite) { Text("Consenti la scrittura", color = C.dim) }
            androidx.compose.material3.TextButton(enabled = !saving, onClick = {
                val start = runCatching { java.time.LocalDate.parse(date).atTime(java.time.LocalTime.parse(time)).atZone(zone).toInstant() }.getOrNull()
                if (start == null) { vm.reportError("Scegli data e ora di inizio."); return@TextButton }
                saving = true
                vm.registerWorkout(title, app.pulse.data.HealthWriter.sportTypes[sport].first, start, minutes.toIntOrNull() ?: 0) { failure ->
                    saving = false
                    if (failure == null) onDismiss()
                }
            }) { Text("Registra", color = C.accent, fontWeight = FontWeight.SemiBold) }
        }
    }
    if (pickDate) DateDialog(java.time.LocalDate.parse(date), { date = it.toString() }) { pickDate = false }
}
