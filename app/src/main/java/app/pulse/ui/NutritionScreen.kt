package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

@Composable
fun NutritionScreen(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val today = vm.foodToday()
    val kcal = today.sumOf { it.kcal }
    val p = today.sumOf { it.protein }
    val c = today.sumOf { it.carbs }
    val f = today.sumOf { it.fat }
    var showAdd by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var openMeal by remember { mutableStateOf<app.pulse.data.FoodEntry?>(null) }
    var showMacros by remember { mutableStateOf(false) }
    var showKcalHistory by remember { mutableStateOf(false) }
    val dg = vm.dayGoals()
    val goal = dg.kcal.coerceAtLeast(1)

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .pressScale { showMacros = true }
                .glass(RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                val left = rememberSpringValue((goal - kcal).coerceAtLeast(0).toFloat(), "food-left")
                Text("${left.toInt()}", color = C.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(" kcal rimaste", color = C.dim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 5.dp).weight(1f))
                Text("su $goal" + if (dg.bonusKcal > 0) " (+${dg.bonusKcal})" else "", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 5.dp))
            }
            AnimatedBar(kcal.toFloat() / goal, C.accent, "food-kcal-bar", Modifier.padding(top = 10.dp), height = 6.dp)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Macro("Proteine", p, dg.protein, C.recovery, Modifier.weight(1f))
                Macro("Carboidrati", c, dg.carbs, C.strain, Modifier.weight(1f))
                Macro("Grassi", f, dg.fat, C.sleep, Modifier.weight(1f))
            }
        }
        Column(Modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
                onClick = { showSearch = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Text("Cerca o scansiona", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            TextButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = C.accent)
                Text("Inserisci a mano", color = C.accent, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Box(Modifier.animateContentSize()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Pasti di oggi", if (today.isNotEmpty()) "tocca per i dettagli" else null)
                DiaryDayToggles(vm)
                TdeeCard(vm)
                if (today.isEmpty()) {
                    Text("Ancora nessun pasto registrato.", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
                } else {
                    DataList {
                        today.forEachIndexed { i, e ->
                            if (i > 0) RowDivider()
                            DataRow(e.name, "${e.kcal} kcal", "P ${e.protein} · C ${e.carbs} · G ${e.fat}") { openMeal = e }
                        }
                    }
                }
            }
        }
        Box(Modifier) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Storico")
                DataList {
                    DataRow("Calorie giorno per giorno", "${vm.food.map { java.time.Instant.ofEpochMilli(it.time).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }.toSet().size} giorni", "tocca per sfogliare tutto lo storico") { showKcalHistory = true }
                }
            }
        }
        Box(Modifier) { BodySection(vm) }
        Spacer(Modifier.height(12.dp))
    }

    if (showKcalHistory) {
        val zone = java.time.ZoneId.systemDefault()
        val perDay = vm.food.groupBy { java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.sumOf { it.kcal }.toDouble() }
        HistoryExplorer(
            "Calorie", C.accent, fullSeries(perDay.keys.minOrNull(), java.time.LocalDate.now(), perDay),
            fmt = { "%.0f kcal".format(it) }, goal = goal.toDouble(), initialScale = 1, onDismiss = { showKcalHistory = false },
        )
    }

    openMeal?.let { e ->
        DetailSheet({ openMeal = null }) {
            SheetHeader(e.name, "${e.kcal} kcal", C.accent)
            DataList {
                DataRow("Proteine", "${e.protein} g", dot = C.recovery)
                RowDivider()
                DataRow("Carboidrati", "${e.carbs} g", dot = C.strain)
                RowDivider()
                DataRow("Grassi", "${e.fat} g", dot = C.sleep)
            }
            TextButton(
                onClick = {
                    vm.removeFood(e.id)
                    openMeal = null
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = C.bad)
                Text("Elimina pasto", color = C.bad, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
    if (showMacros) {
        DetailSheet({ showMacros = false }) {
            SheetHeader("Oggi", "$kcal kcal", C.accent, "obiettivo $goal kcal")
            LabeledBar("Proteine", p, dg.protein, C.recovery, "g")
            LabeledBar("Carboidrati", c, dg.carbs, C.strain, "g")
            LabeledBar("Grassi", f, dg.fat, C.sleep, "g")
            dg.note?.let { SheetNote(it) }
            SheetNote("Gli obiettivi si cambiano in Impostazioni.")
        }
    }

    if (showSearch) {
        FoodSearchDialog(
            onDismiss = { showSearch = false },
            onSave = { n, k, pr, ca, fa ->
                vm.addFood(n, k, pr, ca, fa)
                showSearch = false
            },
        )
    }
    if (showAdd) {
        AddFoodDialog(
            onDismiss = { showAdd = false },
            onSave = { n, k, pr, ca, fa ->
                vm.addFood(n, k, pr, ca, fa)
                showAdd = false
            },
        )
    }
}

@Composable
private fun Macro(label: String, value: Int, goal: Int, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = C.dim, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$value", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(" / $goal g", color = C.dim, fontSize = 12.sp)
        }
        AnimatedBar(if (goal > 0) value.toFloat() / goal else 0f, color, "macro-$label-$value-$goal", Modifier.padding(top = 6.dp), height = 4.dp)
    }
}

@Composable
private fun AddFoodDialog(onDismiss: () -> Unit, onSave: (String, Int, Int, Int, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var prot by remember { mutableStateOf("") }
    var carb by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.sheet,
        title = { Text("Aggiungi pasto", color = C.text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                GlassField(kcal, { kcal = it.filter(Char::isDigit) }, label = { Text("Calorie (kcal)") }, singleLine = true, keyboardOptions = num)
                GlassField(prot, { prot = it.filter(Char::isDigit) }, label = { Text("Proteine (g)") }, singleLine = true, keyboardOptions = num)
                GlassField(carb, { carb = it.filter(Char::isDigit) }, label = { Text("Carboidrati (g)") }, singleLine = true, keyboardOptions = num)
                GlassField(fat, { fat = it.filter(Char::isDigit) }, label = { Text("Grassi (g)") }, singleLine = true, keyboardOptions = num)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        name.trim().ifBlank { "Pasto" },
                        kcal.toIntOrNull() ?: 0,
                        prot.toIntOrNull() ?: 0,
                        carb.toIntOrNull() ?: 0,
                        fat.toIntOrNull() ?: 0,
                    )
                },
            ) { Text("Salva", color = C.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla", color = C.dim) } },
    )
}


/** Segna la giornata di oggi come completa o incompleta: serve al calcolo del fabbisogno, mai a contare zero calorie. */
@Composable
private fun DiaryDayToggles(vm: MainViewModel) {
    val day = java.time.LocalDate.now()
    val flag = vm.diaryFlag(day)
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Segna giornata come completa", color = C.text, fontSize = 14.sp)
                Text("Ho scritto tutto quello che ho mangiato oggi", color = C.dim, fontSize = 12.sp)
            }
            PulseSwitch(
                checked = flag == app.pulse.data.DiaryStatus.COMPLETE,
                onCheckedChange = { vm.setDiaryFlag(day, if (it) app.pulse.data.DiaryStatus.COMPLETE else null) },
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Giorno incompleto", color = C.text, fontSize = 14.sp)
                Text("Non conta per il fabbisogno osservato", color = C.dim, fontSize = 12.sp)
            }
            PulseSwitch(
                checked = flag == app.pulse.data.DiaryStatus.INCOMPLETE,
                onCheckedChange = { vm.setDiaryFlag(day, if (it) app.pulse.data.DiaryStatus.INCOMPLETE else null) },
            )
        }
    }
}

/** Carta di conferma: il fabbisogno osservato propone un piccolo passo sull'obiettivo; non cambia nulla senza il tocco. */
@Composable
private fun TdeeCard(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val proposal = remember(vm.food, vm.weights, vm.diaryFlags, rev) { vm.tdeeProposal() } ?: return
    var dismissed by remember(proposal) { mutableStateOf(false) }
    if (dismissed) return
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Fabbisogno osservato", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Dal tuo peso e dal diario degli ultimi 28 giorni il fabbisogno risulta circa ${proposal.observed} kcal (ora ${proposal.reference}). " +
                "Propongo di cambiare l'obiettivo di ${"%+d".format(proposal.step)} kcal al giorno.",
            color = C.dim, fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.applyTdeeProposal() }, colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent)) { Text("Applica") }
            TextButton(onClick = { dismissed = true }) { Text("Non ora", color = C.dim) }
        }
    }
}
