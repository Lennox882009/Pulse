package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
fun WorkoutsScreen(vm: MainViewModel, onRequest: () -> Unit) {
    HealthGate(vm, onRequest) { m ->
        if (m.workouts.isEmpty()) {
            CenterMessage(
                "Nessun allenamento",
                "Non ci sono sessioni di allenamento negli ultimi 30 giorni su Health Connect.",
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(m.workouts) { i, w -> Box(Modifier.cascade(i)) { WorkoutCard(w) } }
            }
        }
    }
}

@Composable
private fun WorkoutCard(w: WorkoutItem) {
    PCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(w.title, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("%.1f".format(w.strain), color = C.strain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(fmt.format(w.start), color = C.dim, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        val minutes = Duration.between(w.start, w.end).toMinutes().toInt()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Mini("Durata", fmtMin(minutes))
            Mini("FC media", w.avgHr?.let { "$it bpm" } ?: "--")
            Mini("FC max", w.maxHr?.let { "$it bpm" } ?: "--")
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
