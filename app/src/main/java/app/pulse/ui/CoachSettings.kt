package app.pulse.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ApiKeyEntry
import app.pulse.data.ModelCatalog
import app.pulse.data.ModelEntry
import app.pulse.data.ModelLimits
import app.pulse.data.Router
import app.pulse.data.Tier
import app.pulse.data.UsageSnapshot

private fun limitsText(l: ModelLimits): String {
    val parts = listOfNotNull(l.rpm.takeIf { it > 0 }?.let { "$it al minuto" }, l.rpd.takeIf { it > 0 }?.let { "$it al giorno" })
    return if (parts.isEmpty()) "limiti non impostati" else parts.joinToString(" · ")
}

private fun fmtCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0).replace(".0M", "M")
    n >= 10_000 -> "${n / 1000}K"
    n >= 1_000 -> "%.1fK".format(n / 1000.0).replace(".0K", "K")
    else -> n.toString()
}

@Composable
private fun SmallLabel(text: String) = Text(text, color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))

@Composable
private fun LinkRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = C.dim)
    }
}

// ---------------------------------------------------------------- Coach AI

@Composable
internal fun CoachSettingsPage(vm: MainViewModel, onOpen: (String?) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev + vm.usageRev
    val p = vm.prefs
    val models = p.models
    val keys = p.keyEntries
    var adding by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val today = System.currentTimeMillis()
    val usedToday = keys.sumOf { k -> models.sumOf { m -> vm.usageStore.snapshot().usedToday(k.id, m.id, today) } }
    PageColumn {
        SmallLabel("QUANTO È DURO IL COACH")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) { IntensityControl(vm) }
        Text(
            "Cambia il tono, quanto ti spinge ad allenarti con Recupero basso o fatica alta, i carichi che consiglia e le notifiche di spinta. " +
                "Con dolore o infortunio il Coach si ferma sempre, a qualsiasi livello.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        SmallLabel("LIVELLI E MODELLI")
        Text(
            "Con lo slider sopra la chat scegli tu il livello. Se i modelli del livello finiscono Pulse passa in silenzio al successivo, " +
                "e riprova quello esaurito dal giorno dopo. Il Pro non parte mai da solo: lo scegli tu con lo slider e resta finché non lo cambi.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        val tierHelp = listOf(
            "Per le risposte di tutti i giorni. Se esaurito prova anche il livello Normale.",
            "Per le richieste difficili sui tuoi dati. Se esaurito scende al Veloce.",
            "Solo quando lo scegli tu. Se esaurito scende al Normale e poi al Veloce.",
        )
        Tier.names.indices.forEach { t ->
            val inTier = models.filter { it.tier == t }
            Spacer(Modifier.height(4.dp))
            SmallLabel("${Tier.name(t).uppercase()}, IN ORDINE DI PRIORITÀ")
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
                Text(tierHelp[t], color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))
                if (inTier.isEmpty()) Text("Nessun modello in questo livello: Pulse userà gli altri.", color = C.warn, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                inTier.forEachIndexed { i, m ->
                    CategoryDivider()
                    ModelRow(
                        n = i + 1, m = m, canUp = i > 0, canDown = i < inTier.lastIndex, canDelete = models.size > 1,
                        onUp = { vm.moveModel(m.id, -1) }, onDown = { vm.moveModel(m.id, 1) }, onDelete = { vm.removeModel(m.id) },
                        onTier = { vm.setModelTier(m.id, it) },
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            Text(
                "+  Aggiungi modello", color = C.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().clickable { adding = true }.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
        Text(
            "Per ogni messaggio Pulse prova prima le altre chiavi dello stesso modello, poi il modello successivo. " +
                "I limiti che vedi sono solo un riferimento: un modello si ferma davvero quando Google risponde che le richieste sono finite.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Suggerisci il livello Normale", color = C.text, fontSize = 15.sp)
                    Text("Prima dell'invio, se sei in Veloce e la domanda sembra difficile.", color = C.dim, fontSize = 12.sp)
                }
                Switch(checked = p.levelSuggestion, onCheckedChange = { vm.setLevelSuggestion(it) })
            }
            CategoryDivider()
            LinkRow("Chiavi API", if (keys.size == 1) "1 chiave" else "${keys.size} chiavi") { onOpen("keys") }
            CategoryDivider()
            LinkRow("Utilizzo e limiti", "oggi $usedToday richieste") { onOpen("usage") }
            CategoryDivider()
            LinkRow("Cronologia chat", "Apri le conversazioni salvate") { vm.goToChatHistory = true }
            CategoryDivider()
            LinkRow("Calendario del Coach", if (p.calendarEnabled) "Attivo" else "Disattivato") { onOpen("calendar") }
        }
        Spacer(Modifier.height(4.dp))
        ModelCheckCard(vm)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Cancella la conversazione attuale", color = C.bad, fontWeight = FontWeight.SemiBold)
        }
    }
    if (adding) AddModelSheet(vm, models) { adding = false }
    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = C.sheet,
            title = { Text("Cancellare la conversazione?", color = C.text) },
            text = { Text("Si cancellano i messaggi della chat attuale.", color = C.dim) },
            confirmButton = { TextButton(onClick = { vm.clearChat(); confirmClear = false }) { Text("Cancella", color = C.bad) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annulla", color = C.dim) } },
        )
    }
}

@Composable
private fun ModelRow(
    n: Int, m: ModelEntry, canUp: Boolean, canDown: Boolean, canDelete: Boolean,
    onUp: () -> Unit, onDown: () -> Unit, onDelete: () -> Unit, onTier: (Int) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(C.dim.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text("$n", color = if (n == 1) C.accent else C.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(m.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 12.dp))
        }
        Text("Riferimento: ${limitsText(m.limits)}", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 36.dp))
        Row(Modifier.fillMaxWidth().padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onUp, enabled = canUp, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.KeyboardArrowUp, "Sposta su", tint = if (canUp) C.dim else C.dim.copy(alpha = 0.25f)) }
            IconButton(onClick = onDown, enabled = canDown, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "Sposta giù", tint = if (canDown) C.dim else C.dim.copy(alpha = 0.25f)) }
            Box {
                Text(
                    "Sposta in…", color = C.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 10.dp, vertical = 8.dp),
                )
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Tier.names.indices.filter { it != m.tier }.forEach { t ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(Tier.name(t)) }, onClick = { menu = false; onTier(t) })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, enabled = canDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Delete, "Togli ${m.label}", tint = if (canDelete) C.dim else C.dim.copy(alpha = 0.25f)) }
        }
    }
}

@Composable
private fun AddModelSheet(vm: MainViewModel, current: List<ModelEntry>, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    val rev = vm.settingsRev
    val available = remember(rev) { ModelCatalog.known.filter { k -> vm.prefs.models.none { it.id == k.id } } }
    DetailSheet(onDismiss) {
        Text("Aggiungi modello", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "Modelli di testo del piano gratuito, con i limiti letti da AI Studio. Puoi correggerli in Utilizzo e limiti. " +
                "Se un nome non risponde, Pulse lo salta e lo segna non disponibile.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card)) {
            if (available.isEmpty()) Text("Hai già aggiunto tutti i modelli noti.", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            available.forEachIndexed { i, m ->
                if (i > 0) CategoryDivider()
                Column(Modifier.fillMaxWidth().clickable { vm.addModel(m) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(m.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(limitsText(m.limits), color = C.dim, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassField(custom, { custom = it.trim() }, label = { Text("Oppure un id a mano (es. gemini-4-neon)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { vm.addModel(ModelEntry(custom.removePrefix("models/"), custom.removePrefix("models/"), ModelLimits(0, 0, 0), Tier.guess(custom.removePrefix("models/")))); custom = "" },
            enabled = custom.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Aggiungi", fontWeight = FontWeight.Bold) }
    }
}

// ---------------------------------------------------------------- Chiavi API

@Composable
internal fun KeysPage(vm: MainViewModel, onOpen: (String?) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev + vm.usageRev
    val p = vm.prefs
    val keys = p.keyEntries
    val models = p.models
    var editing by remember { mutableStateOf<ApiKeyEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val snap = vm.usageStore.snapshot()
    PageColumn {
        SmallLabel("UNA CHIAVE PER OGNI PROGETTO GOOGLE")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            keys.forEachIndexed { i, k ->
                if (i > 0) CategoryDivider()
                val secret = remember(k.id, rev) { p.apiKeyFor(k.id) }
                val first = models.firstOrNull()
                Row(
                    Modifier.fillMaxWidth().clickable { editing = k }.padding(horizontal = 16.dp).height(68.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            buildString { append(k.name); append("   "); append(if (secret.length >= 4) "•••• ${secret.takeLast(4)}" else "—") },
                            color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        )
                        if (first != null) {
                            val lim = first.limits.rpd
                            Text(
                                "${first.label} ${snap.usedToday(k.id, first.id, now)}" + (if (lim > 0) "/$lim" else "") + " oggi",
                                color = C.dim, fontSize = 12.sp,
                            )
                        }
                    }
                    val ok = first == null || Router.isAvailable(first, k, snap, now)
                    Text(
                        if (ok) "Disponibile" else "Esaurita", color = if (ok) C.dim else C.warn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(8.dp)).background(C.dim.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Icon(Icons.Filled.KeyboardArrowRight, null, tint = C.dim)
                }
            }
            if (keys.isNotEmpty()) CategoryDivider()
            Text(
                "+  Aggiungi chiave", color = C.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().clickable { adding = true }.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
        Text(
            "Ogni chiave ha i suoi limiti e i suoi conteggi. Due chiavi dello stesso progetto condividono i limiti: Pulse non può saperlo, " +
                "quindi usa un progetto diverso per ogni chiave. Le chiavi restano cifrate sul telefono. " +
                "Usare più account può non rispettare i termini di Google: il rischio è sul tuo account.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            LinkRow("Utilizzo totale", "") { onOpen("usage") }
            CategoryDivider()
            LinkRow("Modifica i limiti", "") { onOpen("limits") }
        }
    }
    if (adding) KeySheet(vm, null) { adding = false }
    editing?.let { KeySheet(vm, it) { editing = null } }
}

@Composable
private fun KeySheet(vm: MainViewModel, entry: ApiKeyEntry?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(entry?.name ?: "Account ${'A' + vm.prefs.keyEntries.size}") }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    DetailSheet(onDismiss) {
        Text(if (entry == null) "Aggiungi chiave" else entry.name, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "Creala su aistudio.google.com/apikey, in un progetto Google diverso dalle altre chiavi. Con il piano gratuito Google può usare i messaggi, dati di salute compresi, per migliorare i suoi prodotti; " +
                "con una chiave a pagamento no. Nello Spazio economico europeo, in Svizzera e nel Regno Unito le condizioni di Google richiedono il piano a pagamento.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        GlassField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        GlassField(
            secret, { secret = it }, label = { Text(if (entry == null) "API key" else "Nuova API key (vuoto = lascia com'è)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = C.warn, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                val ok = vm.saveKey(entry?.id, name, secret.takeIf { it.isNotBlank() })
                if (ok) onDismiss() else error = "Non riesco a salvare la chiave: controlla di averla incollata e riprova."
            },
            enabled = entry != null || secret.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text("Salva", fontWeight = FontWeight.Bold) }
        if (entry != null) {
            if (!confirmDelete) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Elimina questa chiave", color = C.bad) }
            } else {
                Button(
                    onClick = { vm.removeKey(entry.id); onDismiss() },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = C.bad, contentColor = Color.White),
                ) { Text("Conferma: elimina la chiave e i suoi conteggi", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ---------------------------------------------------------------- Utilizzo

@Composable
private fun UsageBar(fraction: Float, hot: Boolean) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.dim.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (hot) C.warn else C.accent))
    }
}

@Composable
private fun UsageLine(label: String, used: Int, limit: Int, unit: String = "") {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = C.dim, fontSize = 12.sp)
            Text(if (limit > 0) "${fmtCount(used)} / ${fmtCount(limit)}$unit" else "${fmtCount(used)}$unit", color = C.text, fontSize = 12.sp)
        }
        Spacer(Modifier.height(5.dp))
        UsageBar(if (limit > 0) used.toFloat() / limit else 0f, limit > 0 && used.toFloat() / limit >= 0.8f)
    }
}

@Composable
internal fun UsagePage(vm: MainViewModel, onOpen: (String?) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev + vm.usageRev
    val p = vm.prefs
    val models = p.models
    val keys = p.keyEntries
    var tab by rememberSaveable { mutableStateOf(0) }
    var days28 by rememberSaveable { mutableStateOf(false) }
    val selected = if (tab in 0..keys.size) tab else 0
    val now = System.currentTimeMillis()
    val snap: UsageSnapshot = vm.usageStore.snapshot()
    val tabKeys: List<ApiKeyEntry> = if (selected == 0) keys else listOf(keys[selected - 1])
    PageColumn {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.card).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            (listOf("Totale") + keys.map { it.name }).forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(9.dp)).background(if (i == selected) C.accent else Color.Transparent).clickable { tab = i },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (i == selected) C.onAccent else C.dim, fontSize = 13.sp, fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Oggi", true to "28 giorni").forEach { (v, label) ->
                Text(
                    label, color = if (days28 == v) C.accent else C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { days28 = v }.padding(vertical = 4.dp, horizontal = 4.dp),
                )
            }
        }
        models.forEach { m ->
            val n = tabKeys.size
            val usedDay = tabKeys.sumOf { snap.usedToday(it.id, m.id, now) }
            val used28 = tabKeys.sumOf { snap.lastDays(it.id, m.id, 28, now) }
            val usedMin = tabKeys.sumOf { snap.usedLastMinute(it.id, m.id, now) }
            val tokMin = tabKeys.sumOf { snap.tokensLastMinute(it.id, m.id, now) }
            val anyOk = tabKeys.any { Router.isAvailable(m, it, snap, now) }
            val status = when {
                tabKeys.isEmpty() -> "Nessuna chiave"
                !anyOk -> "Esaurito"
                else -> "Disponibile"
            }
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(m.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(Tier.name(m.tier), color = C.dim, fontSize = 12.sp)
                    }
                    Text(
                        status, color = when (status) { "In uso" -> C.recovery; "Esaurito" -> C.warn; else -> C.dim }, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.dim.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (days28) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Richieste negli ultimi 28 giorni", color = C.dim, fontSize = 12.sp)
                        Text("$used28", color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    UsageLine("Richieste oggi", usedDay, m.limits.rpd * n)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) { UsageLine("Al minuto", usedMin, m.limits.rpm * n) }
                        Box(Modifier.weight(1f)) { UsageLine("Token/min", tokMin, m.limits.tpm * n) }
                    }
                }
            }
        }
        OutlinedButton(onClick = { onOpen("limits") }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Modifica i limiti", color = C.accent, fontWeight = FontWeight.SemiBold)
        }
        Text(
            when {
                selected == 0 && keys.size > 1 -> "Somma delle ${keys.size} chiavi: i limiti sono quelli di una chiave per il numero di chiavi. "
                selected == 0 -> ""
                else -> "Solo le richieste fatte con la chiave ${keys[selected - 1].name}. "
            } + "I limiti e le barre sono solo un riferimento: le richieste le conta Pulse, anche quelle riprovate, e un modello si ferma davvero solo quando Google dice che sono finite. Il conteggio giornaliero riparte a mezzanotte, ora del Pacifico.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        TextButton(onClick = { vm.clearUsage() }, modifier = Modifier.fillMaxWidth()) { Text("Azzera i conteggi", color = C.dim) }
    }
}

// ---------------------------------------------------------------- Limiti

@Composable
private fun LimitBox(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value > 0) value.toString() else "") }
    Column(modifier) {
        Text(label, color = C.dim, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp)).background(C.dim.copy(alpha = 0.14f)).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter(Char::isDigit).take(8); onChange(text.toIntOrNull() ?: 0) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start),
                cursorBrush = SolidColor(C.accent),
                modifier = Modifier.fillMaxWidth().keepVisibleAboveKeyboard(),
            )
        }
    }
}

@Composable
internal fun LimitsPage(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    val models = vm.prefs.models
    var rev2 by remember { mutableStateOf(0) }
    PageColumn {
        SavedPill(rev2)
        SmallLabel("PER OGNI CHIAVE · SI SALVANO DA SOLI")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) {
            models.forEachIndexed { i, m ->
                if (i > 0) CategoryDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(m.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LimitBox("Al minuto", m.limits.rpm, Modifier.weight(1f)) { vm.setModelLimits(m.id, m.limits.copy(rpm = it)); rev2++ }
                        LimitBox("Token/min", m.limits.tpm, Modifier.weight(1f)) { vm.setModelLimits(m.id, m.limits.copy(tpm = it)); rev2++ }
                        LimitBox("Al giorno", m.limits.rpd, Modifier.weight(1f)) { vm.setModelLimits(m.id, m.limits.copy(rpd = it)); rev2++ }
                    }
                }
            }
        }
        Text(
            "I limiti li mostra solo AI Studio, nella pagina Limiti di frequenza: l'API non li comunica, quindi quando cambiano aggiornali qui. " +
                "Lo stesso valore vale per ogni chiave e il totale lo calcola Pulse sommandole. 0 vuol dire nessun limite noto.",
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp),
        )
        TextButton(onClick = { vm.resetModelLimits(); rev2++ }, modifier = Modifier.fillMaxWidth()) { Text("Ripristina i valori predefiniti", color = C.dim) }
        ImportLimitsCard(vm)
    }
}


/** Controlla quali modelli dell'elenco la tua chiave può ancora usare (non consuma richieste). */
@Composable
private fun ModelCheckCard(vm: MainViewModel) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Verifica modelli", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Chiede a Google quali modelli la tua chiave può usare e segnala quelli dell'elenco che non esistono più o non sono disponibili. Non usa richieste della quota.",
            color = C.dim, fontSize = 12.sp,
        )
        OutlinedButton(onClick = { vm.checkModels() }, enabled = !vm.modelCheckBusy) { Text(if (vm.modelCheckBusy) "Controllo…" else "Verifica ora", color = C.text) }
        vm.modelCheckMessage?.let { Text(it, color = C.dim, fontSize = 12.sp) }
        vm.modelCheck?.forEach { c ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(c.label, color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (c.available) "Disponibile" else "Non disponibile", color = if (c.available) C.recovery else C.bad, fontSize = 13.sp)
            }
        }
    }
}

/** Importa i limiti da uno screenshot della pagina "Limiti di frequenza" di AI Studio. */
@Composable
private fun ImportLimitsCard(vm: MainViewModel) {
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importLimits(it) } }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Importa da screenshot", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Scegli lo screenshot della pagina Limiti di frequenza di AI Studio: un modello che legge le foto estrae i valori e te li mostra prima di applicarli. Usa una richiesta della quota.",
            color = C.dim, fontSize = 12.sp,
        )
        OutlinedButton(
            onClick = { picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !vm.limitsImportBusy,
        ) { Text(if (vm.limitsImportBusy) "Leggo…" else "Scegli screenshot", color = C.text) }
        vm.limitsImportMessage?.let { Text(it, color = C.dim, fontSize = 12.sp) }
        vm.limitsImport?.takeIf { it.changes.isNotEmpty() }?.let { r ->
            r.changes.forEach { c ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(c.label, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Ora: ${limitsText(c.old)}", color = C.dim, fontSize = 12.sp)
                    Text("Nuovi: ${limitsText(c.new)}", color = C.accent, fontSize = 12.sp)
                }
            }
            if (r.unknown.isNotEmpty()) Text("Non nel tuo elenco (ignorati): ${r.unknown.joinToString(", ")}", color = C.dim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.applyLimitsImport() }) { Text("Applica", color = C.accent) }
                TextButton(onClick = { vm.dismissLimitsImport() }) { Text("Annulla", color = C.dim) }
            }
        }
    }
}
