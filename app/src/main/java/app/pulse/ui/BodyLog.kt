package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ChartMath
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
private fun kgText(v: Double) = "%.1f".format(v).replace('.', ',')
private fun String.toNum(): Double? = trim().replace(',', '.').toDoubleOrNull()

/** Sezione di Cibo con acqua, caffeina e peso: ogni scheda si apre in un foglio con i dettagli. */
@Composable
fun BodySection(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var sheet by remember { mutableStateOf<String?>(null) }
    val water = vm.waterToday()
    val caffeine = vm.caffeineToday()
    val weight = vm.latestWeight()
    val weekAgo = vm.weights.lastOrNull { it.date <= LocalDate.now().minusDays(6).toString() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Acqua, caffeina e peso", "tocca per i dettagli")
        BodyCard(
            "Acqua", water.toFloat(), { "${it.toInt()} ml" }, " / ${vm.prefs.waterGoalMl} ml",
            water.toFloat() / vm.prefs.waterGoalMl.coerceAtLeast(1), C.accent, { sheet = "acqua" },
        ) {
            Button(
                onClick = { vm.addIntake("acqua", 250, "Acqua") },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("+250 ml", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
        BodyCard(
            "Caffeina", caffeine.toFloat(), { "${it.toInt()} mg" }, " / ${vm.prefs.caffeineLimitMg} mg",
            caffeine.toFloat() / vm.prefs.caffeineLimitMg.coerceAtLeast(1),
            if (caffeine > vm.prefs.caffeineLimitMg) C.bad else C.strain, { sheet = "caffeina" },
        )
        BodyCard(
            "Peso", weight?.kg?.toFloat(), { "${kgText(it.toDouble())} kg" },
            if (vm.prefs.weightGoalKg > 0f) " / obiettivo ${kgText(vm.prefs.weightGoalKg.toDouble())} kg" else "",
            null, C.recovery, { sheet = "peso" },
            caption = if (weight != null && weekAgo != null) {
                val d = weight.kg - weekAgo.kg
                (if (d > 0) "▲ " else if (d < 0) "▼ " else "") + "${kgText(kotlin.math.abs(d))} kg in 7 giorni"
            } else if (weight == null) "Tocca per registrare il primo peso" else null,
        )
    }
    when (sheet) {
        "acqua" -> WaterSheet(vm) { sheet = null }
        "caffeina" -> CaffeineSheet(vm) { sheet = null }
        "peso" -> WeightSheet(vm) { sheet = null }
    }
}

@Composable
private fun BodyCard(
    title: String,
    value: Float?,
    format: (Float) -> String,
    suffix: String,
    fraction: Float?,
    color: Color,
    onClick: () -> Unit,
    caption: String? = null,
    action: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(onClick)
            .glass(RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = C.dim, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    val shown = value?.let { rememberSpringValue(it, "body-num-$title") }
                    Text(shown?.let(format) ?: "--", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.popOn(value))
                    if (suffix.isNotEmpty()) Text(suffix, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
            action?.invoke(this)
        }
        if (fraction != null) AnimatedBar(fraction, color, "body-$title", Modifier.padding(top = 10.dp), height = 5.dp)
        if (caption != null) Text(caption, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun EntryRow(label: String, value: String, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.text.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Elimina", tint = C.dim) }
    }
}

@Composable
private fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

private val numberKeys = KeyboardOptions(keyboardType = KeyboardType.Decimal)

@Composable
private fun WaterSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf(vm.prefs.waterGoalMl.toString()) }
    DetailSheet(onDismiss) {
        SheetHeader("Acqua oggi", "${vm.waterToday()} ml", C.accent, "obiettivo ${vm.prefs.waterGoalMl} ml")
        AnimatedBar(vm.waterToday().toFloat() / vm.prefs.waterGoalMl.coerceAtLeast(1), C.accent, "water-sheet", height = 8.dp)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(200, 330, 500).forEach { ml ->
                PrimaryButton("+$ml", Modifier.weight(1f)) { vm.addIntake("acqua", ml, "Acqua") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(custom, { custom = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Altra quantità (ml)") }, singleLine = true, keyboardOptions = numberKeys)
            TextButton(onClick = {
                custom.toIntOrNull()?.let { vm.addIntake("acqua", it, "Acqua") }
                custom = ""
            }) { Text("Aggiungi", color = C.accent) }
        }
        val entries = vm.intakeToday("acqua")
        if (entries.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            DataList {
                entries.forEachIndexed { i, e ->
                    if (i > 0) RowDivider()
                    EntryRow(timeFmt.format(Instant.ofEpochMilli(e.time)), "${e.amount} ml") { vm.removeIntake(e.id) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(goal, { goal = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Obiettivo (ml)") }, singleLine = true, keyboardOptions = numberKeys)
            TextButton(onClick = { goal.toIntOrNull()?.let { vm.setWaterGoal(it) } }) { Text("Salva", color = C.accent) }
        }
    }
}

private class Drink(val name: String, val mg: Int)

@Composable
private fun CaffeineSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    val drinks = listOf(Drink("Espresso", 80), Drink("Caffè americano", 120), Drink("Tè", 40), Drink("Cola", 35), Drink("Energy drink", 80))
    val total = vm.caffeineToday()
    DetailSheet(onDismiss) {
        SheetHeader("Caffeina oggi", "$total mg", if (total > vm.prefs.caffeineLimitMg) C.bad else C.strain, "massimo consigliato ${vm.prefs.caffeineLimitMg} mg")
        AnimatedBar(total.toFloat() / vm.prefs.caffeineLimitMg.coerceAtLeast(1), if (total > vm.prefs.caffeineLimitMg) C.bad else C.strain, "caffeine-sheet", height = 8.dp)
        Spacer(Modifier.height(16.dp))
        DataList {
            drinks.forEachIndexed { i, d ->
                if (i > 0) RowDivider()
                DataRow(d.name, "${d.mg} mg", "+", C.accent) { vm.addIntake("caffeina", d.mg, d.name) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(custom, { custom = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Altra quantità (mg)") }, singleLine = true, keyboardOptions = numberKeys)
            TextButton(onClick = {
                custom.toIntOrNull()?.let { vm.addIntake("caffeina", it, "Caffeina") }
                custom = ""
            }) { Text("Aggiungi", color = C.accent) }
        }
        val entries = vm.intakeToday("caffeina")
        if (entries.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            DataList {
                entries.forEachIndexed { i, e ->
                    if (i > 0) RowDivider()
                    EntryRow("${timeFmt.format(Instant.ofEpochMilli(e.time))} · ${e.label}", "${e.amount} mg") { vm.removeIntake(e.id) }
                }
            }
        }
        SheetNote("I valori sono medie indicative: la caffeina vera cambia con la preparazione. Oltre 400 mg al giorno è in genere sconsigliato.")
    }
}

private val rangeOptions = listOf(7, 30, 90, -1)

@Composable
private fun WeightSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(vm.latestWeight()?.kg?.let { kgText(it) } ?: "") }
    var goal by remember { mutableStateOf(vm.prefs.weightGoalKg.takeIf { it > 0f }?.let { kgText(it.toDouble()) } ?: "") }
    var picked by remember { mutableIntStateOf(30) }
    var offset by remember { mutableIntStateOf(0) }
    var explore by remember { mutableStateOf(false) }
    val latest = vm.latestWeight()
    val today = LocalDate.now()
    val byDate = remember(vm.weights) { vm.weights.associate { LocalDate.parse(it.date) to it.kg } }
    val oldest = byDate.keys.minOrNull()
    val range = if (picked < 0) (oldest?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today).toInt() + 1 }?.coerceAtLeast(7) ?: 30) else picked
    val maxOffset = if (picked < 0) 0 else app.pulse.data.HistoryRange.maxOffset(today, oldest, range)
    val end = app.pulse.data.HistoryRange.windowEnd(today, offset.coerceAtMost(maxOffset), range)
    val series = remember(byDate, range, end) { ChartMath.fillDays(range, end, byDate).map { (d, v) -> ChartPoint(d, v) } }
    val values = series.mapNotNull { it.value }
    DetailSheet(onDismiss) {
        SheetHeader("Peso", latest?.let { "${kgText(it.kg)} kg" } ?: "--", C.recovery, latest?.let { "registrato il ${it.date}" })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(input, { input = it }, Modifier.weight(1f), label = { Text("Peso di oggi (kg)") }, singleLine = true, keyboardOptions = numberKeys)
            PrimaryButton("Salva") { input.toNum()?.let { vm.setWeight(it) } }
        }
        Spacer(Modifier.height(16.dp))
        PillSelector(listOf("7 g", "30 g", "90 g", "Tutto"), rangeOptions.indexOf(picked).coerceAtLeast(0), { picked = rangeOptions[it]; offset = 0 })
        if (picked > 0) PeriodHeader(
            app.pulse.data.HistoryRange.label(end, range, today), canPrev = offset < maxOffset, canNext = offset > 0,
            onPrev = { offset++ }, onNext = { offset-- }, onNow = if (offset > 0) ({ offset = 0 }) else null, onExpand = { explore = true },
        ) else TextButton(onClick = { explore = true }) { Text("Tutto lo storico ⤢", color = C.accent, fontSize = 13.sp) }
        Spacer(Modifier.height(12.dp))
        if (explore) HistoryExplorer("Peso", C.recovery, fullSeries(oldest, today, byDate.mapValues { it.value }), fmt = { "${kgText(it)} kg" }, bars = false, onDismiss = { explore = false })
        if (values.size >= 2) {
            LineChart(series, C.recovery, "weight-$range-$offset", showBand = false, fmt = { kgText(it) })
            Spacer(Modifier.height(12.dp))
            DataList {
                val change = values.last() - values.first()
                DataRow("Variazione nel periodo", "${if (change > 0) "+" else ""}${kgText(change)} kg")
                RowDivider()
                DataRow("Minimo", "${kgText(values.min())} kg")
                RowDivider()
                DataRow("Massimo", "${kgText(values.max())} kg")
                if (vm.prefs.weightGoalKg > 0f) {
                    RowDivider()
                    DataRow("Mancano all'obiettivo", "${kgText(kotlin.math.abs(values.last() - vm.prefs.weightGoalKg))} kg")
                }
            }
        } else {
            Text("Servono almeno due pesi nel periodo per vedere l'andamento.", color = C.dim, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassField(goal, { goal = it }, Modifier.weight(1f), label = { Text("Peso obiettivo (kg, facoltativo)") }, singleLine = true, keyboardOptions = numberKeys)
            TextButton(onClick = { vm.setWeightGoal((goal.toNum() ?: 0.0).toFloat()) }) { Text("Salva", color = C.accent) }
        }
        latest?.let {
            TextButton(onClick = { vm.removeWeight(it.date) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Elimina l'ultimo peso (${it.date})", color = C.bad)
            }
        }
    }
}
