package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.DeviceCalendar
import app.pulse.data.WorkoutFormat
import app.pulse.data.WorkoutFormats

/** Dove il Coach può scrivere e come scrive i vari tipi di allenamento. */
@Composable
fun CalendarWriteSection(vm: MainViewModel, onRequestPermission: () -> Unit) {
    val rev = vm.settingsRev
    val cals by produceState(emptyList<DeviceCalendar>(), rev, vm.calendarStatus) { value = vm.deviceCalendars() }
    val writable = cals.filter { it.writable }
    var editing by remember { mutableStateOf<WorkoutFormat?>(null) }
    var adding by remember { mutableStateOf(false) }
    val chosen = vm.prefs.calendarWriteId

    SectionTitle("Calendario dove scrivere")
    Text(
        "Il Coach può aggiungere gli allenamenti solo in questo calendario, sempre dopo che confermi la card. Può spostare o eliminare solo gli eventi creati da Pulse.",
        color = C.dim, fontSize = 12.sp,
    )
    Row(Modifier.fillMaxWidth().clickable { vm.setCalendarWrite(-1L) }, verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = chosen < 0 || writable.none { it.id == chosen }, onClick = null, modifier = Modifier.padding(end = 10.dp))
        Text("Nessuno (il Coach non scrive)", color = C.text, modifier = Modifier.padding(vertical = 10.dp))
    }
    writable.groupBy { it.account }.forEach { (account, list) ->
        Text(account.ifBlank { "Sul telefono" }, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        list.forEach { c ->
            Row(Modifier.fillMaxWidth().clickable { vm.setCalendarWrite(c.id) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = chosen == c.id, onClick = null, modifier = Modifier.padding(end = 10.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.color)))
                Text(c.name, color = C.text, modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 10.dp))
            }
        }
    }
    if (chosen >= 0 && !vm.hasCalendarWritePermission()) {
        Text("Manca il permesso di scrittura sul calendario.", color = C.bad, fontSize = 12.sp)
        TextButton(onClick = onRequestPermission) { Text("Concedi il permesso", color = C.accent) }
    }

    SectionTitle("Formati di allenamento")
    Text(
        "Ogni formato dice come scrivere un tipo di allenamento. Se in chat usi una delle sue parole (per esempio “basket”), il Coach lo usa.",
        color = C.dim, fontSize = 12.sp,
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card)) {
        vm.workoutFormats.forEachIndexed { i, f ->
            if (i > 0) CategoryDivider()
            Row(Modifier.fillMaxWidth().clickable { editing = f }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(f.color?.let { Color(it) } ?: C.dim))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(f.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "${f.minutes} min · " + (if (f.reminderMin > 0) "promemoria ${f.reminderMin} min prima" else "senza promemoria") +
                            (if (f.words.isNotEmpty()) " · ${f.words.joinToString(", ")}" else ""),
                        color = C.dim, fontSize = 12.sp,
                    )
                }
            }
        }
    }
    Button(
        onClick = { adding = true },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
    ) { Text("Aggiungi un formato", fontWeight = FontWeight.Bold) }

    if (adding) FormatSheet(vm, null) { adding = false }
    editing?.let { f -> FormatSheet(vm, f) { editing = null } }
}

@Composable
private fun FormatSheet(vm: MainViewModel, original: WorkoutFormat?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var words by remember { mutableStateOf(original?.words?.joinToString(", ").orEmpty()) }
    var minutes by remember { mutableStateOf((original?.minutes ?: 60).toString()) }
    var reminder by remember { mutableStateOf((original?.reminderMin ?: 30).toString()) }
    var color by remember { mutableStateOf(original?.color) }
    DetailSheet(onDismiss) {
        Text(if (original == null) "Nuovo formato" else "Formato", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        GlassField(name, { name = it }, label = { Text("Nome dell'evento (es. Basket)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        GlassField(words, { words = it }, label = { Text("Parole che lo richiamano (separate da virgola)") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, label = { Text("Durata (min)") }, singleLine = true, modifier = Modifier.weight(1f))
            GlassField(reminder, { reminder = it.filter(Char::isDigit).take(4) }, label = { Text("Promemoria (min, 0 = no)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Text("Colore dell'evento", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(C.card).clickable { color = null },
                contentAlignment = Alignment.Center,
            ) { Text(if (color == null) "✓" else "–", color = C.text, fontSize = 14.sp) }
            WorkoutFormats.palette.forEach { (label, argb) ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(argb)).clickable { color = argb },
                    contentAlignment = Alignment.Center,
                ) { if (color == argb) Text("✓", color = Color.White, fontSize = 14.sp) }
            }
        }
        Text("Il primo cerchio usa il colore del calendario.", color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        Button(
            onClick = {
                val f = WorkoutFormat(
                    name.trim(), words.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                    (minutes.toIntOrNull() ?: 60).coerceIn(5, 600), (reminder.toIntOrNull() ?: 0).coerceIn(0, 1440), color,
                )
                vm.saveWorkoutFormats(vm.workoutFormats.filterNot { it.name.equals(original?.name ?: f.name, ignoreCase = true) } + f)
                onDismiss()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
        if (original != null) {
            TextButton(
                onClick = { vm.saveWorkoutFormats(vm.workoutFormats.filterNot { it.name.equals(original.name, ignoreCase = true) }); onDismiss() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Elimina il formato", color = C.bad) }
        }
    }
}

/** Registrazione automatica degli allenamenti trovati nel calendario. */
@Composable
fun CalendarAutoSection(vm: MainViewModel) {
    val p = vm.prefs
    var on by remember { mutableStateOf(p.calendarAuto) }
    var words by remember { mutableStateOf(p.calendarKeywords) }
    var exclude by remember { mutableStateOf(p.calendarExclude) }
    SectionTitle("Allenamenti dal calendario")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Registrali da soli quando finiscono", color = C.text, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = { on = it; vm.setCalendarAuto(auto = it) })
    }
    Text(
        "Un evento con una di queste parole nel titolo diventa un allenamento (tipo, ora e durata dall'evento; battito e calorie dal Fitbit se ci sono) e ti arriva una notifica con Annulla. Se il Fitbit ha già registrato la sessione, non la duplico.",
        color = C.dim, fontSize = 12.sp,
    )
    GlassField(
        words, { words = it; vm.setCalendarAuto(keywords = it) }, Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text("Parole chiave (separate da virgola)") },
        placeholder = { Text(app.pulse.data.CalendarWorkouts.defaultKeywords.joinToString(", ")) },
    )
    Text("Lascia vuoto per usare l'elenco di base qui sopra.", color = C.dim, fontSize = 12.sp)
    GlassField(
        exclude, { exclude = it; vm.setCalendarAuto(exclude = it) }, Modifier.fillMaxWidth().padding(top = 12.dp),
        label = { Text("Da non registrare mai (separate da virgola)") },
        placeholder = { Text("palestra") },
    )
    Text(
        "Un evento con una di queste parole nel titolo non lo registro, anche se contiene una parola chiave (maiuscole e minuscole non contano). Serve per le sedute che arrivano da un'altra app, come la palestra da Hevy: restano nel calendario e i dati vengono solo da lì. Con Hevy collegato parte da «palestra»; lascia vuoto per registrare tutto.",
        color = C.dim, fontSize = 12.sp,
    )
}

/** Calendari mostrati nei widget della schermata Home: scelti a parte, nessuno finché non li spunti. */
@Composable
fun WidgetCalendarSection(vm: MainViewModel, cals: List<DeviceCalendar>) {
    var chosen by remember(cals) { mutableStateOf(vm.prefs.widgetCalendarIds.orEmpty()) }
    SectionTitle("Calendari nei widget")
    Text(
        "I widget della schermata Home mostrano solo i calendari che spunti qui. Sono indipendenti da quelli che legge il Coach.",
        color = C.dim, fontSize = 12.sp,
    )
    cals.groupBy { it.account }.forEach { (account, list) ->
        Text(account.ifBlank { "Sul telefono" }, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        list.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    chosen = if (c.id in chosen) chosen - c.id else chosen + c.id
                    vm.setWidgetCalendars(chosen)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Checkbox(checked = c.id in chosen, onCheckedChange = null, modifier = Modifier.padding(end = 10.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.color)))
                Text(c.name, color = C.text, modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 10.dp))
            }
        }
    }
}
