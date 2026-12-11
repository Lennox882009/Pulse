package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.Hevy
import app.pulse.data.HevyExercise
import app.pulse.data.HevyStats
import app.pulse.data.HevyWorkout
import app.pulse.data.WorkoutItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Collega Hevy con la chiave API (serve Hevy Pro): importa gli allenamenti con i pesi e li tiene aggiornati. */
@Composable
fun HevySettings(vm: MainViewModel) {
    SectionTitle("Hevy")
    Text(
        "Importa gli allenamenti con i pesi da Hevy (esercizi, serie, ripetizioni). Servono Hevy Pro e la chiave API, che trovi nelle impostazioni di Hevy. La chiave resta cifrata sul telefono.",
        color = C.dim, fontSize = 12.sp,
    )
    var key by remember { mutableStateOf("") }
    if (!vm.hevyConnected) {
        GlassField(
            key, { key = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Chiave API di Hevy") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        OutlinedButton(onClick = { vm.connectHevy(key) }, enabled = key.isNotBlank() && !vm.hevyBusy, modifier = Modifier.padding(top = 8.dp)) {
            Text(if (vm.hevyBusy) "Un attimo…" else "Collega Hevy", color = C.text)
        }
    } else {
        val last = vm.hevyLastSync
        Text(
            "Collegato · " + vm.hevyWorkouts.size + " allenamenti" +
                if (last > 0) " · aggiornato alle " + Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM HH:mm")) else "",
            color = C.text, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp),
        )
        var confirm by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton(onClick = { vm.syncHevy(manual = true) }, enabled = !vm.hevyBusy) { Text(if (vm.hevyBusy) "Aggiorno…" else "Aggiorna ora", color = C.text) }
            OutlinedButton(onClick = { vm.syncHevy(full = true, manual = true) }, enabled = !vm.hevyBusy) { Text("Reimporta tutto", color = C.text) }
            TextButton(onClick = { confirm = true }) { Text("Scollega", color = C.bad) }
        }
        if (confirm) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Scollegare Hevy?") },
            text = { Text("Gli allenamenti importati vengono tolti da Pulse. Su Hevy non cambia nulla e puoi ricollegarlo quando vuoi.") },
            confirmButton = { TextButton(onClick = { vm.disconnectHevy(); confirm = false }) { Text("Scollega", color = C.bad) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annulla") } },
        )
    }
    vm.hevyMessage?.let { Text(it, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
}

private fun kgText(v: Double): String = if (v >= 10_000) "%.1f t".format(v / 1000) else "%,.0f kg".format(v)

/** Esercizi, serie, volume e muscoli di un allenamento di Hevy. */
@Composable
fun HevyWorkoutDetail(vm: MainViewModel, w: WorkoutItem) {
    val h = vm.hevyDetail(w.id) ?: return
    val tpl = vm.hevyTemplates
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Volume", kgText(h.volumeKg))
            Stat("Serie", h.workingSets.toString())
            Stat("Ripetizioni", h.reps.toString())
            Stat("Esercizi", h.exercises.size.toString())
        }
        if (h.description.isNotBlank()) Text(h.description, color = C.dim, fontSize = 13.sp)
        MuscleBars(h, vm)
        val records = HevyStats.recordsIn(h, vm.hevyWorkouts)
        h.exercises.forEach { e -> ExerciseCard(e, HevyStats.key(e) in records, vm.hevyTemplates[e.templateId]?.let { t -> (listOf(t.primary) + t.secondary).filter { it.isNotBlank() }.joinToString(" · ") { Hevy.muscleName(it) } }.orEmpty()) }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, color = C.dim, fontSize = 12.sp)
        Text(value, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Serie per muscolo in questo allenamento: il muscolo principale conta per intero, i secondari per metà. */
@Composable
private fun MuscleBars(h: HevyWorkout, vm: MainViewModel) {
    val sets = HashMap<String, Double>()
    h.exercises.forEach { e ->
        val t = vm.hevyTemplates[e.templateId] ?: return@forEach
        val n = e.workingSets.toDouble()
        if (t.primary.isNotBlank()) sets[t.primary] = (sets[t.primary] ?: 0.0) + n
        t.secondary.forEach { s -> sets[s] = (sets[s] ?: 0.0) + n / 2 }
    }
    if (sets.isEmpty()) return
    val max = sets.values.max()
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Muscoli allenati (serie)", color = C.dim, fontSize = 13.sp)
        sets.entries.sortedByDescending { it.value }.forEach { (m, n) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Hevy.muscleName(m), color = C.text, fontSize = 13.sp, modifier = Modifier.width(120.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.dim.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth((n / max).toFloat().coerceIn(0.04f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.strain))
                }
                Text(if (n == Math.floor(n)) n.toInt().toString() else "%.1f".format(n), color = C.dim, fontSize = 12.sp, modifier = Modifier.width(36.dp).padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ExerciseCard(e: HevyExercise, record: Boolean, muscles: String) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(e.title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (record) Text("Nuovo record personale", color = C.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (muscles.isNotBlank()) Text(muscles, color = C.dim, fontSize = 12.sp)
        if (e.supersetId != null) Text("Superset ${e.supersetId + 1}", color = C.accent, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("SERIE", color = C.dim, fontSize = 11.sp, modifier = Modifier.width(48.dp))
            Text("PESO × RIPETIZIONI", color = C.dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("1RM STIMATO", color = C.dim, fontSize = 11.sp)
        }
        var n = 0
        e.sets.forEach { s ->
            if (s.counts) n++
            val tag = when (s.type) { "warmup" -> "R"; "dropset" -> "D"; "failure" -> "F"; else -> n.toString() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tag, color = if (s.type == "normal") C.text else C.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(48.dp))
                Text(Hevy.describe(s) + (s.rpe?.let { "  · RPE ${Hevy.fmtKg(it)}" } ?: ""), color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(s.e1rm?.let { Hevy.fmtKg(Math.round(it * 2) / 2.0) + " kg" } ?: "—", color = C.dim, fontSize = 13.sp)
            }
        }
        val parts = listOfNotNull(
            e.volumeKg.takeIf { it > 0 }?.let { "Volume ${kgText(it)}" },
            e.topSet?.takeIf { (it.weightKg ?: 0.0) > 0 }?.let { "Miglior serie ${Hevy.describe(it)}" },
            e.bestE1rm?.let { "1RM stimato ${Hevy.fmtKg(Math.round(it * 2) / 2.0)} kg" },
        )
        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        if (e.notes.isNotBlank()) Text(e.notes, color = C.dim, fontSize = 12.sp)
        Text("R = riscaldamento (non conta nel volume), D = drop set, F = a cedimento", color = C.dim.copy(alpha = 0.7f), fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
