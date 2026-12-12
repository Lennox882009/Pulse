package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.WorkoutFormats
import app.pulse.data.WorkoutItem
import app.pulse.data.WorkoutKind
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun kindColor(k: WorkoutKind?): Color = k?.color?.let { Color(it) } ?: C.dim

/** Etichetta colorata con il tipo di un allenamento. */
@Composable
fun KindTag(k: WorkoutKind) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(kindColor(k).copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(kindColor(k)))
        Text(k.label, color = C.text, fontSize = 12.sp)
    }
}

/** I tipi come tasti da toccare; [selected] è quello attuale. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KindChips(kinds: List<WorkoutKind>, selected: String?, withNone: Boolean = true, onPick: (String?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        kinds.forEach { k ->
            val on = k.name == selected
            Text(
                k.label, color = if (on) C.onAccent else C.text, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) C.accent else C.dim.copy(alpha = 0.16f))
                    .clickable { onPick(k.name) }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        if (withNone) Text(
            "Nessuno", color = C.dim, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(C.dim.copy(alpha = 0.10f)).clickable { onPick(null) }.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

private val askFmt = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ITALIAN).withZone(ZoneId.systemDefault())

/** "Che allenamento era?" per le sessioni di cui non so il tipo: la risposta insegna a Pulse. */
@Composable
fun KindQuestionCards(vm: MainViewModel, all: List<WorkoutItem>) {
    val q = vm.kindQuestions(all).take(3)
    if (q.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        q.forEach { w ->
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Che allenamento era?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("${w.title} · ${askFmt.format(w.start)}", color = C.dim, fontSize = 13.sp)
                KindChips(vm.workoutKinds, null) { vm.assignKind(w, it) }
            }
        }
        Text("Dalla tua risposta imparo l'orario (e il titolo, se non è ambiguo) per la volta dopo.", color = C.dim, fontSize = 11.sp)
    }
}

/** Nel dettaglio di un allenamento: tipo attuale e possibilità di cambiarlo. */
@Composable
fun KindPicker(vm: MainViewModel, w: WorkoutItem) {
    if (vm.workoutKinds.isEmpty()) return
    val cur = vm.kindOf(w)
    Text("Tipo", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
    KindChips(vm.workoutKinds, cur?.name) { vm.assignKind(w, it) }
}

/** Impostazioni: i tipi di allenamento creati dall'utente. */
@Composable
fun KindsSettings(vm: MainViewModel) {
    var editing by remember { mutableStateOf<WorkoutKind?>(null) }
    var adding by remember { mutableStateOf(false) }
    SectionTitle("Tipi di allenamento")
    Text(
        "Dividi gli allenamenti per tipo, anche dentro lo stesso sport (per esempio Basket · Dr2 e Basket · U17). Il tipo si capisce dal titolo; se non so quale sia te lo chiedo e imparo.",
        color = C.dim, fontSize = 12.sp,
    )
    if (vm.workoutKinds.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card)) {
        vm.workoutKinds.forEachIndexed { i, k ->
            if (i > 0) CategoryDivider()
            Row(Modifier.fillMaxWidth().clickable { editing = k }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(kindColor(k)))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(k.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (k.words.isNotEmpty()) Text(k.words.joinToString(", "), color = C.dim, fontSize = 12.sp)
                }
            }
        }
    }
    Button(
        onClick = { adding = true },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
    ) { Text("Aggiungi un tipo", fontWeight = FontWeight.Bold) }
    if (adding) KindSheet(vm, null) { adding = false }
    editing?.let { k -> KindSheet(vm, k) { editing = null } }
}

@Composable
private fun KindSheet(vm: MainViewModel, original: WorkoutKind?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var sport by remember { mutableStateOf(original?.sport.orEmpty()) }
    var words by remember { mutableStateOf(original?.words?.joinToString(", ").orEmpty()) }
    var color by remember { mutableStateOf(original?.color) }
    DetailSheet(onDismiss) {
        Text(if (original == null) "Nuovo tipo" else "Tipo di allenamento", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        GlassField(name, { name = it }, label = { Text("Nome (es. Dr2, Palestra)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        GlassField(sport, { sport = it }, label = { Text("Sport (es. Basket) — facoltativo") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        GlassField(words, { words = it }, label = { Text("Parole nel titolo (separate da virgola)") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Text("Colore", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(C.card).clickable { color = null }, contentAlignment = Alignment.Center) {
                Text(if (color == null) "✓" else "–", color = C.text, fontSize = 14.sp)
            }
            WorkoutFormats.palette.forEach { (_, argb) ->
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color(argb)).clickable { color = argb }, contentAlignment = Alignment.Center) {
                    if (color == argb) Text("✓", color = Color.White, fontSize = 14.sp)
                }
            }
        }
        Text("Con due tipi dello stesso sport (es. Dr2 e U17) il titolo \"Basket\" da solo non basta: uso le parole, poi gli orari che mi confermi.", color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        Button(
            onClick = {
                val k = WorkoutKind(name.trim(), sport.trim(), words.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }, color)
                vm.saveWorkoutKinds(vm.workoutKinds.filterNot { it.name.equals(original?.name ?: k.name, true) } + k)
                onDismiss()
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
        if (original != null) TextButton(
            onClick = { vm.saveWorkoutKinds(vm.workoutKinds.filterNot { it.name.equals(original.name, true) }); onDismiss() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Elimina il tipo", color = C.bad) }
    }
}
