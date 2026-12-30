package app.pulse.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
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
import app.pulse.data.FeedbackQueue
import app.pulse.data.GoogleSleep
import app.pulse.data.ScoreNote
import app.pulse.data.SleepSummary
import java.time.ZoneId

@Composable
fun GoogleHealthSettings(vm: MainViewModel) {
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.googleHealthConsentResult(r.data, r.resultCode == Activity.RESULT_OK)
    }
    val spo2Consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.googleSpo2ConsentResult(r.data, r.resultCode == Activity.RESULT_OK)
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
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Leggi l'ossigeno nel sangue", color = C.text)
                Text(
                    "Per le notti in cui Health Connect non lo passa. Google chiede un permesso in più sui parametri di salute: Pulse ci legge solo l'ossigeno.",
                    color = C.dim, fontSize = 12.sp,
                )
            }
            PulseSwitch(
                checked = vm.googleSpo2On,
                onCheckedChange = { on ->
                    if (on) vm.enableGoogleSpo2 { spo2Consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
                    else vm.disableGoogleSpo2()
                },
            )
        }
    }
    vm.googleHealthMessage?.let { Text(it, color = C.warn, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }

    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Annota il punteggio di Google", color = C.text)
            Text("Un campo nella pagina Sonno. Serve solo al confronto con il punteggio di Pulse.", color = C.dim, fontSize = 12.sp)
        }
        PulseSwitch(checked = vm.googleScoreField, onCheckedChange = { vm.googleScoreField = it })
    }
    val nights = vm.scoreNotes.size
    if (nights > 0) {
        val clipboard = LocalClipboardManager.current
        var copied by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = { clipboard.setText(AnnotatedString(vm.scoreComparisonText())); copied = true },
            modifier = Modifier.padding(top = 6.dp),
        ) { Text(if (copied) "Copiato" else "Copia il confronto (notti: $nights)", color = C.text) }
    }
}

/** Il voto di Google per la notte mostrata, da scrivere a mano: l'API non lo dà. */
@Composable
fun ScoreNoteCard(vm: MainViewModel, sleep: SleepSummary) {
    if (!vm.googleScoreField) return
    PCard(Modifier) { ScoreNoteContent(vm, sleep) }
}

/** Il campo del voto di Google senza la scheda intorno, per metterlo dentro un'altra. */
@Composable
fun ScoreNoteContent(vm: MainViewModel, sleep: SleepSummary) {
    val date = sleep.end.atZone(ZoneId.systemDefault()).toLocalDate()
    val note = vm.scoreNotes.firstOrNull { it.date == date }
    var editing by remember(date) { mutableStateOf(false) }
    var text by remember(date) { mutableStateOf("") }
    Column {
        Text("Punteggio di Google Health", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(FeedbackQueue.nightText(sleep.start, sleep.end, ZoneId.systemDefault()), color = C.dim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        if (note != null && !editing) {
            Text("Google ${note.google} · Pulse ${sleep.score}", color = C.text, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { text = note.google.toString(); editing = true }) { Text("Modifica", color = C.accent) }
                TextButton(onClick = { vm.removeGoogleScore(date) }) { Text("Cancella", color = C.bad) }
            }
        } else {
            val score = ScoreNote.parseScore(text)
            GlassField(
                text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Punti, da 0 a 100") }, singleLine = true,
                isError = text.isNotBlank() && score == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedButton(
                onClick = { if (score != null) { vm.saveGoogleScore(score, sleep); editing = false } },
                enabled = score != null, modifier = Modifier.padding(top = 8.dp),
            ) { Text("Salva", color = C.text) }
        }
        Spacer(Modifier.height(4.dp))
        Text("Lo usiamo per confrontare i due punteggi: non cambia nessun calcolo.", color = C.dim, fontSize = 12.sp)
    }
}

/** I dati di Google Health per la notte mostrata. */
@Composable
fun GoogleSleepContent(vm: MainViewModel, sleep: SleepSummary) {
    val g = GoogleSleep.forNight(vm.googleSleep, sleep.start, sleep.end)
    Column {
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
