package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ExerciseHistory
import app.pulse.data.Hevy
import app.pulse.data.HevyStats
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

private fun kg(v: Double) = Hevy.fmtKg(Math.round(v * 2) / 2.0) + " kg"
private fun vol(v: Double) = if (v >= 10_000) "%.1f t".format(v / 1000) else "%,.0f kg".format(v)

/** Scheda nello Sport: serie per muscolo e accesso agli esercizi. */
@Composable
fun HevyOverviewCard(vm: MainViewModel) {
    val workouts = vm.hevyWorkouts
    if (workouts.isEmpty()) return
    var days by remember { mutableStateOf(7) }
    var list by remember { mutableStateOf(false) }
    var muscle by remember { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    val sets = remember(workouts, vm.hevyTemplates, days) { HevyStats.muscleSets(workouts, vm.hevyTemplates, today.minusDays(days - 1L), today) }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Pesi · serie per muscolo", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { list = true }) { Text("Esercizi", color = C.accent, fontSize = 13.sp) }
        }
        PillSelector(listOf("7 giorni", "4 settimane"), if (days == 7) 0 else 1, { days = if (it == 0) 7 else 28 })
        if (sets.isEmpty()) Text("Nessuna serie in questo periodo.", color = C.dim, fontSize = 13.sp)
        else {
            val max = sets.values.max()
            sets.entries.sortedByDescending { it.value }.forEach { (m, n) ->
                Row(Modifier.fillMaxWidth().clickable { muscle = m }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Hevy.muscleName(m), color = C.text, fontSize = 13.sp, modifier = Modifier.width(120.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.dim.copy(alpha = 0.18f))) {
                        Box(Modifier.fillMaxWidth((n / max).toFloat().coerceIn(0.04f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.strain))
                    }
                    Text(if (n == Math.floor(n)) n.toInt().toString() else "%.1f".format(n), color = C.dim, fontSize = 12.sp, modifier = Modifier.width(40.dp).padding(start = 8.dp))
                }
            }
            Text("Il muscolo principale conta per intero, i secondari per metà. Tocca un muscolo per vedere l'andamento.", color = C.dim, fontSize = 11.sp)
        }
    }
    if (list) HevyExerciseList(vm) { list = false }
    muscle?.let { m ->
        val daily = remember(workouts, vm.hevyTemplates, m) { HevyStats.muscleDaily(workouts, vm.hevyTemplates, m) }
        HistoryExplorer(
            "Serie · ${Hevy.muscleName(m)}", C.strain, fullSeries(daily.keys.minOrNull(), today, daily),
            fmt = { v -> if (v == Math.floor(v)) "${v.toInt()} serie" else "%.1f serie".format(v) },
            sum = true, initialScale = 1, onDismiss = { muscle = null },
        )
    }
}

/** Elenco degli esercizi fatti con i pesi, con ricerca; ogni esercizio apre il suo dettaglio. */
@Composable
private fun HevyExerciseList(vm: MainViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val all = remember(vm.hevyWorkouts) { HevyStats.histories(vm.hevyWorkouts) }
    DetailSheet(onDismiss) {
        val sel = all.firstOrNull { it.key == open }
        if (sel != null) {
            TextButton(onClick = { open = null }) { Text("← Tutti gli esercizi", color = C.accent, fontSize = 13.sp) }
            ExerciseDetail(vm, sel)
        } else {
            SheetHeader("Esercizi", all.size.toString(), C.strain, "con i pesi, da Hevy")
            GlassField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = { Text("Cerca esercizio") }, singleLine = true)
            val shown = all.filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
            if (shown.isEmpty()) Text("Nessun esercizio trovato.", color = C.dim, fontSize = 13.sp)
            shown.forEach { h ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(RoundedCornerShape(16.dp)).clickable { open = h.key }.padding(14.dp)) {
                    Text(h.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    val t = vm.hevyTemplates[h.templateId]
                    val parts = listOfNotNull(
                        t?.primary?.takeIf { it.isNotBlank() }?.let { Hevy.muscleName(it) },
                        h.bestE1rm?.let { "1RM ${kg(it.value)}" },
                        "${h.sessions.size} sedute",
                        "ultima ${dayFmt.format(h.last.date)}",
                    )
                    Text(parts.joinToString(" · "), color = C.dim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ExerciseDetail(vm: MainViewModel, h: ExerciseHistory) {
    var chart by remember { mutableStateOf<Int?>(null) }
    var shown by remember { mutableStateOf(10) }
    val tpl = vm.hevyTemplates[h.templateId]
    SheetHeader(
        h.title, h.bestE1rm?.let { kg(it.value) } ?: h.heaviest?.let { kg(it.value) } ?: "—", C.strain,
        (if (h.bestE1rm != null) "1RM stimato migliore" else "peso massimo") +
            (tpl?.let { t -> " · " + (listOf(t.primary) + t.secondary).filter { it.isNotBlank() }.joinToString(", ") { Hevy.muscleName(it) } } ?: ""),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (h.bestE1rm != null) TextButton(onClick = { chart = 0 }) { Text("1RM ⤢", color = C.accent, fontSize = 13.sp) }
        if (h.heaviest != null) TextButton(onClick = { chart = 1 }) { Text("Peso max ⤢", color = C.accent, fontSize = 13.sp) }
        TextButton(onClick = { chart = 2 }) { Text("Volume ⤢", color = C.accent, fontSize = 13.sp) }
    }
    SectionTitle("Record")
    DataList {
        DataRow("1RM stimato", h.bestE1rm?.let { kg(it.value) + " · " + dayFmt.format(it.date) } ?: "--")
        RowDivider()
        DataRow("Peso più alto", h.heaviest?.let { kg(it.value) + (if (it.detail.isNotBlank()) " (${it.detail})" else "") + " · " + dayFmt.format(it.date) } ?: "--")
        RowDivider()
        DataRow("Volume in una seduta", h.bestVolume?.let { vol(it.value) + " · " + dayFmt.format(it.date) } ?: "--")
        RowDivider()
        DataRow("Sedute · serie totali", "${h.sessions.size} · ${h.totalSets}")
    }
    SectionTitle("Sedute")
    DataList {
        val rows = h.sessions.asReversed()
        rows.take(shown).forEachIndexed { i, s ->
            if (i > 0) RowDivider()
            DataRow(
                dayFmt.format(s.date),
                (s.bestSet?.let { Hevy.describe(it) } ?: "${s.reps} rip.") + " · ${s.sets} serie · " + vol(s.volume),
            )
        }
    }
    if (h.sessions.size > shown) TextButton(onClick = { shown += 20 }) { Text("Mostra altre (${h.sessions.size - shown})", color = C.accent, fontSize = 13.sp) }
    SheetNote("Il 1RM è stimato con la formula di Epley (peso × (1 + ripetizioni/30)) dalle serie fino a 12 ripetizioni; il riscaldamento non conta.")
    chart?.let { c ->
        val today = LocalDate.now()
        val by = HashMap<LocalDate, Double?>()
        h.sessions.forEach { s ->
            val v = when (c) { 0 -> s.bestE1rm; 1 -> s.topWeight; else -> s.volume.takeIf { it > 0 } } ?: return@forEach
            val old = by[s.date]
            by[s.date] = if (old == null) v else if (c == 2) old + v else maxOf(old, v)
        }
        HistoryExplorer(
            h.title + " · " + when (c) { 0 -> "1RM stimato"; 1 -> "peso massimo"; else -> "volume" },
            C.strain, fullSeries(h.sessions.first().date, today, by),
            fmt = if (c == 2) { v -> vol(v) } else { v -> kg(v) },
            bars = c == 2, sum = c == 2, initialScale = 1, onDismiss = { chart = null },
        )
    }
}
