package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.SleepDoubt
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** «lun 22 dic: 22:00–23:55 e 00:45–07:00, pausa di 50 min» */
fun sleepDoubtText(d: SleepDoubt, zone: ZoneId = ZoneId.systemDefault()): String {
    val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
    val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)
    fun t(i: java.time.Instant) = time.format(i.atZone(zone))
    return "${day.format(d.secondEnd.atZone(zone))}: ${t(d.firstStart)}–${t(d.firstEnd)} e ${t(d.secondStart)}–${t(d.secondEnd)}, pausa di ${d.gapMin} min"
}

/** Come la scheda degli allenamenti doppi: Pulse non decide da solo quando la pausa è dubbia. */
@Composable
fun SleepDoubtCards(vm: MainViewModel) {
    vm.sleepDoubts().forEach { d ->
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Veglia o due riposi?", color = C.warn, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(sleepDoubtText(d), color = C.text, fontSize = 14.sp)
            Text("Finché non rispondi le conto come una notte sola, con la pausa da sveglio.", color = C.dim, fontSize = 13.sp)
            TextButton(onClick = { vm.answerSleepDoubt(d.key, separate = false) }) { Text("Era una veglia", color = C.accent) }
            TextButton(onClick = { vm.answerSleepDoubt(d.key, separate = true) }) { Text("Sono due riposi separati", color = C.accent) }
        }
    }
}
