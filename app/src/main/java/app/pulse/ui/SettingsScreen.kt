@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onDone: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onRequestBackgroundPermission: () -> Unit,
    onRequestHistoryPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
) {
    val p = vm.prefs
    var age by remember { mutableStateOf(p.age.toString()) }
    var maxHr by remember { mutableStateOf(p.maxHrOverride?.toString().orEmpty()) }
    var sleep by remember { mutableStateOf(p.sleepTargetH.toString()) }
    var kcal by remember { mutableStateOf(p.kcalGoal.toString()) }
    var prot by remember { mutableStateOf(p.proteinGoal.toString()) }
    var carb by remember { mutableStateOf(p.carbsGoal.toString()) }
    var fat by remember { mutableStateOf(p.fatGoal.toString()) }
    var key by remember { mutableStateOf(p.geminiKey) }
    var model by remember { mutableStateOf(p.geminiModel) }
    var calendarEnabled by remember { mutableStateOf(p.calendarEnabled) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val syncPrefs = remember { context.getSharedPreferences("pulse_sync", android.content.Context.MODE_PRIVATE) }
    val lastSync = syncPrefs.getLong("last_success_ms", 0L)
    val lastError = syncPrefs.getString("last_error", null)
    val changedRecords = syncPrefs.getInt("last_change_count", 0)
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionTitle("Aspetto")
        PCard {
            Text("Modo", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = if (C.isLight) 0.06f else 0.28f))
                    .padding(4.dp),
            ) {
                ThemeModes.all.forEach { (key, label) ->
                    val on = vm.themeMode == key
                    val fill by androidx.compose.animation.animateColorAsState(
                        if (on) C.accent else Color.Transparent,
                        label = "modeFill",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(fill)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                            ) { vm.changeTheme(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (on) C.onAccent else C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nero AMOLED", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Solo nel modo scuro, per risparmiare batteria", color = C.dim, fontSize = 12.sp)
                }
                androidx.compose.material3.Switch(checked = vm.amoled, onCheckedChange = { vm.changeAmoled(it) })
            }
        }
        PCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Colore del tema", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(Accents.byKey(vm.accentKey).label, color = C.dim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Accents.all.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    rowItems.forEach { acc ->
                        val on = vm.accentKey == acc.key
                        val fill = if (C.isLight) acc.lightFill else acc.darkFill
                        val ring by androidx.compose.animation.core.animateFloatAsState(
                            if (on) 1f else 0f,
                            androidx.compose.animation.core.spring(dampingRatio = 0.6f),
                            label = "swatch",
                        )
                        Column(
                            Modifier.weight(1f).pressScale { vm.changeAccent(acc.key) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(52.dp)
                                    .graphicsLayer {
                                        scaleX = 1f + 0.08f * ring
                                        scaleY = 1f + 0.08f * ring
                                    }
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(fill.copy(alpha = 0.75f), fill)))
                                    .then(if (on) Modifier.border(3.dp, C.text, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (on) Text("✓", color = acc.onFill, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(acc.label, color = if (on) C.text else C.dim, fontSize = 11.sp)
                        }
                    }
                }
            }
            Text(
                "Cambia lo sfondo a sfumature, la barra, i pulsanti e le evidenziazioni. I colori dei punteggi (verde, giallo, rosso) restano fissi, perché hanno un significato.",
                color = C.dim,
                fontSize = 12.sp,
            )
        }

        SectionTitle("Profilo")
        GlassField(age, { age = it.filter(Char::isDigit) }, label = { Text("Eta") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
        Text("Per impostazione predefinita uso Tanaka (208 - 0,7 × età). Puoi lasciare vuoto o inserire un valore misurato.", color = C.dim, fontSize = 12.sp)
        GlassField(maxHr, { maxHr = it.filter(Char::isDigit) }, label = { Text("FC massima manuale (bpm, facoltativa)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Automatica: ${p.maxHr}") })
        GlassField(sleep, { sleep = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Obiettivo sonno (ore)") }, singleLine = true, keyboardOptions = dec, modifier = Modifier.fillMaxWidth())

        OutlinedButton(onClick = { vm.restartOnboarding(); onDone() }) {
            Text("Modifica profilo e rivedi la guida", color = C.text)
        }

        SectionTitle("Obiettivi nutrizione")
        GlassField(kcal, { kcal = it.filter(Char::isDigit) }, label = { Text("Calorie (kcal)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
        GlassField(prot, { prot = it.filter(Char::isDigit) }, label = { Text("Proteine (g)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
        GlassField(carb, { carb = it.filter(Char::isDigit) }, label = { Text("Carboidrati (g)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
        GlassField(fat, { fat = it.filter(Char::isDigit) }, label = { Text("Grassi (g)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())

        SectionTitle("Sincronizzazione Health Connect")
        Text(
            "Pulse aggiorna i dati quando apri l’app. Se il dispositivo supporta la lettura in background, puoi autorizzare anche un aggiornamento periodico; Health Connect mostrerà il permesso separato.",
            color = C.dim,
            fontSize = 12.sp,
        )
        Text(
            if (lastSync > 0L) {
                val time = java.time.Instant.ofEpochMilli(lastSync)
                    .atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"))
                "Ultimo aggiornamento in background: $time · modifiche Health Connect: $changedRecords"
            } else {
                "Nessun aggiornamento in background riuscito."
            },
            color = C.dim,
            fontSize = 12.sp,
        )
        lastError?.let {
            Text("Ultimo errore tecnico: $it", color = C.warn, fontSize = 12.sp)
        }
        OutlinedButton(
            onClick = onRequestBackgroundPermission,
            enabled = vm.backgroundReadFeatureAvailable(),
        ) {
            Text(if (vm.backgroundReadFeatureAvailable()) "Consenti aggiornamenti in background" else "Funzione non disponibile su questo dispositivo", color = C.text)
        }

        SectionTitle("Diagnostica")
        var diag by remember { mutableStateOf<String?>(null) }
        var diagBusy by remember { mutableStateOf(false) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        Text(
            "Un riepilogo tecnico (solo conteggi e stati, nessun dato personale) da incollare in chat se qualcosa non funziona.",
            color = C.dim,
            fontSize = 12.sp,
        )
        OutlinedButton(
            onClick = {
                diagBusy = true
                scope.launch {
                    diag = vm.diagnosticsText()
                    diagBusy = false
                }
            },
            enabled = !diagBusy,
        ) { Text(if (diagBusy) "Raccolgo i dati…" else "Prepara diagnostica", color = C.text) }
        diag?.let { text ->
            PCard {
                Text(text, color = C.text, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(text)) }) {
                    Text("Copia", color = C.text)
                }
            }
        }

        SectionTitle("Storico")
        Text(
            "Pulse importa i giorni passati da Health Connect (dal più recente) per riempire grafici e medie. " +
                "Per leggere oltre 30 giorni indietro serve un permesso dedicato.",
            color = C.dim,
            fontSize = 12.sp,
        )
        vm.importProgress?.let { pr ->
            androidx.compose.material3.LinearProgressIndicator(
                progress = { pr.fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (vm.importRunning) "Importazione: ${pr.doneDays} di ${pr.totalDays} giorni"
                else if (pr.doneDays >= pr.totalDays) "Storico importato: ${pr.totalDays} giorni"
                else "Importati ${pr.doneDays} di ${pr.totalDays} giorni",
                color = C.dim,
                fontSize = 12.sp,
            )
        }
        vm.importError?.let { Text("Importazione interrotta: $it", color = C.warn, fontSize = 12.sp) }
        OutlinedButton(
            onClick = onRequestHistoryPermission,
            enabled = vm.historyReadFeatureAvailable(),
        ) {
            Text(if (vm.historyReadFeatureAvailable()) "Consenti lettura oltre 30 giorni" else "Non disponibile su questo dispositivo", color = C.text)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 90, 180, 365).forEach { d ->
                OutlinedButton(onClick = { vm.restartHistoryImport(d) }, enabled = !vm.importRunning) {
                    Text("$d g", color = C.text)
                }
            }
        }

        SectionTitle("Calendario (facoltativo)")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Mostra i prossimi eventi", color = C.text, modifier = Modifier.weight(1f))
            Switch(checked = calendarEnabled, onCheckedChange = { calendarEnabled = it })
        }
        Text(
            "Se attivi questa opzione, Pulse chiederà il permesso di sola lettura e mostrerà fino a 10 eventi delle prossime 24 ore. Non modifica né invia il calendario.",
            color = C.dim,
            fontSize = 12.sp,
        )

        SectionTitle("Carico di allenamento")
        @Suppress("UNUSED_VARIABLE") val loadRev = vm.settingsRev
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                if (p.loadWarnPct == 0) "Avviso aumento rapido: disattivato" else "Avvisa se il carico sale oltre +${p.loadWarnPct} %",
                color = C.text, modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { vm.setLoadWarn((p.loadWarnPct - 10).coerceAtLeast(0)) }) { Text("−", color = C.text) }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { vm.setLoadWarn((p.loadWarnPct + 10).coerceAtMost(200)) }) { Text("+", color = C.text) }
        }
        Text(
            "Il carico è la somma degli sforzi degli ultimi 7 giorni, confrontata con la media delle 3 settimane prima. 0 = nessun avviso.",
            color = C.dim, fontSize = 12.sp,
        )

        SectionTitle("Notifiche di voto")
        @Suppress("UNUSED_VARIABLE") val nrev = vm.notifRev
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Dopo ogni allenamento", color = C.text, modifier = Modifier.weight(1f))
            Switch(checked = p.notifyWorkout, onCheckedChange = { vm.setNotifications(workout = it); if (it) onRequestNotificationPermission() })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Domanda del mattino", color = C.text, modifier = Modifier.weight(1f))
            Switch(checked = p.notifyMorning, onCheckedChange = { vm.setNotifications(morning = it); if (it) onRequestNotificationPermission() })
        }
        fun pick(current: Int, onPicked: (Int) -> Unit) {
            android.app.TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, true).show()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pick(p.morningMinute) { vm.setNotifications(morningMin = it) } }, modifier = Modifier.weight(1f)) {
                Text("Mattina ${app.pulse.data.QuietHours.format(p.morningMinute)}", color = C.text, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { pick(p.quietStartMinute) { vm.setNotifications(quietStart = it) } }, modifier = Modifier.weight(1f)) {
                Text("Silenzio da ${app.pulse.data.QuietHours.format(p.quietStartMinute)}", color = C.text, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { pick(p.quietEndMinute) { vm.setNotifications(quietEnd = it) } }, modifier = Modifier.weight(1f)) {
                Text("a ${app.pulse.data.QuietHours.format(p.quietEndMinute)}", color = C.text, fontSize = 13.sp)
            }
        }
        Text(
            "Pulse controlla in background ogni ~15 minuti: circa 10 minuti dopo la fine di un allenamento ti chiede com'è andato, con i tasti da 1 a 5 direttamente nella notifica. Nelle ore di silenzio non arriva nulla. Per gli allenamenti serve il permesso di lettura in background di Health Connect.",
            color = C.dim,
            fontSize = 12.sp,
        )

        SectionTitle("Calibrazione personale")
        val cal = vm.calibration
        Text(
            "Voti sugli allenamenti: ${cal.workoutCount} · voti del mattino: ${cal.morningCount}. " +
                "Sforzo ×${"%.2f".format(cal.strainFactor)} · recupero ${if (cal.recoveryShift >= 0) "+" else ""}${cal.recoveryShift}. " +
                if (cal.isDefault) "Scala standard: più voti dai, più Pulse si adatta a te." else "I valori mostrati sono già adattati a te; il calcolo standard resta nel dettaglio.",
            color = C.dim,
            fontSize = 12.sp,
        )
        var confirmReset by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { confirmReset = true }, enabled = cal.workoutCount + cal.morningCount > 0) { Text("Azzera calibrazione", color = C.text) }
        if (confirmReset) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmReset = false },
                containerColor = C.sheet,
                title = { Text("Azzerare la calibrazione?", color = C.text) },
                text = { Text("Cancella tutti i voti e torna alla scala standard.", color = C.dim) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.resetCalibration(); confirmReset = false }) { Text("Azzera", color = C.warn) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmReset = false }) { Text("Annulla", color = C.dim) } },
            )
        }

        SectionTitle("Coach AI (Gemini)")
        Text(
            "Crea una chiave gratuita su aistudio.google.com/apikey. Con il piano gratuito Google puo usare i messaggi per migliorare i suoi prodotti: non scrivere dati che non vuoi condividere.",
            color = C.dim,
            fontSize = 12.sp,
        )
        GlassField(
            key,
            { key = it },
            label = { Text("API key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        GlassField(model, { model = it }, label = { Text("Modello") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { vm.clearChat() }) { Text("Cancella chat", color = C.text) }

        saveError?.let { Text(it, color = C.warn, fontSize = 13.sp) }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val saved = vm.saveSettings(
                    age = age.toIntOrNull()?.coerceIn(10, 100) ?: 30,
                    maxHr = maxHr.toIntOrNull()?.takeIf { it in 100..240 },
                    sleepH = sleep.toFloatOrNull()?.coerceIn(3f, 14f) ?: 8f,
                    kcal = kcal.toIntOrNull() ?: 2200,
                    protein = prot.toIntOrNull() ?: 150,
                    carbs = carb.toIntOrNull() ?: 250,
                    fat = fat.toIntOrNull() ?: 70,
                    key = key,
                    model = model,
                    calendarEnabled = calendarEnabled,
                )
                if (saved) {
                    saveError = null
                    if (calendarEnabled && !vm.hasCalendarPermission()) onRequestCalendarPermission()
                    onDone()
                } else {
                    saveError = "Impossibile cifrare la chiave Gemini su questo dispositivo. La chiave non è stata modificata."
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva") }
        Spacer(Modifier.height(16.dp))
    }
}
