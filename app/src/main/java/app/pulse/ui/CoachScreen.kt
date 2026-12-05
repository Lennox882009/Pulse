package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.input.KeyboardType
import app.pulse.MainViewModel
import app.pulse.data.MealProposal

private val suggestions = listOf(
    "Come sto oggi?",
    "Come dovrei allenarmi oggi?",
    "Come posso dormire meglio?",
    "Cosa mangio per recuperare?",
)

@Composable
fun CoachScreen(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val hasKey = vm.prefs.geminiKey.isNotBlank()

    LaunchedEffect(vm.chat.size, vm.sending) {
        if (vm.chat.isNotEmpty()) listState.animateScrollToItem(vm.chat.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (!hasKey) {
            PCard(Modifier.padding(16.dp)) {
                Text("Serve una chiave Gemini (gratuita)", color = C.text, fontSize = 15.sp)
                Text(
                    "Creala su aistudio.google.com/apikey e incollala in Impostazioni (icona ingranaggio).",
                    color = C.dim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (vm.chat.isEmpty()) {
            Column(
                Modifier.weight(1f).padding(16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Chiedi al tuo coach", color = C.text, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(
                    "Ha accesso ai tuoi punteggi di oggi, agli allenamenti e ai pasti registrati.",
                    color = C.dim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                suggestions.forEachIndexed { i, s ->
                    Box(
                        Modifier
                            .cascade(i)
                            .padding(vertical = 4.dp)
                            .fillMaxWidth()
                            .pressScale { vm.send(s) }
                            .glass(RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) { Text(s, color = C.text, fontSize = 15.sp) }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(vm.chat.toList()) { msgIndex, msg ->
                    val mine = msg.role == "user"
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                        ) {
                            Box(
                                Modifier
                                    .cascade(0)
                                    .fillMaxWidth(0.85f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        when {
                                            msg.error -> C.bad.copy(alpha = 0.25f)
                                            mine -> C.accent
                                            else -> C.card
                                        },
                                    )
                                    .padding(12.dp),
                            ) {
                                Text(
                                    markdownText(msg.text),
                                    color = if (mine && !msg.error) C.onAccent else C.text,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                        msg.meals.forEachIndexed { mealIndex, meal ->
                            MealCard(meal) { edited -> vm.logCoachMeal(msgIndex, mealIndex, edited) }
                        }
                    }
                }
                if (vm.sending) {
                    item { Text("Il coach sta scrivendo...", color = C.dim, fontSize = 13.sp) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Scrivi un messaggio") },
                maxLines = 4,
            )
            IconButton(
                onClick = {
                    vm.send(input)
                    input = ""
                },
                enabled = !vm.sending,
                modifier = Modifier.padding(start = 8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(C.accent),
            ) {
                Icon(Icons.Filled.Send, contentDescription = "Invia", tint = C.onAccent)
            }
        }
    }
}

/** Card di un pasto proposto dal coach: si registra con un tocco, oppure si apre per correggere i valori. */
@Composable
private fun MealCard(meal: MealProposal, onLog: (MealProposal) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth(0.85f)
            .cascade(1)
            .glass(RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(meal.name, color = C.text, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(
                    "${meal.kcal} kcal · P ${meal.protein} · C ${meal.carbs} · G ${meal.fat}",
                    color = C.dim,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!meal.saved) {
                IconButton(onClick = { editing = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Modifica", tint = C.dim)
                }
            }
        }
        if (meal.saved) {
            Text("Registrato in Cibo ✓", color = C.recovery, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        } else {
            Button(
                onClick = { onLog(meal) },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("Registra", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
        }
    }
    if (editing) MealEditSheet(meal, { editing = false }) { edited ->
        editing = false
        onLog(edited)
    }
}

@Composable
private fun MealEditSheet(meal: MealProposal, onDismiss: () -> Unit, onSave: (MealProposal) -> Unit) {
    var name by remember { mutableStateOf(meal.name) }
    var kcal by remember { mutableStateOf(meal.kcal.toString()) }
    var prot by remember { mutableStateOf(meal.protein.toString()) }
    var carb by remember { mutableStateOf(meal.carbs.toString()) }
    var fat by remember { mutableStateOf(meal.fat.toString()) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    DetailSheet(onDismiss) {
        Text("Controlla il pasto", color = C.text, fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text("Sono stime del coach: correggile se serve.", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
            GlassField(kcal, { kcal = it.filter(Char::isDigit) }, label = { Text("Calorie (kcal)") }, singleLine = true, keyboardOptions = num)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassField(prot, { prot = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Prot. g") }, singleLine = true, keyboardOptions = num)
                GlassField(carb, { carb = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Carb. g") }, singleLine = true, keyboardOptions = num)
                GlassField(fat, { fat = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Grassi g") }, singleLine = true, keyboardOptions = num)
            }
        }
        Button(
            onClick = {
                onSave(
                    meal.copy(
                        name = name.trim().ifBlank { "Pasto" },
                        kcal = kcal.toIntOrNull() ?: 0,
                        protein = prot.toIntOrNull() ?: 0,
                        carbs = carb.toIntOrNull() ?: 0,
                        fat = fat.toIntOrNull() ?: 0,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Registra", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
    }
}
