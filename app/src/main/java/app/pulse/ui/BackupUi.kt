package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel

/** Il report del mese in PDF, da condividere. */
@Composable
fun ReportSettings(vm: MainViewModel) {
    SectionTitle("Report mensile")
    Text(
        "Un PDF con le tue misure del mese confrontate con il mese prima, recupero e sonno giorno per giorno, allenamenti e, se usi Hevy, volume e record.",
        color = C.dim, fontSize = 12.sp,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = { vm.makeMonthlyReport(java.time.YearMonth.now().minusMonths(1)) }, enabled = !vm.reportBusy) { Text("Mese scorso", color = C.text) }
        OutlinedButton(onClick = { vm.makeMonthlyReport(java.time.YearMonth.now()) }, enabled = !vm.reportBusy) { Text("Questo mese", color = C.text) }
    }
    vm.reportMessage?.let { Text(it, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
}

/** Salva tutti i dati in un file e ripristinali, ad esempio su un altro telefono. */
@Composable
fun BackupSettings(vm: MainViewModel) {
    SectionTitle("Backup")
    Text(
        "Salva in un file tutti i dati di Pulse (cibo, storico, allenamenti, Hevy importato, chat, voti, impostazioni) e ripristinali quando vuoi, anche su un altro telefono. " +
            "Le chiavi API non sono incluse: dopo il ripristino reinseriscile.",
        color = C.dim, fontSize = 12.sp,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = { vm.backupRequest = true }, enabled = !vm.backupBusy) { Text("Esporta", color = C.text) }
        OutlinedButton(onClick = { vm.restoreRequest = true }, enabled = !vm.backupBusy) { Text("Ripristina da file", color = C.text) }
    }
    vm.backupMessage?.let { Text(it, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
}
