package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pulse.MainViewModel
import app.pulse.data.Insight
import app.pulse.data.InsightKind
import app.pulse.data.Mood

private fun moodColor(m: Mood): Color = when (m) { Mood.GOOD -> C.recovery; Mood.WARN -> C.warn; Mood.NEUTRAL -> C.dim }

/** Card della schermata Oggi: l'avviso più importante (o il riepilogo) e un tocco per aprire tutti gli insight. */
@Composable
fun InsightsCard(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.history.size + vm.workoutDays.size
    LaunchedEffect(Unit) { vm.loadWorkoutDays() }
    // Aspetta che i dati smettano di arrivare, poi chiede (una volta) il commento al modello più veloce.
    LaunchedEffect(vm.history.size, vm.workoutDays.size) { kotlinx.coroutines.delay(2000); vm.refreshInsightComment() }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(vm.openInsights) { if (vm.openInsights) { open = true; vm.openInsights = false } }
    // Il calcolo si rifà solo quando cambiano i dati, non a ogni ridisegno della schermata.
    val r = remember(vm.history, vm.workoutDays, vm.weights, vm.intake, vm.settingsRev) { vm.insights() }
    if (r.week.isEmpty() && r.insights.isEmpty()) return
    val top = r.alerts.firstOrNull { it.mood == Mood.WARN } ?: r.alerts.firstOrNull()
    Column(
        Modifier.fillMaxWidth().pressScale { open = true }.glass(RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Insight", color = C.dim, fontSize = 13.sp)
            Text("${r.insights.size} da vedere ›", color = C.accent, fontSize = 13.sp)
        }
        if (top != null) {
            Text(top.title, color = moodColor(top.mood).takeIf { top.mood != Mood.NEUTRAL } ?: C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(top.text, color = C.dim, fontSize = 13.sp)
        } else {
            Text("Riepilogo della settimana", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(r.week.take(3).joinToString(" · ") { "${it.label.lowercase()} ${it.value}" }, color = C.dim, fontSize = 13.sp)
        }
        vm.insightComment?.let { Text(it, color = C.text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
    if (open) InsightsPage(vm) { open = false }
}

/** Pagina degli insight: la settimana a confronto, avvisi, correlazioni e tendenze. */
@Composable
fun InsightsPage(vm: MainViewModel, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadWorkoutDays() }
    LaunchedEffect(Unit) { vm.refreshInsightComment() }
    val r = remember(vm.history, vm.workoutDays, vm.weights, vm.intake, vm.settingsRev) { vm.insights() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Chiudi", onDismiss)
                Text("Insight", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                IllnessQuestionCard(vm)
                if (vm.insightComment != null || vm.insightCommentBusy) {
                    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Il commento del Coach", color = C.dim, fontSize = 13.sp)
                        Text(vm.insightComment ?: "Sto leggendo i tuoi dati…", color = C.text, fontSize = 15.sp)
                        androidx.compose.material3.TextButton(onClick = { vm.refreshInsightComment(force = true) }, enabled = !vm.insightCommentBusy) {
                            Text(if (vm.insightCommentBusy) "Scrivo…" else "Riscrivi il commento", color = C.accent, fontSize = 13.sp)
                        }
                    }
                }
                if (r.week.isNotEmpty()) {
                    SectionHeader("Questa settimana", "rispetto alla precedente")
                    DataList {
                        r.week.forEachIndexed { i, l ->
                            if (i > 0) RowDivider()
                            DataRow(l.label, l.value, l.delta, moodColor(l.mood))
                        }
                    }
                }
                group("Avvisi", r.insights.filter { it.kind == InsightKind.ALERT })
                group("Correlazioni", r.insights.filter { it.kind == InsightKind.CORRELATION })
                group("Tendenze e obiettivi", r.insights.filter { it.kind == InsightKind.TREND })
                if (r.insights.none { it.kind == InsightKind.CORRELATION }) Text(
                    "Le correlazioni compaiono quando ci sono abbastanza giorni di dati (caffeina, allenamenti serali, sonno): più storico importi, più diventano affidabili. Sono indizi, non prove.",
                    color = C.dim, fontSize = 12.sp,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun group(title: String, items: List<Insight>) {
    if (items.isEmpty()) return
    SectionHeader(title)
    items.forEach { i ->
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(i.title, color = if (i.mood == Mood.NEUTRAL) C.text else moodColor(i.mood), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(i.text, color = C.dim, fontSize = 14.sp)
        }
    }
}
