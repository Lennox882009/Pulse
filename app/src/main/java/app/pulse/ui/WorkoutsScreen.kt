package app.pulse.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
fun WorkoutsScreen(vm: MainViewModel, onRequest: () -> Unit) {
    HealthGate(vm, onRequest) { m ->
        if (m.workouts.isEmpty()) {
            CenterMessage(
                "Nessun allenamento",
                "Non ci sono sessioni di allenamento negli ultimi 30 giorni su Health Connect.",
            )
        } else {
            var open by remember { mutableStateOf<WorkoutItem?>(null) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Big("Sessioni", m.workouts.size.toString())
                        Big("Tempo totale", fmtMin(m.workouts.sumOf { minutesOf(it) }))
                        Big("Sforzo medio", "%.1f".format(m.workouts.map { it.strain }.average()), C.strain)
                    }
                }
                item { LoadCard(vm) }
                itemsIndexed(m.workouts) { i, w ->
                    WorkoutCard(w) { open = w }
                }
            }
            open?.let { w ->
                DetailSheet({ open = null }) {
                    SheetHeader(
                        w.title, "%.1f".format(w.strain), C.strain,
                        "sforzo su 21 · ${fmt.format(w.start)}" +
                            if (kotlin.math.abs(w.standardStrain - w.strain) >= 0.05) " · standard ${"%.1f".format(w.standardStrain)}" else "",
                    )
                    AnimatedBar((w.strain / 21.0).toFloat(), C.strain, "workout-${w.id}", height = 8.dp)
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
                    WorkoutExtras(vm, w)
                    var note by remember(w.id) { mutableStateOf(vm.workoutRating(w.id)?.note.orEmpty()) }
                    val given = vm.workoutRating(w.id)
                    Text("Com'è andata?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                    RatingButtons(given?.rating) { vm.rateWorkout(w, it, note) }
                    Text(
                        if (given != null) "Fatica: ${effortWord(given.rating)}. Il voto aiuta Pulse a tararsi su di te."
                        else "Da 1 (molto facile) a 5 (sforzo massimo). Facoltativo: serve a calibrare lo sforzo su di te.",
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

private val endFmt: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.systemDefault())

@Composable
private fun WorkoutCard(w: WorkoutItem, onClick: () -> Unit) {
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
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        AnimatedBar((w.strain / 21.0).toFloat(), C.strain, "wk-bar-${w.id}", height = 5.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Mini("Durata", fmtMin(minutesOf(w)))
            Mini("FC media", w.avgHr?.let { "$it bpm" } ?: "--")
            if (w.distanceM != null) Mini("Distanza", app.pulse.data.WorkoutStats.distanceText(w.distanceM)) else Mini("FC max", w.maxHr?.let { "$it bpm" } ?: "--")
            Mini("Calorie", w.kcal?.let { "$it kcal" } ?: "--")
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
