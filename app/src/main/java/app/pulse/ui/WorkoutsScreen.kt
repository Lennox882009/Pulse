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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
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
        val all = vm.allWorkouts(m.workouts)
        var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
        val everything = if (section == 2) all else all.filter { (section == 1) == it.id.startsWith("hevy-") }
        val cutoff = java.time.Instant.now().minus(30, java.time.temporal.ChronoUnit.DAYS)
        val recent = if (vm.selectedDate == null) everything.filter { it.start >= cutoff } else everything
        val older = if (vm.selectedDate == null) everything.filter { it.start < cutoff } else emptyList()
        if (all.isEmpty() && section != 2) {
            var addEmpty by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    CenterMessage(
                        "Nessun allenamento",
                        "Non ci sono sessioni di allenamento su Health Connect. Puoi registrarne una a mano qui sotto.",
                    )
                }
                androidx.compose.material3.TextButton(onClick = { addEmpty = true }, modifier = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally)) {
                    Text("+ Registra allenamento", color = C.accent, fontSize = 14.sp)
                }
            }
            if (addEmpty) AddWorkoutSheet(vm, onRequestWrite) { addEmpty = false }
        } else {
            var open by remember { mutableStateOf<WorkoutItem?>(null) }
            var explore by remember { mutableStateOf(false) }
            var add by remember { mutableStateOf(false) }
            var olderShown by remember { mutableStateOf(20) }
            androidx.compose.runtime.LaunchedEffect(vm.hiddenWorkoutCount(), m.workouts.size) { vm.loadWorkoutDays() }
            Column(Modifier.fillMaxSize()) {
            PillSelector(listOf("Allenamenti", "Pesi", "Corpo"), section, { section = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            if (section == 2) BodySection(vm, m.workouts) else
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Big("Sessioni", recent.size.toString())
                        Big("Tempo totale", fmtMin(recent.sumOf { minutesOf(it) }))
                        Big("Sforzo medio", if (recent.isEmpty()) "—" else "%.1f".format(recent.map { it.strain }.average()), C.strain)
                    }
                }
                if (section == 0) {
                    item { CardioCards(vm, all) }
                    item { KindQuestionCards(vm, all) }
                    item { LoadCard(vm) }
                    item { AdviceCard(vm) }
                } else item { HevyOverviewCard(vm) }
                if (everything.isEmpty()) item {
                    Text(
                        if (section == 1) "Nessun allenamento con i pesi ancora: collega Hevy nelle impostazioni e comparirà qui."
                        else "Nessun allenamento di questo tipo ancora.",
                        color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(8.dp),
                    )
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        androidx.compose.material3.TextButton(onClick = { explore = true }) { Text("Storico ⤢", color = C.accent, fontSize = 13.sp) }
                        androidx.compose.material3.TextButton(onClick = { add = true }) { Text("+ Registra allenamento", color = C.accent, fontSize = 13.sp) }
                    }
                }
                val dupes = vm.duplicateCandidates()
                items(dupes.size) { i -> DuplicateCard(vm, dupes[i].first, dupes[i].second) }
                itemsIndexed(recent, key = { _, w -> w.id }) { _, w ->
                    Box(Modifier.animateItem()) { WorkoutCard(w, vm.kindOf(w), vm.injuriesDuring(w)) { open = w } }
                }
                if (older.isNotEmpty()) {
                    item { Text("Più vecchi", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
                    items(older.take(olderShown), key = { it.id }) { w -> Box(Modifier.animateItem()) { WorkoutCard(w, vm.kindOf(w), vm.injuriesDuring(w)) { open = w } } }
                    if (older.size > olderShown) item {
                        androidx.compose.material3.TextButton(onClick = { olderShown += 20 }) {
                            Text("Mostra altri (${older.size - olderShown})", color = C.accent, fontSize = 13.sp)
                        }
                    }
                }
                if (vm.hiddenWorkoutCount() > 0) item {
                    androidx.compose.material3.TextButton(onClick = { vm.restoreHiddenWorkouts() }) {
                        Text("Ripristina i ${vm.hiddenWorkoutCount()} allenamenti nascosti", color = C.accent, fontSize = 13.sp)
                    }
                }
            }
            }
            if (explore) WorkoutHistory(vm) { explore = false }
            if (add) AddWorkoutSheet(vm, onRequestWrite) { add = false }
            open?.let { w -> WorkoutDetailSheet(vm, w) { open = null } }
        }
    }
}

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

@Composable
private fun Big(label: String, value: String, color: androidx.compose.ui.graphics.Color = C.text) {
    Column {
        Text(label, color = C.dim, fontSize = 12.sp)
        Text(value, color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

private val addDayFmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

private val endFmt: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.systemDefault())

@Composable
private fun WorkoutCard(w: WorkoutItem, kind: app.pulse.data.WorkoutKind?, during: List<app.pulse.data.HealthIssue>, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(onClick)
            .glass(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(w.title, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("%.1f".format(w.strain), color = C.strain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(fmt.format(w.start) + " – " + endFmt.format(w.end), color = C.dim, fontSize = 13.sp)
        if (kind != null) Box(Modifier.padding(top = 6.dp)) { KindTag(kind) }
        if (during.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { DuringTag(during) }
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        AnimatedBar((w.strain / 21.0).toFloat(), C.strain, "wk-bar-${w.id}", height = 5.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Mini("Durata", fmtMin(minutesOf(w)))
            Mini("FC media", w.avgHr?.let { "$it bpm" } ?: "--")
            if (w.distanceM != null) Mini("Distanza", app.pulse.data.WorkoutStats.distanceText(w.distanceM)) else Mini("FC max", w.maxHr?.let { "$it bpm" } ?: "--")
            Mini("Calorie", w.kcal?.let { "$it kcal" } ?: "--")
        }
        w.zones?.takeIf { z -> z.sum() > 0 }?.let { z ->
            androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
            ZoneStrip(z)
        }
    }
}

@Composable
private fun Mini(label: String, value: String) {
    Column {
        Text(label, color = C.dim, fontSize = 11.sp)
        Text(value, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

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


/** Storico esteso degli allenamenti: minuti o sforzo totale per giorno, settimana o mese, dal primo allenamento. */
@Composable
private fun WorkoutHistory(vm: MainViewModel, onDismiss: () -> Unit) {
    var byStrain by remember { mutableStateOf(false) }
    val today = java.time.LocalDate.now()
    val days = vm.workoutDays
    val series = remember(days, byStrain) {
        val m = HashMap<java.time.LocalDate, Double>()
        days.forEach { d -> m[d.date] = (m[d.date] ?: 0.0) + if (byStrain) d.strain else d.minutes.toDouble() }
        fullSeries(days.minOfOrNull { it.date } ?: vm.oldestDataDate(), today, m)
    }
    HistoryExplorer(
        if (byStrain) "Sforzo degli allenamenti" else "Minuti di allenamento",
        C.strain, series,
        fmt = if (byStrain) { v -> "%.1f".format(v) } else { v -> fmtMin(v.toInt()) },
        sum = true, initialScale = 1, onDismiss = onDismiss,
        extra = { PillSelector(listOf("Minuti", "Sforzo"), if (byStrain) 1 else 0, { byStrain = it == 1 }) },
    )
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
