package app.pulse.ui

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.SleepPlanner
import app.pulse.data.WakeSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

private fun pickTime(context: Context, initial: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> onPick(h * 60 + m) }, initial / 60, initial % 60, true).show()
}

private fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.ITALIAN)

private fun wakeDayWord(date: LocalDate): String = if (date == LocalDate.now()) "oggi" else "domani"

/** Spiega da dove viene l'orario della mattina [date]. */
private fun wakeStatus(s: WakeSchedule, date: LocalDate): String = when {
    s.isOverridden(date) && s.overrideMin == null -> "Saltata solo per ${wakeDayWord(date)}: Pulse calcola l'orario da sé."
    s.isOverridden(date) -> "Cambiata solo per ${wakeDayWord(date)}."
    s.weekly(date) != null -> "Programmata per il ${dayName(date.dayOfWeek)}."
    else -> "Il ${dayName(date.dayOfWeek)} non è programmato: Pulse calcola l'orario da sé."
}

/** Il tasto che apre la scelta della sveglia, uguale in Sonno e in Oggi. */
@Composable
fun WakeButton(vm: MainViewModel, onClick: () -> Unit) {
    val date = vm.nextWakeDate()
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) {
        Text(
            if (vm.wakeSchedule.wakeFor(date) != null) "Cambia la sveglia di ${wakeDayWord(date)}" else "Imposta la sveglia di ${wakeDayWord(date)}",
            color = C.text,
        )
    }
}

/** La mattina che arriva: scegliere l'orario, saltarla o tornare al solito. */
@Composable
fun WakeSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val date = vm.nextWakeDate()
    val s = vm.wakeSchedule
    val current = s.wakeFor(date)
    val word = wakeDayWord(date)
    DetailSheet(onDismiss) {
        Text("Sveglia di $word", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("${dayName(date.dayOfWeek)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, Locale.ITALIAN)}", color = C.dim, fontSize = 13.sp)
        Text(current?.let { SleepPlanner.fmt(it) } ?: "Nessun orario", color = C.text, fontSize = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 10.dp))
        Text(wakeStatus(s, date), color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { pickTime(context, current ?: vm.prefs.wakeMinute) { vm.changeWakeSchedule(vm.wakeSchedule.withOverride(date, it)); onDismiss() } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("Scegli l'orario di $word", fontWeight = FontWeight.Bold) }
            if (current != null) OutlinedButton(
                onClick = { vm.changeWakeSchedule(vm.wakeSchedule.withOverride(date, null)); onDismiss() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
            ) { Text("Salta $word", color = C.text) }
            if (s.isOverridden(date)) OutlinedButton(
                onClick = { vm.changeWakeSchedule(vm.wakeSchedule.withoutOverride()); onDismiss() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
            ) { Text(s.weekly(date)?.let { "Torna al solito: ${SleepPlanner.fmt(it)}" } ?: "Torna al calcolo automatico", color = C.text) }
        }
        SheetNote("Non suona nessuna sveglia: l'orario serve solo a calcolare quando andare a letto. Quello che scegli vale anche se il calendario ha un impegno prima.")
        TextButton(onClick = { onDismiss(); vm.settingsRequest = "wake" }) { Text("Programma i giorni della settimana", color = C.accent) }
    }
}

/** La sera in Oggi: a che ora andare a letto e per quale sveglia. */
@Composable
fun TonightTodayCard(vm: MainViewModel) {
    val hour = LocalTime.now().hour
    if (hour in 4..16) return
    LaunchedEffect(Unit) { vm.loadSleepPlan() }
    val p = vm.sleepPlan() ?: return
    var changing by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(C.sleep.copy(alpha = if (C.isLight) 0.14f else 0.22f).compositeOver(C.card))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Stanotte", color = C.text.copy(alpha = 0.8f), fontSize = 13.sp)
        Text("A letto entro le ${SleepPlanner.fmt(p.bedtimeMin)}", color = C.text, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black)
        Text("Sveglia alle ${SleepPlanner.fmt(p.wakeMin)} (${p.wakeReason})", color = C.text, fontSize = 14.sp)
        WakeButton(vm) { changing = true }
    }
    if (changing) WakeSheet(vm) { changing = false }
}

/** Impostazioni → Sveglia: la mattina che arriva e la programmazione della settimana. */
@Composable
fun WakePage(vm: MainViewModel) {
    val context = LocalContext.current
    var changing by remember { mutableStateOf(false) }
    val s = vm.wakeSchedule
    val date = vm.nextWakeDate()
    PageColumn {
        Text("Non suona nessuna sveglia. Questi orari servono a dirti quando andare a letto, e valgono anche se il calendario ha un impegno prima.", color = C.dim, fontSize = 13.sp)
        SectionTitle("Solo ${wakeDayWord(date)}")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.wakeFor(date)?.let { SleepPlanner.fmt(it) } ?: "Nessun orario", color = C.text, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text(wakeStatus(s, date), color = C.dim, fontSize = 13.sp)
            WakeButton(vm) { changing = true }
        }
        SectionTitle("Ogni settimana")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
            DayOfWeek.values().forEach { day ->
                val min = s.week.getOrNull(day.value - 1)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(dayName(day).replaceFirstChar { it.uppercase() }, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (min != null) {
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(C.text.copy(alpha = 0.08f))
                                .clickable { pickTime(context, min) { vm.changeWakeSchedule(vm.wakeSchedule.withDays(listOf(day), it)) } }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text(SleepPlanner.fmt(min), color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    } else {
                        Text("Automatica", color = C.dim, fontSize = 13.sp)
                    }
                    PulseSwitch(
                        checked = min != null,
                        onCheckedChange = { on ->
                            val usual = s.week.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: vm.prefs.wakeMinute
                            vm.changeWakeSchedule(vm.wakeSchedule.withDays(listOf(day), if (on) usual else null))
                        },
                    )
                }
            }
        }
        val monday = s.week.firstOrNull()
        if (monday != null && s.week.take(5).any { it != monday }) OutlinedButton(
            onClick = { vm.changeWakeSchedule(vm.wakeSchedule.withDays(DayOfWeek.values().take(5), monday)) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        ) { Text("Usa ${SleepPlanner.fmt(monday)} da lunedì a venerdì", color = C.text) }
        Text("\"Automatica\": Pulse parte dall'ora a cui ti sei svegliato e anticipa se in calendario hai presto un impegno.", color = C.dim, fontSize = 12.sp)
    }
    if (changing) WakeSheet(vm) { changing = false }
}
