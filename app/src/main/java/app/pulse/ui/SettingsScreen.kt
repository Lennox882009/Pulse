@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.pulse.ui

import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.delay


/** Le categorie delle Impostazioni: ogni pagina si salva da sola. */
object SettingsPages {
    val titles = mapOf(
        "profile" to "Profilo", "goals" to "Obiettivi", "training" to "Allenamento", "notifications" to "Notifiche",
        "coach" to "Coach AI", "links" to "Collegamenti e aspetto",
        "keys" to "Chiavi API", "usage" to "Utilizzo", "limits" to "Limiti", "calendar" to "Calendario del Coach",
        "who" to "Chi sei", "setup" to "Calcola obiettivi",
    )
    private val parents = mapOf(
        "keys" to "coach", "usage" to "coach", "limits" to "usage", "calendar" to "coach",
        "who" to "profile", "setup" to "goals",
    )
    /** La pagina a cui si torna con Indietro (null = elenco). */
    fun parent(page: String?): String? = page?.let { parents[it] }
    fun title(page: String?): String = page?.let { titles[it] } ?: "Impostazioni"

    /** La pagina che si apre toccando l'ingranaggio da una schermata (null = elenco generale). */
    fun forTab(tabTitle: String): String? = when (tabTitle) {
        "Sonno", "Salute", "Cibo" -> "goals"
        "Sport" -> "training"
        "Coach" -> "coach"
        else -> null
    }
}

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    page: String?,
    onOpen: (String?) -> Unit,
    onDone: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onRequestBackgroundPermission: () -> Unit,
    onRequestHistoryPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onRequestHealthPermissions: () -> Unit = {},
    onRequestWritePermissions: () -> Unit = {},
) {
    // Le modifiche si salvano subito; i dati si ricalcolano quando si esce dalla pagina.
    androidx.compose.runtime.DisposableEffect(page) { onDispose { if (page != null) vm.refresh() } }
    when (page) {
        null -> SettingsHome(vm, onOpen)
        "who" -> WhoPage(vm)
        "setup" -> Column(Modifier.verticalScroll(rememberScrollState())) { GoalSetupFlow(vm) { onOpen("goals") } }
        "profile" -> ProfilePage(vm, onOpen, onDone)
        "goals" -> GoalsPage(vm, onOpen)
        "training" -> PageColumn { SectionTitle("Carico di allenamento"); LoadContent(vm); SectionTitle("Calibrazione"); CalibrationContent(vm) }
        "notifications" -> NotificationsPage(vm, onRequestNotificationPermission)
        "coach" -> CoachSettingsPage(vm, onOpen)
        "keys" -> KeysPage(vm, onOpen)
        "usage" -> UsagePage(vm, onOpen)
        "limits" -> LimitsPage(vm)
        "calendar" -> CalendarPage(vm, onRequestCalendarPermission)
        "links" -> PageColumn { KindsSettings(vm); HevySettings(vm); GoogleHealthSettings(vm); ReportSettings(vm); BackupSettings(vm); SectionTitle("Aspetto"); LookContent(vm); MonitorSettings(vm); DataContent(vm, onRequestBackgroundPermission, onRequestHistoryPermission, onRequestHealthPermissions, onRequestWritePermissions) }
        else -> SettingsHome(vm, onOpen)
    }
}

@Composable
internal fun PageColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** Piccolo "Salvato" che compare per un istante a ogni modifica. */
@Composable
internal fun SavedPill(rev: Int) {
    var show by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(rev) {
        if (rev > 0) {
            show = true
            delay(1400)
            show = false
        }
    }
    Row(Modifier.fillMaxWidth().height(24.dp), horizontalArrangement = Arrangement.End) {
        AnimatedVisibility(show) {
            Text(
                "Salvato", color = C.recovery, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(C.recovery.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun CategoryRow(color: Color, name: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp).height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(color))
        Column(Modifier.weight(1f)) {
            Text(name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(summary, color = C.dim, fontSize = 12.sp)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = C.dim)
    }
}

@Composable
internal fun CategoryDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(C.line))
}

@Composable
private fun SettingsHome(vm: MainViewModel, onOpen: (String?) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev + vm.notifRev
    val p = vm.prefs
    val context = LocalContext.current
    val sync = remember(rev) { context.getSharedPreferences("pulse_sync", android.content.Context.MODE_PRIVATE).getLong("last_success_ms", 0L) }
    val cal = vm.calibration
    val notifParts = listOfNotNull(
        if (p.notifyWorkout) "dopo l'allenamento" else null,
        if (p.notifyMorning) "mattina" else null,
    )
    val q = app.pulse.data.QuietHours
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    PageColumn {
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            CategoryRow(Color(0xFF4F6BFF), "Profilo", "Età ${p.age} · ${p.heightCm.takeIf { it > 0 }?.let { "$it cm" } ?: "altezza da inserire"} · ${p.who.size} cose che il Coach sa di te") { onOpen("profile") }
            CategoryDivider()
            CategoryRow(Color(0xFF2BB673), "Obiettivi", "${p.kcalGoal} kcal · sonno ${"%.0f".format(p.sleepTargetH)} h · acqua ${"%.1f".format(p.waterGoalMl / 1000.0)} L") { onOpen("goals") }
            CategoryDivider()
            CategoryRow(
                Color(0xFFFF7A45), "Allenamento",
                (if (p.loadWarnPct == 0) "Avviso carico disattivato" else "Avviso carico oltre +${p.loadWarnPct} %") + " · ${cal.workoutCount} voti · sforzo ×${"%.2f".format(cal.strainFactor)}",
            ) { onOpen("training") }
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            CategoryRow(
                Color(0xFFB05CFF), "Notifiche",
                (if (notifParts.isEmpty()) "Disattivate" else notifParts.joinToString(", ").replaceFirstChar { it.uppercase() }) +
                    " · silenzio ${q.format(p.quietStartMinute).take(2)}–${q.format(p.quietEndMinute).take(2)}",
            ) { onOpen("notifications") }
            CategoryDivider()
            CategoryRow(Color(0xFF8B92FF), "Coach AI", (p.models.firstOrNull()?.label ?: "—") + " · " + p.keyEntries.size.let { if (it == 0) "nessuna chiave" else if (it == 1) "1 chiave" else "$it chiavi" } + " · calendario " + if (p.calendarEnabled) "attivo" else "spento") { onOpen("coach") }
            CategoryDivider()
            CategoryRow(
                Color(0xFF6C7A89), "Collegamenti e aspetto",
                "Health Connect · " + (if (sync > 0L) "ultimo sync " + java.time.Instant.ofEpochMilli(sync).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) else "nessun sync in background") +
                    " · tema ${(ThemeModes.all.firstOrNull { it.first == vm.themeMode }?.second ?: "Automatico").lowercase()}",
            ) { onOpen("links") }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Pulse $version · le modifiche si salvano da sole",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun ProfilePage(vm: MainViewModel, onOpen: (String?) -> Unit, onDone: () -> Unit) {
    val p = vm.prefs
    val context = LocalContext.current
    var sex by remember { mutableStateOf(p.sex) }
    var age by remember { mutableStateOf(p.age.toString()) }
    var height by remember { mutableStateOf(if (p.heightCm > 0) p.heightCm.toString() else "") }
    var maxHr by remember { mutableStateOf(p.maxHrOverride?.toString().orEmpty()) }
    var activity by remember { mutableStateOf(p.activityLevel) }
    var sessions by remember { mutableStateOf(p.sessionsPerWeek) }
    var bed by remember { mutableStateOf(p.bedtimeMinute) }
    var wake by remember { mutableStateOf(p.wakeMinute) }
    var rev by remember { mutableStateOf(0) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    fun saved() { vm.settingsChanged(); rev++ }
    PageColumn {
        SavedPill(rev)
        Text("SU DI TE", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sesso", color = C.dim, fontSize = 13.sp)
            ChipRow(listOf("female" to "Donna", "male" to "Uomo", "unspecified" to "Preferisco non dirlo"), sex) { sex = it; p.sex = it; saved() }
            GlassField(age, {
                age = it.filter(Char::isDigit).take(3)
                age.toIntOrNull()?.takeIf { v -> v in 10..100 }?.let { v -> p.age = v; saved() }
            }, label = { Text("Età") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
            GlassField(height, {
                height = it.filter(Char::isDigit).take(3)
                height.toIntOrNull()?.takeIf { v -> v in 100..250 }?.let { v -> p.heightCm = v; saved() }
            }, label = { Text("Altezza (cm)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth())
            GlassField(maxHr, {
                maxHr = it.filter(Char::isDigit).take(3)
                if (maxHr.isBlank()) { p.maxHrOverride = null; saved() }
                else maxHr.toIntOrNull()?.takeIf { v -> v in 100..240 }?.let { v -> p.maxHrOverride = v; saved() }
            }, label = { Text("FC massima manuale (bpm, facoltativa)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Automatica: ${p.maxHr}") })
            Text("Per impostazione predefinita uso Tanaka (208 - 0,7 × età). Puoi lasciare vuoto o inserire un valore misurato.", color = C.dim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text("VITA DI TUTTI I GIORNI", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Quanto ti muovi fuori dagli allenamenti", color = C.dim, fontSize = 13.sp)
            ChipRow(listOf("low" to "Poco: seduto", "mid" to "Medio: in piedi", "high" to "Tanto: lavoro fisico"), activity) { activity = it; p.activityLevel = it; saved() }
            Text("Allenamenti a settimana", color = C.dim, fontSize = 13.sp)
            ChipRow((0..7).map { it.toString() to it.toString() }, sessions.toString()) { sessions = it.toInt(); p.sessionsPerWeek = sessions; saved() }
            Text("Sonno", color = C.dim, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { android.app.TimePickerDialog(context, { _, h, m -> bed = h * 60 + m; p.bedtimeMinute = bed; saved() }, bed / 60, bed % 60, true).show() }, modifier = Modifier.weight(1f)) {
                    Text("A letto ${app.pulse.data.QuietHours.format(bed)}", color = C.text)
                }
                OutlinedButton(onClick = { android.app.TimePickerDialog(context, { _, h, m -> wake = h * 60 + m; p.wakeMinute = wake; saved() }, wake / 60, wake % 60, true).show() }, modifier = Modifier.weight(1f)) {
                    Text("Sveglia ${app.pulse.data.QuietHours.format(wake)}", color = C.text)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            CategoryRow(Color(0xFFEF5DA8), "Chi sei", p.who.size.let { if (it == 0) "Sport, impegni, cosa vuoi migliorare" else "$it cose che il Coach sa di te" }) { onOpen("who") }
        }
        OutlinedButton(onClick = { vm.restartOnboarding(); onDone() }) {
            Text("Rivedi la guida iniziale", color = C.text)
        }
    }
}

@Composable
private fun GoalsPage(vm: MainViewModel, onOpen: (String?) -> Unit) {
    val p = vm.prefs
    var kcal by remember { mutableStateOf(p.kcalGoal.toString()) }
    var prot by remember { mutableStateOf(p.proteinGoal.toString()) }
    var carb by remember { mutableStateOf(p.carbsGoal.toString()) }
    var fat by remember { mutableStateOf(p.fatGoal.toString()) }
    var sleep by remember { mutableStateOf(p.sleepTargetH.toString().removeSuffix(".0")) }
    var water by remember { mutableStateOf(p.waterGoalMl.toString()) }
    var caf by remember { mutableStateOf(p.caffeineLimitMg.toString()) }
    var weight by remember { mutableStateOf(p.weightGoalKg.takeIf { it > 0f }?.toString()?.removeSuffix(".0").orEmpty()) }
    var rev by remember { mutableStateOf(0) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    fun saved() { vm.settingsChanged(); rev++ }
    PageColumn {
        SavedPill(rev)
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            CategoryRow(Color(0xFF2BB673), "Calcola dalle mie risposte", "Calorie, peso e sonno ricalcolati con poche domande") { onOpen("setup") }
        }
        Spacer(Modifier.height(4.dp))
        Text("NUTRIZIONE", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            GoalRow("Calorie", kcal, "kcal", num) { kcal = it.filter(Char::isDigit).take(5); kcal.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> p.kcalGoal = v; p.baseSessionKcal = 0; saved() } }
            CategoryDivider()
            GoalRow("Proteine", prot, "g", num) { prot = it.filter(Char::isDigit).take(4); prot.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> p.proteinGoal = v; saved() } }
            CategoryDivider()
            GoalRow("Carboidrati", carb, "g", num) { carb = it.filter(Char::isDigit).take(4); carb.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> p.carbsGoal = v; saved() } }
            CategoryDivider()
            GoalRow("Grassi", fat, "g", num) { fat = it.filter(Char::isDigit).take(4); fat.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> p.fatGoal = v; saved() } }
            CategoryDivider()
            var adaptive by remember { mutableStateOf(p.adaptiveGoals) }
            NotifSwitchRow("Seguono l'allenamento", "Nei giorni in cui ti alleni calorie, carboidrati e proteine salgono (60 % delle calorie bruciate stimate dall'orologio, che con i pesi possono essere sottostimate; +15 g di proteine con i pesi)", adaptive) { adaptive = it; p.adaptiveGoals = it; saved() }
            CategoryDivider()
            val t = remember(vm.food, vm.weights, vm.healthIssues) { vm.tdeeEstimate() }
            val period = if (t.afterSickness) "dopo il malessere" else "in 28 giorni"
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Peso e diario", color = C.text, fontSize = 14.sp)
                Text(
                    (t.weightTrend.kgPerWeek?.let { "Tendenza del peso: ${"%+.2f".format(java.util.Locale.ITALY, it)} kg a settimana (${t.weightTrend.weighIns} pesate $period" + (if (t.weightTrend.outliers > 0) ", ${t.weightTrend.outliers} pesate anomale escluse" else "") + "). "
                    } ?: "Tendenza del peso: servono almeno ${app.pulse.data.NutritionTrend.MIN_WEIGH_INS} pesate $period, su un arco di almeno ${app.pulse.data.NutritionTrend.MIN_WEIGH_SPAN_DAYS} giorni (ora ${t.weightTrend.weighIns}). ") + t.message(p.kcalGoal),
                    color = C.dim, fontSize = 12.sp,
                )
                Text("Un giorno di diario è completo se lo segni tu, oppure se ci sono almeno 0,65 volte il metabolismo a riposo in calorie e voci in due fasce orarie a quattro ore di distanza (o almeno tre alimenti). Se non scrivi, non conto zero calorie.", color = C.dim, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("SALUTE", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            GoalRow("Sonno", sleep, "h", dec) { sleep = it.filter { c -> c.isDigit() || c == '.' }.take(4); sleep.toFloatOrNull()?.takeIf { v -> v in 3f..14f }?.let { v -> p.sleepTargetH = v; saved() } }
            CategoryDivider()
            GoalRow("Acqua", water, "ml", num) { water = it.filter(Char::isDigit).take(5); water.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> vm.setWaterGoal(v); saved() } }
            CategoryDivider()
            GoalRow("Caffeina max", caf, "mg", num) { caf = it.filter(Char::isDigit).take(4); caf.toIntOrNull()?.takeIf { v -> v > 0 }?.let { v -> p.caffeineLimitMg = v; saved() } }
            CategoryDivider()
            GoalRow("Peso obiettivo", weight, "kg", dec) {
                weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.').take(5)
                if (weight.isBlank()) { vm.setWeightGoal(0f); saved() } else weight.toFloatOrNull()?.takeIf { v -> v in 30f..300f }?.let { v -> vm.setWeightGoal(v); saved() }
            }
        }
        Text("Ogni campo si salva appena lo cambi. Il Coach può modificare gli stessi valori con una card da confermare.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Riga etichetta + piccolo campo a destra, come nei mockup. */
@Composable
private fun GoalRow(label: String, value: String, unit: String, keyboard: KeyboardOptions, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Row(
            Modifier.width(112.dp).height(38.dp).clip(RoundedCornerShape(10.dp)).background(C.dim.copy(alpha = 0.14f)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                keyboardOptions = keyboard,
                textStyle = androidx.compose.ui.text.TextStyle(color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(C.accent),
                modifier = Modifier.weight(1f).keepVisibleAboveKeyboard(),
            )
            Text(unit, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun ColumnScope.LoadContent(vm: MainViewModel) {
    val p = vm.prefs
    val context = LocalContext.current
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

}

@Composable
private fun NotifSwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = C.text, fontSize = 15.sp)
            Text(sub, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        PulseSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** Riga con l'orario a destra: tutti gli orari hanno la stessa casella, così le righe sono allineate. */
@Composable
private fun NotifTimeRow(label: String, minute: Int, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Box(
            Modifier.width(96.dp).height(38.dp).clip(RoundedCornerShape(10.dp)).background(C.dim.copy(alpha = 0.14f))
                .clickable { android.app.TimePickerDialog(context, { _, h, m -> onPick(h * 60 + m) }, minute / 60, minute % 60, true).show() },
            contentAlignment = Alignment.Center,
        ) {
            Text(app.pulse.data.QuietHours.format(minute), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NotificationsPage(vm: MainViewModel, onRequestNotificationPermission: () -> Unit) {
    val p = vm.prefs
    PageColumn {
        @Suppress("UNUSED_VARIABLE") val nrev = vm.notifRev
        Text("COSA TI ARRIVA", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            NotifSwitchRow("Dopo ogni allenamento", "Circa 10 minuti dopo la fine ti chiede com'è andato", p.notifyWorkout) { vm.setNotifications(workout = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Domanda del mattino", "Come ti senti, da 1 a 5", p.notifyMorning) { vm.setNotifications(morning = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Consiglio per oggi", "Al mattino: cosa allenare in base a recupero, sonno e muscoli", p.notifyAdvice) { vm.setNotifications(advice = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Ora di andare a letto", "La sera: a che ora spegnere per dormire quanto ti serve", p.notifyBedtime) { vm.setNotifications(bedtime = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Che allenamento era?", "Quando non capisco il tipo di una sessione (poi scegli nell'app)", p.notifyKinds) { vm.setKindNotify(it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Dolore muscolare", "Mattina e sera dopo un allenamento, finché passa (orari di mattino e diario)", p.notifyDoms) { vm.setNotifications(doms = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Diario del dolore", "Una volta al giorno, se hai un malanno aperto senza voce di oggi", p.notifyHealthDiary) { vm.setNotifications(healthDiary = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Recupero dopo l'allenamento", "Subito dopo un allenamento, un recupero tra i tuoi preferiti (serve almeno un preferito)", p.notifyRecoveryAfter) { vm.setNotifications(recoveryAfter = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Recupero della sera", "La sera, se oggi non hai ancora fatto recupero", p.notifyRecoveryEvening) { vm.setNotifications(recoveryEvening = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Verifica dei malanni", "A fine periodo ti chiedo se sei guarito, e ripeto finché non rispondi", p.notifyHealthVerify) { vm.setNotifications(healthVerify = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Spinta ad allenarti", "Solo con il Coach Duro o Spietato", p.notifyNudge) { vm.setNotifications(nudge = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Segnali fuori norma", "Una notifica al mattino se più segnali (HRV, battito a riposo, sonno, respirazione, temperatura) escono dalla tua norma", p.notifyIllness) { vm.setNotifications(illness = it); if (it) onRequestNotificationPermission() }
            CategoryDivider()
            NotifSwitchRow("Riepilogo della settimana", "La domenica sera: sonno, recupero, allenamenti e un avviso se serve", p.notifyWeekly) { vm.setNotifications(weekly = it); if (it) onRequestNotificationPermission() }
        }
        Spacer(Modifier.height(4.dp))
        Text("ORARI", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            NotifTimeRow("Domanda del mattino dalle", p.morningMinute) { vm.setNotifications(morningMin = it) }
            CategoryDivider()
            NotifTimeRow("Riepilogo della domenica alle", p.weeklyMinute) { vm.setNotifications(weeklyMin = it) }
            CategoryDivider()
            NotifTimeRow("Diario del dolore dalle", p.diaryMinute) { vm.setNotifications(diaryMin = it) }
            CategoryDivider()
            NotifTimeRow("Recupero della sera dalle", p.recoveryEveningMinute) { vm.setNotifications(recoveryEveningMin = it) }
            CategoryDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ripeti la verifica ogni", color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
                listOf(1, 2, 4, 6).forEach { h ->
                    val on = p.verifyHours == h
                    Text(
                        "$h h", color = if (on) C.onAccent else C.text, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.accent else C.dim.copy(alpha = 0.16f))
                            .clickable { vm.setNotifications(verifyHours = h) }.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
            CategoryDivider()
            NotifTimeRow("Silenzio da", p.quietStartMinute) { vm.setNotifications(quietStart = it) }
            CategoryDivider()
            NotifTimeRow("Silenzio fino alle", p.quietEndMinute) { vm.setNotifications(quietEnd = it) }
        }
        Text(
            "Pulse controlla in background ogni ~15 minuti e nelle ore di silenzio non manda nulla. I voti si danno con i tasti da 1 a 5 direttamente nella notifica. " +
                "Per gli allenamenti serve il permesso di lettura in background di Health Connect. La spinta arriva dalle 17:30 solo se oggi non ti sei allenato e il Recupero non è basso (due volte con il Coach Spietato).",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ColumnScope.CalibrationContent(vm: MainViewModel) {
    val cal = vm.calibration
    Text(
        "Voti sugli allenamenti: ${cal.workoutCount} · voti del mattino: ${cal.morningCount}. " +
            "Sforzo ×${"%.2f".format(cal.strainFactor)} · recupero ${if (cal.recoveryShift >= 0) "+" else ""}${cal.recoveryShift}. " +
            if (cal.isDefault) "Scala standard: più voti dai, più Pulse si adatta a te." else "I valori mostrati sono già adattati a te; il calcolo standard resta nel dettaglio.",
        color = C.dim,
        fontSize = 12.sp,
    )
    LearnedSection(vm)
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

}

/** «Cosa ho imparato»: per ogni categoria quanti voti contano, cosa correggerebbe il motore v2 e se è già attivo. */
@Composable
private fun ColumnScope.LearnedSection(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val v2 = vm.calibrationV2
    val active = vm.prefs.calibrationV2Active
    Text("Cosa ho imparato dai tuoi voti", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    Text(
        if (active) "La calibrazione personale è attiva: correzioni piccole, solo da 5 voti effettivi; con «Azzera» una categoria torna alla scala standard."
        else "La calibrazione è spenta: sforzo e Recupero sono mostrati grezzi (scala standard). Qui sotto vedi cosa correggerebbe.",
        color = C.dim, fontSize = 12.sp,
    )
    Text("I voti dati nei giorni di malessere restano salvati ma non contano.", color = C.dim, fontSize = 12.sp)
    val all = v2.strain.values.toList() + v2.recovery
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Applica calibrazione personale (V2)", color = C.text, fontSize = 14.sp)
            Text("Spenta: valori grezzi, senza nessuna correzione. I valori standard restano sempre nel dettaglio.", color = C.dim, fontSize = 12.sp)
        }
        PulseSwitch(checked = active, onCheckedChange = { vm.setCalibrationV2(it) })
    }
    all.forEach { e ->
        val first = e.category == app.pulse.data.CalibrationCategory.RECUPERO
        val text = when {
            e.sampleCount == 0 -> "nessun voto"
            !e.active -> "${e.sampleCount} voti · effettivi ${"%.1f".format(e.effectiveVotes)}/5 · valore standard"
            first -> "${e.sampleCount} voti · effettivi ${"%.1f".format(e.effectiveVotes)} · ${if (e.applied >= 0) "+" else ""}${"%.1f".format(e.applied)} punti (±${"%.1f".format(e.posteriorSd)})"
            else -> "${e.sampleCount} voti · effettivi ${"%.1f".format(e.effectiveVotes)} · sforzo ×${"%.2f".format(e.applied)}"
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(app.pulse.data.CalibrationCategory.label(e.category), color = C.text, fontSize = 14.sp)
                Text(text, color = C.dim, fontSize = 12.sp)
            }
            androidx.compose.material3.TextButton(onClick = { vm.resetCalibrationCategory(e.category) }, enabled = e.sampleCount > 0) { Text("Azzera", color = C.warn) }
        }
    }
}

@Composable
private fun CalendarPage(vm: MainViewModel, onRequestCalendarPermission: () -> Unit) {
    val p = vm.prefs
    var on by remember { mutableStateOf(p.calendarEnabled) }
    val rev = vm.settingsRev
    val cals by androidx.compose.runtime.produceState(emptyList<app.pulse.data.DeviceCalendar>(), on, vm.calendarStatus, rev) { value = vm.deviceCalendars() }
    var read by remember(cals) { mutableStateOf(p.calendarReadIds) }
    PageColumn {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Usa il calendario", color = C.text, modifier = Modifier.weight(1f))
            PulseSwitch(checked = on, onCheckedChange = {
                on = it
                vm.setCalendar(it)
                if (it && !vm.hasCalendarPermission()) onRequestCalendarPermission()
            })
        }
        Text(
            "Pulse legge gli impegni dai calendari che scegli qui sotto: li mostra in Oggi (prossime 24 ore) e li dà al Coach (prossimi 7 giorni, e altri periodi se glieli chiedi). Può anche aggiungere allenamenti, ma solo nel calendario che scegli e solo dopo la tua conferma.",
            color = C.dim,
            fontSize = 12.sp,
        )
        if (on && cals.isNotEmpty()) {
            SectionTitle("Calendari da leggere")
            val allIds = cals.map { it.id }.toSet()
            cals.groupBy { it.account }.forEach { (account, list) ->
                Text(account.ifBlank { "Sul telefono" }, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                list.forEach { c ->
                    val checked = read?.contains(c.id) ?: true
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val now = (read ?: allIds).let { if (c.id in it) it - c.id else it + c.id }
                            val stored = if (now == allIds) null else now
                            read = stored
                            vm.setCalendarRead(stored)
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 10.dp))
                        Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(c.color)))
                        Text(c.name, color = C.text, modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 10.dp))
                    }
                }
            }
            Text("Se non ne spunti nessuno, il Coach non vede il calendario.", color = C.dim, fontSize = 12.sp)
            WidgetCalendarSection(vm, cals)
            CalendarWriteSection(vm, onRequestCalendarPermission)
            CalendarAutoSection(vm)
        } else if (on && vm.hasCalendarPermission()) {
            Text("Non trovo calendari sincronizzati su questo telefono.", color = C.dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ColumnScope.DataContent(vm: MainViewModel, onRequestBackgroundPermission: () -> Unit, onRequestHistoryPermission: () -> Unit, onRequestHealthPermissions: () -> Unit = {}, onRequestWritePermissions: () -> Unit = {}) {
    val context = LocalContext.current
    val syncPrefs = remember { context.getSharedPreferences("pulse_sync", android.content.Context.MODE_PRIVATE) }
    val lastSync = syncPrefs.getLong("last_success_ms", 0L)
    val lastError = syncPrefs.getString("last_error", null)
    val changedRecords = syncPrefs.getInt("last_change_count", 0)
    SectionTitle("Sincronizzazione Health Connect")
    Text(
        "Pulse aggiorna i dati quando apri l'app. Se il dispositivo supporta la lettura in background, puoi autorizzare anche un aggiornamento periodico; Health Connect mostrerà il permesso separato.",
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

    SectionTitle("Dati degli allenamenti")
    Text(
        "Per vedere distanza, passo, dislivello e percorso della corsa servono permessi in più di Health Connect. Altri permessi in sola lettura (respirazione, temperatura cutanea, ossigeno, calorie totali, VO2max, piani, velocità, massa grassa e magra) servono a capire cosa arriva dal tuo Fitbit: per ora non cambiano nessun calcolo. Se li hai già concessi non cambia nulla.",
        color = C.dim,
        fontSize = 12.sp,
    )
    OutlinedButton(onClick = onRequestHealthPermissions) { Text("Consenti i dati di Health Connect", color = C.text) }

    SectionTitle("Scrittura su Health Connect")
    Text(
        "Pulse può scrivere su Health Connect ciò che registri qui, e toglierlo se lo elimini. Gli allenamenti si scrivono quando li registri tu o li conferma il Coach.",
        color = C.dim,
        fontSize = 12.sp,
    )
    OutlinedButton(onClick = onRequestWritePermissions) { Text("Consenti la scrittura", color = C.text) }
    var hcState by remember { mutableStateOf(vm.hcWriteState()) }
    NotifSwitchRow("Peso", "Ogni peso salvato in Pulse va anche su Health Connect", hcState.first) { vm.setHcWrite(weight = it); hcState = vm.hcWriteState() }
    NotifSwitchRow("Acqua", "I bicchieri d'acqua (la caffeina non si scrive)", hcState.second) { vm.setHcWrite(water = it); hcState = vm.hcWriteState() }
    NotifSwitchRow("Pasti", "Calorie e macro di ogni pasto", hcState.third) { vm.setHcWrite(food = it); hcState = vm.hcWriteState() }
    OutlinedButton(onClick = { vm.copyHistoryToHc() }) { Text("Copia lo storico già salvato", color = C.text) }
    vm.hcCopyState?.let { Text(it, color = C.dim, fontSize = 12.sp) }
    var confirmWipe by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { confirmWipe = true }) { Text("Cancella da Health Connect ciò che ha scritto Pulse", color = C.bad) }
    if (confirmWipe) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmWipe = false },
        title = { Text("Cancellare tutto?") },
        text = { Text("Vengono tolti da Health Connect allenamenti, peso, acqua e pasti scritti da Pulse. I dati delle altre app non si toccano e quelli già in Pulse restano.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.deleteEverythingFromHc(); confirmWipe = false }) { Text("Cancella", color = C.bad) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmWipe = false }) { Text("Annulla") } },
    )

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
    var pick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(app.pulse.data.HistoryImport.indexOf(vm.prefs.historyImportDays)) }
    val chosen = app.pulse.data.HistoryImport.steps[pick]
    PCard {
        Text(app.pulse.data.HistoryImport.label(chosen), color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            if (chosen == app.pulse.data.HistoryImport.ALL) "Pulse risale finché trova dati, e si ferma dopo ${app.pulse.data.HistoryImport.EMPTY_STREAK_STOP} giorni vuoti di fila."
            else "Pulse importa i giorni passati da Health Connect, dal più recente.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
        )
        androidx.compose.material3.Slider(
            value = pick.toFloat(),
            onValueChange = { pick = it.toInt().coerceIn(0, app.pulse.data.HistoryImport.steps.lastIndex) },
            valueRange = 0f..app.pulse.data.HistoryImport.steps.lastIndex.toFloat(),
            steps = app.pulse.data.HistoryImport.steps.size - 2,
            enabled = !vm.importRunning,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("30 giorni", color = C.dim, fontSize = 11.sp)
            Text("Tutto", color = C.dim, fontSize = 11.sp)
        }
        vm.importProgress?.let { pr ->
            Spacer(Modifier.height(8.dp))
            if (vm.importRunning && pr.open) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            else androidx.compose.material3.LinearProgressIndicator(progress = { if (pr.open) 1f else pr.fraction }, modifier = Modifier.fillMaxWidth())
            Text(
                when {
                    vm.importRunning && pr.open -> "Importazione: ${pr.doneDays} giorni finora"
                    vm.importRunning -> "Importazione: ${pr.doneDays} di ${pr.totalDays} giorni"
                    pr.open -> "Storico importato: ${pr.doneDays} giorni"
                    pr.doneDays >= pr.totalDays -> "Storico importato: ${pr.totalDays} giorni"
                    else -> "Importati ${pr.doneDays} di ${pr.totalDays} giorni"
                },
                color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
        vm.importError?.let { Text("Importazione interrotta: $it", color = C.warn, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
        OutlinedButton(
            onClick = { vm.restartHistoryImport(chosen) },
            enabled = !vm.importRunning,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) { Text(if (vm.importRunning) "Importazione in corso…" else "Importa", color = C.text) }
    }
    OutlinedButton(
        onClick = onRequestHistoryPermission,
        enabled = vm.historyReadFeatureAvailable(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (vm.historyReadFeatureAvailable()) "Consenti lettura oltre 30 giorni" else "Non disponibile su questo dispositivo", color = C.text)
    }
    Text("Oltre 30 giorni indietro serve un permesso dedicato di Health Connect.", color = C.dim, fontSize = 12.sp)
}

@Composable
private fun ColumnScope.LookContent(vm: MainViewModel) {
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
            PulseSwitch(checked = vm.amoled, onCheckedChange = { vm.changeAmoled(it) })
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

}
