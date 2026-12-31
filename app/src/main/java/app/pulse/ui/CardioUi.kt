package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.CardioStats
import app.pulse.data.WorkoutItem
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun durationText(min: Double): String {
    val m = Math.round(min).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

/**
 * «Questo mese»: durata ed energia degli allenamenti (con il mese scorso alla stessa data) e la riga che apre
 * VO2 max e calo della frequenza cardiaca dopo l'ultimo allenamento adatto. Senza dato dicono «Nessun dato».
 */
@Composable
fun MonthSection(vm: MainViewModel, workouts: List<WorkoutItem>, zone: ZoneId) {
    LaunchedEffect(workouts.size) { vm.loadCardioExtras(workouts) }
    val today = LocalDate.now()
    val dur = CardioStats.cumulative(workouts, CardioStats.Kind.DURATION, today, zone)
    val en = CardioStats.cumulative(workouts, CardioStats.Kind.ENERGY, today, zone)
    val extras = vm.cardioExtras
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopicHeader("Questo mese", C.strain)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MonthTile("Durata", durationText(dur.total), durationText(dur.prevAtSameDay), Modifier.weight(1f).fillMaxHeight())
            MonthTile("Energia attiva", "%.0f kcal".format(en.total), "%.0f kcal".format(en.prevAtSameDay), Modifier.weight(1f).fillMaxHeight())
        }
        val found = listOfNotNull(
            extras?.vo2?.let { "VO₂ max ${"%.1f".format(it.second)}" },
            extras?.recoveryBpm?.let { "recupero $it bpm" },
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(topicFill(C.strain)).clickable { open = true }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("VO₂ max e recupero cardio", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (found.isNotEmpty()) found.joinToString(" · ") else if (extras == null) "Leggo…" else "Nessun dato dal braccialetto finora",
                    color = C.dim, fontSize = 12.sp,
                )
            }
            Text("Apri", color = C.accent, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
        }
    }
    if (open) DetailSheet({ open = false }) {
        Text("VO₂ max e recupero cardio", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val vo2 = extras?.vo2
            SimpleCard(
                "VO₂ max",
                vo2?.let { "%.1f".format(it.second) } ?: "Nessun dato",
                vo2?.let { "ml/kg/min · " + DateTimeFormatter.ofPattern("d MMM").withZone(zone).format(it.first) }
                    ?: if (extras == null) "Leggo…" else "Il dispositivo non lo fornisce a Health Connect",
                Color.Unspecified, Modifier.fillMaxWidth(),
            )
            val bpm = extras?.recoveryBpm
            SimpleCard(
                "Recupero dopo l'allenamento",
                bpm?.let { "$it bpm" } ?: "Nessun dato",
                bpm?.let { CardioStats.recoveryLevel(it).word + " · ${extras.recoveryTitle}, primo minuto" }
                    ?: if (extras == null) "Leggo…" else "Serve un allenamento recente con i battiti anche dopo la fine",
                bpm?.let { levelColor(CardioStats.recoveryLevel(it)) } ?: Color.Unspecified, Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MonthTile(title: String, value: String, previous: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(topicFill(C.strain)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = C.dim, fontSize = 13.sp)
        Text(value, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("mese scorso a questo punto\n$previous", color = C.dim, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun SimpleCard(title: String, value: String, caption: String, valueColor: Color, modifier: Modifier) {
    Column(modifier.glass(RoundedCornerShape(20.dp)).padding(14.dp)) {
        Text(title, color = C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            value, color = if (valueColor == Color.Unspecified) C.text else valueColor,
            fontSize = if (value == "Nessun dato") 18.sp else 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp),
        )
        Text(caption, color = C.dim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
