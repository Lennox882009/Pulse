package app.pulse.ui

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.health.connect.client.records.ExerciseSessionRecord
import app.pulse.MainViewModel
import app.pulse.data.HrTrace
import app.pulse.data.MechanicalStrain
import app.pulse.data.SportNames
import app.pulse.data.WorkoutItem
import app.pulse.data.WorkoutStats
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.ITALIAN)
private val dayYearFmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ITALIAN)
private val clockFmt = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Per le pagine a tutto schermo aperte in un Dialog con decorFitsSystemWindows = false: toglie il velo scuro dietro,
 * così le barre di sistema restano del colore dell'app, e dà loro icone scure sul tema chiaro.
 */
@Composable
internal fun SystemBarsFollowTheme() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        // Non basta azzerare il velo: finché è previsto, Android tiene le icone chiare.
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = C.isLight
            isAppearanceLightNavigationBars = C.isLight
        }
    }
}

/** La pagina di un allenamento: sforzo in grande, battito, numeri, muscoli, voto e poi il resto. */
@Composable
fun WorkoutDetailScreen(vm: MainViewModel, w: WorkoutItem, onDismiss: () -> Unit) {
    // decorFitsSystemWindows = false: serve perché imePadding tenga la nota sopra la tastiera.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SystemBarsFollowTheme()
        Column(Modifier.fillMaxSize().background(pageTint(C.strain)).systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Chiudi", onDismiss)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(w.title, color = topicText(C.strain), fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    val start = w.start.atZone(ZoneId.systemDefault())
                    val date = (if (start.year == LocalDate.now().year) dayFmt else dayYearFmt).format(start).replaceFirstChar { it.uppercase() }
                    val minutes = Duration.between(w.start, w.end).toMinutes().toInt()
                    // Spazi non separabili: la durata va a capo tutta intera.
                    val length = if (minutes < 60) "$minutes\u00a0min" else "${minutes / 60}\u00a0h\u00a0${minutes % 60}\u00a0min"
                    Text("$date · $length", color = C.dim, fontSize = 13.sp)
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                LocalErrorText.current?.let { ErrorNote(it, LocalErrorDismiss.current) }
                val hevy = if (w.id.startsWith("hevy-")) vm.hevyDetail(w.id) else null
                StrainBlock(w)
                HeartBlock(vm, w)
                WorkoutZones(w)
                WorkoutFigures(vm, w)
                if (hevy != null) HevyMuscles(vm, hevy)
                VoteCard(vm, w)
                if (hevy != null) HevyExercises(vm, hevy)
                WorkoutRoute(vm, w)
                KindPicker(vm, w)
                if (vm.isOwnWorkout(w)) OwnWorkoutTools(vm, w, onDismiss)
                Text(
                    "Lo sforzo della sessione somma il tempo passato nelle zone cardio, pesando di più le zone alte.",
                    color = C.dim, fontSize = 13.sp, lineHeight = 19.sp,
                )
            }
        }
    }
}

/** Titolo di una parte della pagina, con una nota a destra se serve. */
@Composable
internal fun PartTitle(title: String, hint: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
        if (hint != null) Text(hint, color = C.dim, fontSize = 12.sp)
    }
}

@Composable
private fun StrainBlock(w: WorkoutItem) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Text(
                "%.1f".format(w.strain), color = C.strain, fontSize = 88.sp, lineHeight = 92.sp,
                letterSpacing = (-2).sp, fontWeight = FontWeight.Black, modifier = Modifier.alignByBaseline(),
            )
            Text("sforzo su 21", color = C.dim, fontSize = 16.sp, modifier = Modifier.alignByBaseline().padding(start = 10.dp))
        }
        val f = rememberSpringValue((w.strain / 21.0).toFloat().coerceIn(0f, 1f), "workout-${w.id}").coerceIn(0f, 1f)
        val spoken = "Sforzo ${"%.1f".format(w.strain)} su 21"
        Row(Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (f > 0.005f) Box(Modifier.weight(f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(C.strain))
            if (f < 0.995f) Box(Modifier.weight(1f - f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(C.strain.copy(alpha = 0.18f)))
        }
        if (abs(w.standardStrain - w.strain) >= 0.05) {
            Text("Sforzo standard: ${"%.1f".format(w.standardStrain)}", color = C.dim, fontSize = 12.sp)
        }
        MechanicalStrain.badge(w.strainSource, w.standardStrain, w.type == ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING)?.let {
            Text(it, color = C.dim, fontSize = 12.sp)
        }
    }
}

/** Battito medio e massimo e, se ci sono abbastanza misure, l'andamento durante l'allenamento. */
@Composable
private fun HeartBlock(vm: MainViewModel, w: WorkoutItem) {
    LaunchedEffect(w.id, w.end, vm.metrics) { vm.loadWorkoutHr(w) }
    val samples = vm.workoutHr[w.id]
    val points = remember(samples, w.start, w.end) { HrTrace.points(samples.orEmpty(), w.start, w.end) }
    val chart = points.size >= 5
    if (!chart && w.avgHr == null && w.maxHr == null) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PartTitle("Battito")
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            BigNumber(w.avgHr?.toString() ?: "--", "medio")
            BigNumber(w.maxHr?.toString() ?: "--", "massimo")
        }
        if (chart) {
            HrArea(points, hrGap(w), C.strain, height = 130.dp)
            val zone = ZoneId.systemDefault()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clockFmt.format(w.start.atZone(zone)), color = C.dim, fontSize = 12.sp)
                Text("da ${points.minOf { it.bpm }.roundToInt()} a ${points.maxOf { it.bpm }.roundToInt()} bpm", color = C.dim, fontSize = 12.sp)
                Text(clockFmt.format(w.end.atZone(zone)), color = C.dim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun BigNumber(value: String, label: String) {
    Column {
        Text(value, color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text(label, color = C.dim, fontSize = 12.sp)
    }
}

/** I numeri della sessione tra due linee: pesi (Hevy), distanza, passo, dislivello e calorie, solo quelli che ci sono. */
@Composable
private fun WorkoutFigures(vm: MainViewModel, w: WorkoutItem) {
    val hevy = if (w.id.startsWith("hevy-")) vm.hevyDetail(w.id) else null
    val seconds = Duration.between(w.start, w.end).seconds
    val pace = if (SportNames.hasPace(w.type)) WorkoutStats.paceSecPerKm(seconds, w.distanceM) else null
    val figures = buildList {
        if (hevy != null) {
            val v = hevy.volumeKg
            add(if (v >= 10_000) "%.1f".format(v / 1000) to "t di volume" else "%,.0f".format(v) to "kg di volume")
            add(hevy.workingSets.toString() to "serie")
            add(hevy.reps.toString() to "ripetizioni")
        }
        w.distanceM?.let { add(WorkoutStats.distanceText(it) to "distanza") }
        pace?.let { add(WorkoutStats.paceText(it) to "passo medio") }
        w.elevGainM?.let { add("%.0f m".format(it) to "dislivello positivo") }
        w.kcal?.let { add(it.toString() to "kcal") }
    }
    val description = hevy?.description.orEmpty()
    if (figures.isEmpty() && description.isBlank()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (figures.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            // Quattro numeri stanno meglio in due righe pari che tre più uno.
            val columns = if (figures.size == 4) 2 else 3
            figures.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (value, label) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(value, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Black)
                            Text(label, color = C.dim, fontSize = 12.sp)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        }
        if (description.isNotBlank()) Text(description, color = C.dim, fontSize = 13.sp)
    }
}

@Composable
private fun VoteCard(vm: MainViewModel, w: WorkoutItem) {
    var note by remember(w.id) { mutableStateOf(vm.workoutRating(w.id)?.note.orEmpty()) }
    val given = vm.workoutRating(w.id)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.strain)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Com'è andata?", color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        RatingButtons(given?.rating, color = C.strain, onColor = onTopic()) { vm.rateWorkout(w, it, note) }
        Text(EFFORT_LEGEND, color = C.dim, fontSize = 12.sp)
        Text(
            if (given != null) "Fatica: ${effortWord(given.rating)}. Il voto aiuta Pulse a tararsi su di te."
            else "Facoltativo: serve a calibrare lo sforzo su di te.",
            color = C.dim, fontSize = 12.sp,
        )
        if (vm.sickDays.contains(w.end.toEpochMilli(), ZoneId.systemDefault())) {
            Text("Giorni di malessere: il voto resta salvato ma non entra nella calibrazione.", color = C.dim, fontSize = 12.sp)
        }
        if (given != null) {
            GlassField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Nota (facoltativa)") }, singleLine = true)
            Row {
                TextButton(onClick = { vm.rateWorkout(w, given.rating, note) }) { Text("Salva nota", color = C.accent) }
                TextButton(onClick = { vm.removeWorkoutRating(w.id) }) { Text("Togli voto", color = C.dim) }
            }
        }
    }
}
