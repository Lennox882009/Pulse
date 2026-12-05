package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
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

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PCard(Modifier.cascade(0)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Ring(
                    progress = kcal.toFloat() / vm.prefs.kcalGoal.coerceAtLeast(1),
                    color = C.warn,
                    diameter = 100.dp,
                    stroke = 10.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$kcal", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("kcal", color = C.dim, fontSize = 11.sp)
                    }
                }
                Column(Modifier.padding(start = 20.dp)) {
                    Text("Oggi", color = C.dim, fontSize = 13.sp)
                    Text(
                        "${(vm.prefs.kcalGoal - kcal).coerceAtLeast(0)} kcal rimaste",
                        color = C.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Obiettivo ${vm.prefs.kcalGoal} kcal", color = C.dim, fontSize = 13.sp)
                }
            }
        }
        PCard(Modifier.cascade(1)) {
            LabeledBar("Proteine", p, vm.prefs.proteinGoal, C.recovery, "g")
            LabeledBar("Carboidrati", c, vm.prefs.carbsGoal, C.strain, "g")
            LabeledBar("Grassi", f, vm.prefs.fatGoal, C.sleep, "g")
        }
        Button(
            onClick = { showSearch = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text("Cerca o scansiona", modifier = Modifier.padding(start = 8.dp))
        }
        TextButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = C.accent)
            Text("Inserisci a mano", color = C.accent, modifier = Modifier.padding(start = 8.dp))
        }
        SectionTitle("Pasti di oggi")
        if (today.isEmpty()) {
            Text("Ancora nessun pasto registrato.", color = C.dim, fontSize = 14.sp)
        }
        today.forEach { e ->
            PCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "${e.kcal} kcal  ·  P ${e.protein}  C ${e.carbs}  G ${e.fat}",
                            color = C.dim,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = { vm.removeFood(e.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Elimina", tint = C.dim)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
