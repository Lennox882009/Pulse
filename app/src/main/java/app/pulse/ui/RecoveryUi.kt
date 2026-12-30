package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.Hevy
import app.pulse.data.RecoveryRules
import app.pulse.data.RecoverySession
import app.pulse.data.RecoverySource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
private val hourFmt = DateTimeFormatter.ofPattern("HH:mm")

private fun sourceName(s: String) = when (s) {
    RecoverySource.HEALTH_CONNECT -> "Health Connect"
    RecoverySource.GUIDED -> "Timer guidato"
    RecoverySource.COACH -> "Coach"
    else -> "Manuale"
}

private fun whenText(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return t.toLocalDate().format(dayFmt) + " · " + t.toLocalTime().format(hourFmt)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeChips(types: List<String>, selected: Set<String>, color: Color = C.accent, onColor: Color = C.onAccent, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        types.forEach { t ->
            val on = t in selected
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (on) color else C.dim.copy(alpha = 0.14f))
                    .clickable { onToggle(t) }.padding(horizontal = 14.dp, vertical = 11.dp),
            ) { Text(t, color = if (on) onColor else C.text, fontSize = 14.sp) }
        }
    }
}

/** Scheda Salute, sezione Recupero: quanto hai fatto, il timer, i preferiti e le sessioni. */
@Composable
fun RecoverySection(vm: MainViewModel) {
    var editing by remember { mutableStateOf<RecoverySession?>(null) }
    var adding by remember { mutableStateOf(false) }
    var timerSetup by remember { mutableStateOf(false) }
    val types = vm.recoveryTypes()
    val favs = vm.recoveryFavourites()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        RecoveryWeek(vm.recoverySessions)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.recovery)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Timer guidato", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Un passo alla volta con il conto alla rovescia. A fine timer la sessione si registra da sola.", color = C.dim, fontSize = 13.sp)
            Button(
                onClick = { timerSetup = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("Avvia timer", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = { vm.askCoachGuidedSession() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) { Text("Fallo creare al coach", color = C.text) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Imposta anche il timer del telefono", color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                PulseSwitch(checked = vm.phoneTimerOn, onCheckedChange = { vm.setPhoneTimer(it) })
            }
            Text("Il timer dell'Orologio suona alla fine di tutta la sessione, anche fuori da Pulse. Il cambio passo resta solo nell'app.", color = C.dim, fontSize = 12.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TopicHeader("Preferiti", C.recovery)
            Text("Il Coach ti consiglia solo questi. Tutti gli altri restano disponibili per registrare una sessione.", color = C.dim, fontSize = 13.sp)
            TypeChips(types, favs.toSet(), C.recovery, onTopic()) { vm.toggleRecoveryFavourite(it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TopicHeader("Sessioni", C.recovery, hint = if (vm.recoverySessions.isEmpty()) null else "tocca per modificare")
            if (vm.recoverySessions.isEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(topicFill(C.recovery)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nessuna sessione registrata", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Registra stretching, yoga, massaggio o altro. Stretching, yoga e pilates letti da Health Connect arrivano qui da soli. Puoi anche chiedere al Coach di registrarle.",
                        color = C.dim, fontSize = 14.sp,
                    )
                }
            } else {
                Column {
                    vm.recoverySessions.take(40).forEach { r -> SessionRow(r) { editing = r } }
                }
            }
            DashedButton("Nuova sessione", C.recovery) { adding = true }
        }
        Box(Modifier.height(24.dp))
    }
    if (timerSetup) TimerSetupSheet(vm) { timerSetup = false }
    if (adding) RecoveryFormSheet(vm, null) { adding = false }
    editing?.let { e -> RecoveryFormSheet(vm, e) { editing = null } }
}

/** Minuti degli ultimi 7 giorni, con una colonna per giorno. */
@Composable
private fun RecoveryWeek(sessions: List<RecoverySession>) {
    val week = RecoveryRules.recentDays(sessions, LocalDate.now(), ZoneId.systemDefault())
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopicHeader("Ultimi 7 giorni", C.recovery)
        if (week.sessions == 0) {
            Text("Nessuna sessione negli ultimi 7 giorni.", color = C.dim, fontSize = 14.sp)
            return@Column
        }
        Column {
            Text(if (week.totalMin < 60) "${week.totalMin} min" else fmtMin(week.totalMin), color = C.text, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Black)
            Text(if (week.sessions == 1) "in 1 sessione" else "in ${week.sessions} sessioni", color = C.dim, fontSize = 15.sp)
        }
        val top = week.days.maxOf { it.second }.coerceAtLeast(1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            week.days.forEach { (day, min) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (min > 0) Text("$min", color = C.dim, fontSize = 12.sp)
                    Box(
                        Modifier.width(20.dp).height(if (min > 0) (60f * min / top).coerceAtLeast(8f).dp else 6.dp)
                            .clip(RoundedCornerShape(6.dp)).background(if (min > 0) C.recovery else C.dim.copy(alpha = 0.22f)),
                    )
                    Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ITALIAN).uppercase(), color = C.dim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SessionRow(r: RecoverySession, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${r.durationMin}′", color = if (C.isLight) C.recovery else lerp(C.recovery, Color.White, 0.35f), fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.widthIn(min = 48.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${r.type} · ${r.durationMin}\u00a0min", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    whenText(r.startMs) + " · " + sourceName(r.source) + (if (r.zones.isNotBlank()) " · " + r.zones.split(',').joinToString(", ") { Hevy.muscleName(it) } else ""),
                    color = C.dim, fontSize = 12.sp,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
    }
}

@Composable
private fun RecoveryFormSheet(vm: MainViewModel, original: RecoverySession?, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val start = original?.let { Instant.ofEpochMilli(it.startMs).atZone(zone) }
    var type by remember { mutableStateOf(original?.type ?: vm.recoveryFavourites().firstOrNull() ?: vm.recoveryTypes().first()) }
    var other by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf((original?.durationMin ?: 15).toString()) }
    var day by remember { mutableStateOf(start?.toLocalDate() ?: LocalDate.now()) }
    var time by remember { mutableStateOf((start?.toLocalTime() ?: LocalTime.now()).format(hourFmt)) }
    var zones by remember { mutableStateOf(original?.zones?.split(',')?.filter { it.isNotBlank() }.orEmpty().toSet()) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parsedTime = runCatching { LocalTime.parse(time.trim().padStart(5, '0')) }.getOrNull()
    val mins = minutes.toIntOrNull() ?: 0
    DetailSheet(onDismiss) {
        Text(if (original == null) "Nuova sessione di recupero" else "Modifica sessione", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Tipo", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        TypeChips(vm.recoveryTypes(), setOf(type)) { type = it; other = "" }
        GlassField(other, { other = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Un altro tipo (es. Sauna, Bagno freddo)") }, singleLine = true)
        GlassField(
            minutes, { minutes = it.filter { c -> c.isDigit() }.take(3) }, Modifier.fillMaxWidth().padding(top = 10.dp),
            label = { Text("Durata in minuti") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Text("Quando", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(day.format(dayFmt), color = C.text) }
            GlassField(time, { time = it.filter { c -> c.isDigit() || c == ':' }.take(5) }, Modifier.weight(0.6f), label = { Text("Ora") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Text("Zone coinvolte (se non ne scegli, vale per tutto il corpo)", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        ZonePicker(zones, { z -> zones = if (z in zones) zones - z else zones + z })
        GlassField(notes, { notes = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Note (facoltative)") })
        Button(
            onClick = {
                val startMs = day.atTime(parsedTime!!).atZone(zone).toInstant().toEpochMilli()
                val chosen = other.trim().ifBlank { type }
                val ok = if (original == null) vm.addRecovery(chosen, startMs, mins, zones.toList(), notes)
                else vm.updateRecovery(original.copy(type = chosen, durationMin = mins, startMs = startMs, zones = zones.joinToString(","), notes = notes.trim()))
                if (ok) onDismiss()
            },
            enabled = parsedTime != null && mins in 1..600,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
        if (original != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Elimina la sessione", color = C.bad) }
    }
    if (pickDate) DateDialog(day, { day = it }) { pickDate = false }
    if (confirmDelete && original != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminare la sessione?") },
            confirmButton = { TextButton(onClick = { vm.deleteRecovery(original.id); confirmDelete = false; onDismiss() }) { Text("Elimina", color = C.bad) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun TimerSetupSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(vm.recoveryFavourites().firstOrNull() ?: vm.recoveryTypes().first()) }
    var minutes by remember { mutableStateOf("10") }
    var zones by remember { mutableStateOf(emptySet<String>()) }
    val mins = minutes.toIntOrNull() ?: 0
    DetailSheet(onDismiss) {
        Text("Avvia il timer", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Tipo", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        TypeChips(vm.recoveryTypes(), setOf(type)) { type = it }
        GlassField(
            minutes, { minutes = it.filter { c -> c.isDigit() }.take(2) }, Modifier.fillMaxWidth().padding(top = 10.dp),
            label = { Text("Durata in minuti (1-60)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Text("Zone (facoltative)", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        ZonePicker(zones, { z -> zones = if (z in zones) zones - z else zones + z })
        Button(
            onClick = { if (vm.startSimpleTimer(type, mins, zones.toList())) onDismiss() },
            enabled = mins in 1..60,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Avvia", fontWeight = FontWeight.Bold) }
    }
}

/** Card in Oggi: proposta di recupero tra i preferiti, solo al mattino e se non l'hai già fatta. */
@Composable
fun RecoveryTipCard(vm: MainViewModel) {
    if (java.time.LocalTime.now().hour >= 12 || vm.selectedDate != null) return
    val tip = vm.todayAdvice()?.tip ?: return
    val today = java.time.LocalDate.now()
    if (vm.recoverySessions.any { java.time.Instant.ofEpochMilli(it.startMs).atZone(ZoneId.systemDefault()).toLocalDate() == today }) return
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Recupero consigliato", color = C.dim, fontSize = 12.sp)
        Text(tip.text.removePrefix("Se ti va: ").replaceFirstChar { it.uppercase() }, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Button(
            onClick = { vm.startTip(tip) },
            modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Avvia", fontWeight = FontWeight.Bold) }
    }
}
