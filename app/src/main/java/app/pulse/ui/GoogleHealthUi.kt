package app.pulse.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.GoogleSleep
import app.pulse.data.SleepSummary

@Composable
fun GoogleHealthSettings(vm: MainViewModel) {
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.googleHealthConsentResult(r.data, r.resultCode == Activity.RESULT_OK)
    }
    SectionTitle("Google Health")
    Text(
        "Legge dal tuo account Google il sonno con i dati che Health Connect non passa: brevi risvegli e tempo per addormentarti. Sola lettura, direttamente tra Google e il telefono.",
        color = C.dim, fontSize = 12.sp,
    )
    if (!vm.googleHealthConnected) {
        OutlinedButton(
            onClick = { vm.connectGoogleHealth { consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) } },
            enabled = !vm.googleHealthBusy, modifier = Modifier.padding(top = 8.dp),
        ) { Text(if (vm.googleHealthBusy) "Un attimo…" else "Collega Google Health", color = C.text) }
    } else {
        Text("Collegato · ${vm.googleSleep.size} sessioni lette negli ultimi 14 giorni", color = C.text, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton(onClick = { vm.syncGoogleHealth() }, enabled = !vm.googleHealthBusy) { Text(if (vm.googleHealthBusy) "Aggiorno…" else "Aggiorna ora", color = C.text) }
            TextButton(onClick = { vm.disconnectGoogleHealth() }) { Text("Scollega", color = C.bad) }
        }
    }
    vm.googleHealthMessage?.let { Text(it, color = C.warn, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
}

/** I dati di Google Health per la notte mostrata. */
@Composable
fun GoogleSleepCard(vm: MainViewModel, sleep: SleepSummary) {
    if (!vm.googleHealthConnected) return
    val g = GoogleSleep.forNight(vm.googleSleep, sleep.start, sleep.end)
    PCard(Modifier) {
        Text("Da Google Health", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        if (g == null) {
            Text(vm.googleHealthMessage ?: "Google Health non ha ancora dati per questa notte.", color = C.dim, fontSize = 13.sp)
        } else {
            Text(
                "Brevi risvegli: " + (g.shortAwakenings?.let { "$it, in tutto ${g.shortAwakeningMin} min" } ?: "dato non presente"),
                color = C.text, fontSize = 14.sp,
            )
            g.minutesToFallAsleep?.let { Text("Per addormentarti: $it min", color = C.text, fontSize = 14.sp) }
            g.minutesAfterWakeUp?.let { Text("A letto dopo il risveglio: $it min", color = C.text, fontSize = 14.sp) }
            Spacer(Modifier.height(6.dp))
            Text("Non entrano ancora nel punteggio: prima li confrontiamo con quello di Google.", color = C.dim, fontSize = 12.sp)
        }
    }
}
