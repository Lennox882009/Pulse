package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ProfileValidation

private const val LAST_PAGE = 3

@Composable
fun OnboardingScreen(vm: MainViewModel) {
    val p = vm.prefs
    var page by rememberSaveable { mutableIntStateOf(0) }
    var age by rememberSaveable { mutableStateOf(p.age.toString()) }
    var sex by rememberSaveable { mutableStateOf(p.sex) }
    var height by rememberSaveable { mutableStateOf(if (p.heightCm > 0) p.heightCm.toString() else "") }
    var weight by rememberSaveable {
        mutableStateOf(if (p.weightKg > 0f) p.weightKg.toString().removeSuffix(".0") else "")
    }
    var goal by rememberSaveable { mutableStateOf(p.goal) }

    val ageOk = ProfileValidation.age(age) != null
    val canFinish = ageOk &&
        ProfileValidation.optionalHeightOk(height) &&
        ProfileValidation.optionalWeightOk(weight)

    fun finish() {
        vm.completeOnboarding(
            age = ProfileValidation.age(age),
            sex = sex,
            heightCm = ProfileValidation.heightCm(height),
            weightKg = ProfileValidation.weightKg(weight),
            goal = goal,
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Pulse", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (page < LAST_PAGE) {
                TextButton(onClick = { page = LAST_PAGE }) { Text("Salta", color = C.dim) }
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                0 -> Info(
                    "Cosa misura Pulse",
                    "Legge da Health Connect sonno, battito a riposo, variabilità cardiaca (HRV), passi e allenamenti, e li trasforma in tre numeri:",
                    listOf(
                        "Recupero: quanto il tuo corpo è pronto oggi.",
                        "Sforzo: quanto carico hai accumulato.",
                        "Sonno: durata e qualità della notte.",
                    ),
                )
                1 -> Info(
                    "Come leggere i punteggi",
                    "Sono stime calcolate da Pulse, non misure mediche, e non sostituiscono il parere di un medico.",
                    listOf(
                        "Nei primi 7 giorni Pulse si calibra sui tuoi valori: i punteggi sono ancora indicativi.",
                        "Il confronto è sempre con la tua media recente, non con quella di altre persone.",
                        "Più dati l'orologio registra, più le stime diventano affidabili.",
                    ),
                )
                2 -> Info(
                    "I tuoi dati",
                    "Tutto resta sul tuo telefono.",
                    listOf(
                        "Pulse non ha un account e non invia i dati a nessun server.",
                        "Solo se attivi il Coach AI, un riassunto dei tuoi dati viene inviato a Gemini con la tua chiave personale.",
                        "Puoi cambiare permessi e impostazioni quando vuoi.",
                    ),
                )
                else -> {
                    Text("Il tuo profilo", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Serve a stimare la frequenza cardiaca massima e a personalizzare i consigli. Altezza e peso sono facoltativi.",
                        color = C.dim,
                        fontSize = 13.sp,
                    )
                    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
                    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    OutlinedTextField(
                        age, { age = it.filter(Char::isDigit) },
                        label = { Text("Età") }, singleLine = true, keyboardOptions = num,
                        isError = age.isNotBlank() && !ageOk,
                        supportingText = { if (age.isNotBlank() && !ageOk) Text("Inserisci un valore tra 10 e 100") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Sesso", color = C.dim, fontSize = 13.sp)
                    ChipRow(
                        listOf("female" to "Donna", "male" to "Uomo", "unspecified" to "Preferisco non dirlo"),
                        sex,
                    ) { sex = it }
                    OutlinedTextField(
                        height, { height = it.filter(Char::isDigit) },
                        label = { Text("Altezza (cm, facoltativa)") }, singleLine = true, keyboardOptions = num,
                        isError = !ProfileValidation.optionalHeightOk(height),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        weight, { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text("Peso (kg, facoltativo)") }, singleLine = true, keyboardOptions = dec,
                        isError = !ProfileValidation.optionalWeightOk(weight),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Obiettivo principale", color = C.dim, fontSize = 13.sp)
                    ChipRow(
                        listOf(
                            "health" to "Salute generale",
                            "performance" to "Prestazioni",
                            "lose" to "Perdere peso",
                            "gain" to "Mettere massa",
                        ),
                        goal,
                    ) { goal = it }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (page > 0) {
                OutlinedButton(onClick = { page-- }) { Text("Indietro", color = C.text) }
            }
            if (page < LAST_PAGE) {
                Button(onClick = { page++ }, modifier = Modifier.weight(1f)) { Text("Avanti") }
            } else {
                Button(onClick = { finish() }, enabled = canFinish, modifier = Modifier.weight(1f)) { Text("Inizia") }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${page + 1} di ${LAST_PAGE + 1}",
            color = C.dim,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Info(title: String, intro: String, points: List<String>) {
    Text(title, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    Text(intro, color = C.dim, fontSize = 15.sp)
    points.forEach { Text("•  $it", color = C.text, fontSize = 15.sp) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (key, label) ->
            FilterChip(selected = selected == key, onClick = { onSelect(key) }, label = { Text(label) })
        }
    }
}
