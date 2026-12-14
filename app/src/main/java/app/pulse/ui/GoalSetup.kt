package app.pulse.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.GoalCalc
import app.pulse.data.ProfileValidation
import app.pulse.data.QuietHours
import app.pulse.data.SetupInput
import app.pulse.data.SetupResult
import app.pulse.data.WhoCats
import app.pulse.data.WhoItem

private const val LAST = 5

private fun fmt1(v: Float) = "%.1f".format(v).replace(',', '.').removeSuffix(".0")

/** Le domande che calcolano gli obiettivi: la prima volta sono obbligatorie, poi si rifanno da Impostazioni. */
@Composable
fun GoalSetupFlow(vm: MainViewModel, pad: androidx.compose.ui.unit.Dp = 20.dp, onFinished: () -> Unit) {
    val p = vm.prefs
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var sex by rememberSaveable { mutableStateOf(p.sex) }
    var age by rememberSaveable { mutableStateOf(p.age.toString()) }
    var height by rememberSaveable { mutableStateOf(if (p.heightCm > 0) p.heightCm.toString() else "") }
    var weight by rememberSaveable {
        mutableStateOf((vm.latestWeight()?.kg?.toFloat() ?: p.weightKg).takeIf { it > 0f }?.let { fmt1(it) } ?: "")
    }
    var direction by rememberSaveable { mutableStateOf(p.goalDirection) }
    var target by rememberSaveable { mutableStateOf(p.weightGoalKg.takeIf { it > 0f }?.let { fmt1(it) } ?: "") }
    var pace by rememberSaveable { mutableStateOf(p.goalPace) }
    var activity by rememberSaveable { mutableStateOf(p.activityLevel) }
    var sessions by rememberSaveable { mutableIntStateOf(p.sessionsPerWeek) }
    var bed by rememberSaveable { mutableIntStateOf(p.bedtimeMinute) }
    var wake by rememberSaveable { mutableIntStateOf(p.wakeMinute) }
    var who by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    var askCoach by rememberSaveable { mutableStateOf(true) }

    val ageV = ProfileValidation.age(age)
    val heightV = ProfileValidation.heightCm(height)
    val weightV = ProfileValidation.weightKg(weight)
    val targetV = ProfileValidation.weightKg(target)
    val sleepHours = ((wake - bed + 1440) % 1440) / 60f
    val targetOk = direction == "maintain" ||
        (targetV != null && weightV != null && (if (direction == "lose") targetV < weightV else targetV > weightV))
    val pageOk = when (page) {
        0 -> ageV != null && heightV != null && weightV != null
        1 -> targetOk
        else -> true
    }
    val input: SetupInput? = if (ageV != null && heightV != null && weightV != null && targetOk) {
        SetupInput(sex, ageV, heightV, weightV, direction, if (direction == "maintain") weightV else targetV ?: weightV, pace, activity, sessions, sleepHours)
    } else null

    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column(Modifier.fillMaxWidth().padding(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Passo ${page + 1} di ${LAST + 1}", color = C.dim, fontSize = 12.sp)
        when (page) {
            0 -> {
                Title("Su di te", "Servono a calcolare quante calorie ti servono davvero.")
                Text("Sesso", color = C.dim, fontSize = 13.sp)
                ChipRow(listOf("female" to "Donna", "male" to "Uomo", "unspecified" to "Preferisco non dirlo"), sex) { sex = it }
                GlassField(age, { age = it.filter(Char::isDigit).take(3) }, label = { Text("Età") }, singleLine = true, keyboardOptions = num,
                    isError = age.isNotBlank() && ageV == null, modifier = Modifier.fillMaxWidth())
                GlassField(height, { height = it.filter(Char::isDigit).take(3) }, label = { Text("Altezza (cm)") }, singleLine = true, keyboardOptions = num,
                    isError = height.isNotBlank() && heightV == null, modifier = Modifier.fillMaxWidth())
                GlassField(weight, { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) }, label = { Text("Peso attuale (kg)") }, singleLine = true, keyboardOptions = dec,
                    isError = weight.isNotBlank() && weightV == null, modifier = Modifier.fillMaxWidth())
            }
            1 -> {
                Title("Il tuo obiettivo", "Cosa vuoi ottenere?")
                ChipRow(listOf("lose" to "Perdere peso", "maintain" to "Mantenere", "gain" to "Mettere massa"), direction) {
                    direction = it
                    if (it != "maintain" && weightV != null && (targetV == null || (it == "lose" && targetV >= weightV) || (it == "gain" && targetV <= weightV))) {
                        target = fmt1(GoalCalc.suggestedTarget(it, weightV))
                    }
                }
                if (direction != "maintain") {
                    GlassField(target, { target = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) }, label = { Text("Peso obiettivo (kg)") }, singleLine = true, keyboardOptions = dec,
                        isError = target.isNotBlank() && !targetOk,
                        supportingText = { if (!targetOk) Text(if (direction == "lose") "Deve essere sotto il peso attuale" else "Deve essere sopra il peso attuale") },
                        modifier = Modifier.fillMaxWidth())
                    Text("Ritmo", color = C.dim, fontSize = 13.sp)
                    ChipRow(listOf("slow" to "Lento", "normal" to "Normale", "fast" to "Veloce"), pace) { pace = it }
                    val d = GoalCalc.dailyDelta(direction, pace)
                    Text(
                        "${if (d > 0) "+" else "−"}${kotlin.math.abs(d)} kcal al giorno rispetto al fabbisogno, circa ${"%.2f".format(kotlin.math.abs(d) * 7 / 7700.0).replace('.', ',')} kg a settimana.",
                        color = C.dim, fontSize = 12.sp,
                    )
                }
            }
            2 -> {
                Title("Quanto ti muovi", "Fuori dagli allenamenti, nella giornata normale.")
                ChipRow(listOf("low" to "Poco: seduto", "mid" to "Medio: in piedi", "high" to "Tanto: lavoro fisico"), activity) { activity = it }
                Text("Allenamenti a settimana", color = C.dim, fontSize = 13.sp)
                ChipRow((0..7).map { it.toString() to it.toString() }, sessions.toString()) { sessions = it.toInt() }
                Text("Il dettaglio di sport e giorni lo scrivi in \"Chi sei\".", color = C.dim, fontSize = 12.sp)
            }
            3 -> {
                Title("Il tuo sonno", "A che ora dormi di solito?")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { TimePickerDialog(context, { _, h, m -> bed = h * 60 + m }, bed / 60, bed % 60, true).show() }, modifier = Modifier.weight(1f)) {
                        Text("A letto ${QuietHours.format(bed)}", color = C.text)
                    }
                    OutlinedButton(onClick = { TimePickerDialog(context, { _, h, m -> wake = h * 60 + m }, wake / 60, wake % 60, true).show() }, modifier = Modifier.weight(1f)) {
                        Text("Sveglia ${QuietHours.format(wake)}", color = C.text)
                    }
                }
                Text("Dormi circa ${fmt1(sleepHours)} ore a notte.", color = C.dim, fontSize = 13.sp)
            }
            4 -> {
                Title("Chi sei (facoltativo)", "Il Coach tiene sempre presente quello che scrivi qui, in ogni chat. Una voce per riga o separate da «;».")
                val hints = mapOf(
                    "sport" to "es. Basket, 3 allenamenti a settimana",
                    "mezzi" to "es. Palestra sotto casa; manubri a casa",
                    "quando" to "es. Lun, mer, ven dopo le 18",
                    "lavoro" to "es. Scatto e gambe; spalla destra",
                    "impegni" to "es. Lavoro lun-ven 9-18",
                )
                WhoCats.all.forEach { (key, name) ->
                    GlassField(who[key].orEmpty(), { v -> who = who + (key to v) }, label = { Text(name) }, placeholder = { Text(hints[key].orEmpty()) }, modifier = Modifier.fillMaxWidth())
                }
                Text("Puoi cambiarlo quando vuoi in Impostazioni → Chi sei, e il Coach lo aggiorna mentre parlate.", color = C.dim, fontSize = 12.sp)
            }
            else -> {
                val computed: SetupResult? = remember(input, p.adaptiveGoals) { input?.let { GoalCalc.compute(it, includeSessions = !p.adaptiveGoals) } }
                if (computed == null) {
                    Title("I tuoi obiettivi", "Torna indietro e completa i dati.")
                } else {
                    ResultStep(vm, computed, askCoach, { askCoach = it }) { final ->
                        input?.let { vm.applySetup(it, final, bed, wake, who, askCoach) }
                        page = 0
                        onFinished()
                    }
                }
            }
        }
        if (page < LAST) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (page > 0) OutlinedButton(onClick = { page-- }) { Text("Indietro", color = C.text) }
                Button(onClick = { page++ }, enabled = pageOk, modifier = Modifier.weight(1f)) { Text("Avanti") }
            }
        } else {
            OutlinedButton(onClick = { page-- }) { Text("Indietro", color = C.text) }
        }
    }
}

@Composable
private fun Title(title: String, sub: String) {
    Text(title, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    Text(sub, color = C.dim, fontSize = 14.sp)
}

@Composable
private fun ResultStep(vm: MainViewModel, r: SetupResult, askCoach: Boolean, onAsk: (Boolean) -> Unit, onConfirm: (SetupResult) -> Unit) {
    var kcal by remember(r) { mutableStateOf(r.kcal.toString()) }
    var protein by remember(r) { mutableStateOf(r.protein.toString()) }
    var carbs by remember(r) { mutableStateOf(r.carbs.toString()) }
    var fat by remember(r) { mutableStateOf(r.fat.toString()) }
    var sleep by remember(r) { mutableStateOf(fmt1(r.sleepH)) }
    var water by remember(r) { mutableStateOf(r.waterMl.toString()) }
    var targetKg by remember(r) { mutableStateOf(fmt1(r.targetKg)) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    Title("I tuoi obiettivi", "Calcolati con formule fisse dai tuoi dati. Correggili se vuoi.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassField(kcal, { kcal = it.filter(Char::isDigit).take(5) }, label = { Text("Calorie") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
        GlassField(targetKg, { targetKg = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) }, label = { Text("Peso obiettivo") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassField(protein, { protein = it.filter(Char::isDigit).take(4) }, label = { Text("Proteine g") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
        GlassField(carbs, { carbs = it.filter(Char::isDigit).take(4) }, label = { Text("Carboidrati g") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
        GlassField(fat, { fat = it.filter(Char::isDigit).take(4) }, label = { Text("Grassi g") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassField(sleep, { sleep = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(4) }, label = { Text("Sonno (ore)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.weight(1f))
        GlassField(water, { water = it.filter(Char::isDigit).take(5) }, label = { Text("Acqua (ml)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
    }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        r.notes.forEach { Text(it, color = C.dim, fontSize = 12.sp) }
        Text("Sono stime di partenza, non una prescrizione medica: con condizioni di salute particolari chiedi al tuo medico.", color = C.dim, fontSize = 12.sp)
    }
    if (vm.prefs.keyEntries.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Chiedi al Coach di commentarli", color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(checked = askCoach, onCheckedChange = onAsk)
        }
    }
    Button(
        onClick = {
            fun f(s: String, d: Float) = s.replace(',', '.').toFloatOrNull()?.takeIf { it > 0f } ?: d
            onConfirm(
                r.copy(
                    kcal = kcal.toIntOrNull()?.takeIf { it in 800..8000 } ?: r.kcal,
                    protein = protein.toIntOrNull() ?: r.protein, carbs = carbs.toIntOrNull() ?: r.carbs, fat = fat.toIntOrNull() ?: r.fat,
                    sleepH = f(sleep, r.sleepH).coerceIn(4f, 12f), waterMl = water.toIntOrNull()?.takeIf { it in 500..8000 } ?: r.waterMl,
                    targetKg = f(targetKg, r.targetKg),
                ),
            )
        },
        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
    ) { Text("Conferma e inizia", fontWeight = FontWeight.Bold) }
}

// ---------------------------------------------------------------- Chi sei (Impostazioni)

@Composable
internal fun WhoPage(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val items = vm.prefs.who
    var editing by remember { mutableStateOf<WhoItem?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }
    PageColumn {
        Text(
            "Il Coach tiene sempre presente questa lista, in ogni chat. Si aggiorna anche mentre parli con lui: ti avvisa e puoi annullare.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        WhoCats.all.forEach { (key, name) ->
            Text(name.uppercase(), color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
                items.filter { it.cat == key }.forEach { it0 ->
                    Row(Modifier.fillMaxWidth().clickable { editing = it0 }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it0.text, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                        IconButton(onClick = { vm.removeWho(it0.id) }) { Icon(Icons.Filled.Delete, "Togli", tint = C.dim) }
                    }
                    CategoryDivider()
                }
                Row(Modifier.fillMaxWidth().clickable { adding = key }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, tint = C.accent)
                    Text("Aggiungi", color = C.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    adding?.let { cat -> WhoSheet(WhoCats.title(cat), "", { adding = null }) { vm.addWho(cat, it) } }
    editing?.let { it0 -> WhoSheet(WhoCats.title(it0.cat), it0.text, { editing = null }) { vm.updateWho(it0.id, null, it) } }
}

@Composable
private fun WhoSheet(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    DetailSheet(onDismiss) {
        Text(title, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        GlassField(text, { text = it }, label = { Text("Cosa deve sapere il Coach") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { onSave(text); onDismiss() }, enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
    }
}
