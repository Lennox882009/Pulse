package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import app.pulse.data.ImageUtil
import app.pulse.data.RequestClass
import app.pulse.data.Tier
import java.io.File
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.SolidColor
import app.pulse.data.ActionSpec
import app.pulse.data.CoachAction
import app.pulse.data.CoachActions
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color

private val suggestions = listOf(
    "Come sto oggi?",
    "Come dovrei allenarmi oggi?",
    "Come posso dormire meglio?",
    "Cosa mangio per recuperare?",
)

@Composable
fun CoachScreen(vm: MainViewModel, onOpenCoachSettings: () -> Unit = {}) {
    var drawer by remember { mutableStateOf(false) }
    var styleSheet by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(vm.goToChatHistory) { if (vm.goToChatHistory) { drawer = true; vm.goToChatHistory = false } }
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val hasKey = vm.prefs.geminiKey.isNotBlank()
    val context = LocalContext.current
    var attachMenu by remember { mutableStateOf(false) }
    var photoWarning by remember { mutableStateOf(false) }
    var levelAsk by remember { mutableStateOf(false) }
    var dontAsk by remember { mutableStateOf(false) }
    var editText by remember { mutableStateOf("") }
    var confirmRegen by remember { mutableStateOf<Pair<Int, Int?>?>(null) }
    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ImageUtil.MAX_PHOTOS)) { uris -> vm.addPhotos(uris) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { vm.addPhotos(listOf(it)) } }
    fun launchCamera() {
        val dir = File(context.cacheDir, "camera").also { it.mkdirs() }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", File.createTempFile("foto", ".jpg", dir))
        cameraUri = uri
        camera.launch(uri)
    }
    val dictation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (said.isNotEmpty()) input = if (input.isBlank()) said else input.trimEnd() + " " + said
    }
    fun startDictation() {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Parla con il coach")
        try { dictation.launch(intent) } catch (e: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "Questo telefono non ha un riconoscimento vocale.", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.startVoice() }
    fun startVoiceChat() {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) vm.startVoice()
        else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) launchCamera() }

    // La lista parte dal fondo (reverseLayout): aprendo o chiudendo la tastiera l'ultimo messaggio resta al suo posto da solo.
    LaunchedEffect(vm.chat.size, vm.sending) {
        if (vm.chat.isEmpty()) return@LaunchedEffect
        listState.animateScrollToItem(0)
        // Una risposta più alta dello schermo si legge dall'inizio.
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.firstOrNull { it.index == 0 }
        val view = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
        if (last != null && last.size > view && vm.chat.lastOrNull()?.role != "user") listState.animateScrollBy((last.size - view).toFloat())
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        ChatHeader(vm, onMenu = { drawer = true }, onStyle = { styleSheet = true })
        if (!hasKey) {
            PCard(Modifier.padding(16.dp)) {
                Text("Serve una chiave Gemini", color = C.text, fontSize = 15.sp)
                Text(
                    "Creala su aistudio.google.com/apikey e incollala in Impostazioni (icona ingranaggio). " +
                        "Con una chiave gratuita Google può usare ciò che invii, dati di salute compresi, per migliorare i suoi prodotti: " +
                        "per i dati di salute conviene una chiave a pagamento, che nello Spazio economico europeo è obbligatoria. " +
                        "Il Coach è informativo e non sostituisce un medico.",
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
                reverseLayout = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (vm.sending) item(key = "typing") { TypingDots(C.dim, Modifier.animateItem().padding(start = 6.dp, top = 6.dp, bottom = 6.dp)) }
                val shown = vm.chat.toList().asReversed()
                itemsIndexed(shown, key = { i, _ -> shown.size - 1 - i }) { revIndex, msg ->
                    val msgIndex = shown.size - 1 - revIndex
                    val mine = msg.role == "user"
                    Column(Modifier.fillMaxWidth().animateItem(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (mine && vm.editingIndex == msgIndex) InlineEditor(
                            vm, editText, { editText = it }, laterCount = vm.chat.size - 1 - msgIndex,
                        ) else Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                        ) {
                            Box(
                                Modifier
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
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (msg.thumbs.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            msg.thumbs.forEach { t ->
                                                val bmp = remember(t) { ImageUtil.decodeThumb(t) }
                                                if (bmp != null) Image(
                                                    bmp.asImageBitmap(), contentDescription = "Foto allegata", contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)),
                                                )
                                            }
                                        }
                                    }
                                    if (msg.text.isNotBlank()) Text(
                                        markdownText(msg.text),
                                        color = if (mine && !msg.error) C.onAccent else C.text,
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                        }
                        if (mine && !msg.error && vm.editingIndex == null && !vm.sending) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { vm.startEditAt(msgIndex)?.let { editText = it } }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Edit, contentDescription = "Modifica il messaggio", tint = C.dim, modifier = Modifier.size(16.dp))
                            }
                        }
                        msg.actions.forEachIndexed { actionIndex, action ->
                            ActionCard(action, onUndo = { vm.undoAuto(msgIndex, actionIndex) }, ranker = vm::hevyRanked) { edited -> vm.applyCoachAction(msgIndex, actionIndex, edited) }
                        }
                        if (!mine && !msg.error) AnswerActions(vm, msg, msgIndex, canAct = !vm.sending && vm.editingIndex == null) { tier ->
                            if (msgIndex < vm.chat.lastIndex) confirmRegen = msgIndex to tier else vm.regenerateAt(msgIndex, tier)
                        }
                    }
                }
            }
        }
        LevelSlider(vm.level) { vm.chooseLevel(it) }
        val editing = vm.editingIndex != null
        val canSend = input.isNotBlank() || vm.pending.isNotEmpty()
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 8.dp, bottom = 8.dp)
                .keepVisibleAboveKeyboard()
                .clip(shape)
                .background(C.card)
                .border(1.dp, C.line, shape)
                .graphicsLayer { alpha = if (editing) 0.5f else 1f },
        ) {
            if (vm.pending.isNotEmpty() && !editing) {
                LazyRow(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(vm.pending.toList()) { i, a ->
                        val bmp = remember(a.thumb) { ImageUtil.decodeThumb(a.thumb) }
                        Box(Modifier.size(64.dp)) {
                            if (bmp != null) Image(
                                bmp.asImageBitmap(), contentDescription = "Foto da inviare", contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            )
                            IconButton(
                                onClick = { vm.removePending(i) },
                                modifier = Modifier.align(Alignment.TopEnd).size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xCC000000)),
                            ) { Icon(Icons.Filled.Close, contentDescription = "Togli la foto", tint = Color.White, modifier = Modifier.size(14.dp)) }
                        }
                    }
                }
            }
            androidx.compose.foundation.text.BasicTextField(
                value = input,
                onValueChange = { input = it },
                enabled = !editing,
                maxLines = 6,
                textStyle = androidx.compose.ui.text.TextStyle(color = C.text, fontSize = 16.sp),
                cursorBrush = SolidColor(C.accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
                decorationBox = { inner ->
                    Box {
                        if (input.isEmpty()) Text("Chiedi al coach", color = C.dim, fontSize = 16.sp, maxLines = 1, softWrap = false)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(
                        onClick = { if (vm.prefs.photoWarningSeen) attachMenu = true else photoWarning = true },
                        enabled = vm.pending.size < ImageUtil.MAX_PHOTOS && !editing,
                    ) { Icon(Icons.Filled.Add, contentDescription = "Allega una foto", tint = C.text) }
                    DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                        DropdownMenuItem(text = { Text("Scatta una foto") }, onClick = {
                            attachMenu = false
                            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
                            else cameraPermission.launch(android.Manifest.permission.CAMERA)
                        })
                        DropdownMenuItem(text = { Text("Scegli dalla galleria") }, onClick = {
                            attachMenu = false
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        })
                    }
                }
                Spacer(Modifier.weight(1f))
                if (canSend) {
                    IconButton(
                        onClick = {
                            if (vm.level == Tier.FAST && vm.prefs.levelSuggestion && RequestClass.isComplex(input)) levelAsk = true
                            else { vm.send(input); input = "" }
                        },
                        enabled = !vm.sending && !editing,
                        modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(C.accent),
                    ) { Icon(Icons.Filled.Send, contentDescription = "Invia", tint = C.onAccent) }
                } else {
                    IconButton(onClick = { startDictation() }, enabled = !editing) {
                        Icon(MicIcon, contentDescription = "Detta a voce", tint = C.text)
                    }
                    IconButton(
                        onClick = { startVoiceChat() },
                        enabled = vm.voiceState == null && !editing,
                        modifier = Modifier.padding(start = 4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(C.accent),
                    ) { Icon(WaveIcon, contentDescription = "Parla con il coach", tint = C.onAccent) }
                }
            }
        }
    }
    confirmRegen?.let { (idx, tier) ->
        val later = vm.chat.size - 1 - idx
        AlertDialog(
            onDismissRequest = { confirmRegen = null },
            title = { Text("Rigenerare questa risposta?") },
            text = {
                Text(
                    if (later == 1) "Il messaggio dopo questa risposta verrà tolto dalla chat."
                    else "I $later messaggi dopo questa risposta verranno tolti dalla chat.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmRegen = null; vm.regenerateAt(idx, tier) }) { Text("Rigenera") } },
            dismissButton = { TextButton(onClick = { confirmRegen = null }) { Text("Annulla") } },
        )
    }
    if (levelAsk) {
        fun go(to: Int?) {
            if (dontAsk) vm.setLevelSuggestion(false)
            if (to != null) vm.chooseLevel(to)
            levelAsk = false
            dontAsk = false
            vm.send(input)
            input = ""
        }
        AlertDialog(
            onDismissRequest = { levelAsk = false; dontAsk = false },
            title = { Text("Richiesta impegnativa") },
            text = {
                Column {
                    Text("Questa domanda sembra complessa. Con Normale i modelli Flash ragionano meglio sui tuoi dati, con Pro (Hydrogen) ancora meglio ma è il più lento e ha pochi messaggi al giorno. Il livello scelto resta finché non lo cambi tu.")
                    Row(Modifier.fillMaxWidth().clickable { dontAsk = !dontAsk }.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = dontAsk, onCheckedChange = { dontAsk = it })
                        Text("Non chiedermelo più", fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { go(Tier.PRO) }) { Text("Passa a Pro") }
                    TextButton(onClick = { go(Tier.NORMAL) }) { Text("Passa a Normale") }
                    TextButton(onClick = { go(null) }) { Text("Invia comunque") }
                }
            },
        )
    }
    if (photoWarning) AlertDialog(
        onDismissRequest = { photoWarning = false },
        title = { Text("Prima di allegare una foto") },
        text = {
            Text(
                "Con la chiave gratuita di Gemini, Google può usare ciò che invii (foto comprese) per migliorare i suoi prodotti. " +
                    "Evita foto di documenti, di altre persone o di cose private. Ogni foto conta nei limiti giornalieri, fino a ${ImageUtil.MAX_PHOTOS} per messaggio.",
            )
        },
        confirmButton = {
            TextButton(onClick = { vm.prefs.photoWarningSeen = true; photoWarning = false; attachMenu = true }) { Text("Ho capito") }
        },
        dismissButton = { TextButton(onClick = { photoWarning = false }) { Text("Annulla") } },
    )
    if (styleSheet) DetailSheet({ styleSheet = false }) {
        Text("Quanto è duro il Coach", color = C.text, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        IntensityControl(vm)
    }
    ChatDrawer(vm, drawer, { drawer = false }, onOpenCoachSettings)
    }
}

/** Il tuo messaggio che si modifica sul posto, come in Gemini: casella di testo con Annulla e Aggiorna. */
@Composable
private fun InlineEditor(vm: MainViewModel, text: String, onText: (String) -> Unit, laterCount: Int) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().keepVisibleAboveKeyboard().clip(shape).background(C.card).border(1.5.dp, C.accent, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (vm.pending.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.pending.toList().forEachIndexed { i, a ->
                    val bmp = remember(a.thumb) { ImageUtil.decodeThumb(a.thumb) }
                    Box(Modifier.size(64.dp)) {
                        if (bmp != null) Image(
                            bmp.asImageBitmap(), contentDescription = "Foto del messaggio", contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                        )
                        IconButton(
                            onClick = { vm.removePending(i) },
                            modifier = Modifier.align(Alignment.TopEnd).size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xCC000000)),
                        ) { Icon(Icons.Filled.Close, contentDescription = "Togli la foto", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
        }
        androidx.compose.foundation.text.BasicTextField(
            value = text,
            onValueChange = onText,
            textStyle = androidx.compose.ui.text.TextStyle(color = C.text, fontSize = 15.sp),
            cursorBrush = SolidColor(C.accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        if (laterCount > 0) Text(
            if (laterCount == 1) "Aggiornando, il messaggio successivo verrà tolto dalla chat." else "Aggiornando, i $laterCount messaggi successivi verranno tolti dalla chat.",
            color = C.dim, fontSize = 12.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.cancelEdit() }) { Text("Annulla", color = C.dim) }
            androidx.compose.material3.Button(
                onClick = { vm.send(text) },
                enabled = (text.isNotBlank() || vm.pending.isNotEmpty()) && !vm.sending,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text("Aggiorna") }
        }
    }
}

/** Sotto ogni risposta del Coach: Rigenera e Modello migliore. Agire su una risposta vecchia toglie ciò che viene dopo (con conferma). */
@Composable
private fun AnswerActions(vm: MainViewModel, msg: app.pulse.data.ChatMessage, msgIndex: Int, canAct: Boolean, onRegenerate: (Int?) -> Unit) {
    var bestMenu by remember { mutableStateOf(false) }
    val answeredTier = vm.tierOfModel(msg.modelId)
    val showBest = answeredTier != null && answeredTier < Tier.PRO
    val link = androidx.compose.ui.text.font.FontWeight.SemiBold
    Column(Modifier.fillMaxWidth(0.85f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        msg.modelLabel?.let { Text(it, color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp)) }
        if (canAct) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Rigenera", color = C.accent, fontSize = 12.sp, fontWeight = link,
                modifier = Modifier.clickable { onRegenerate(null) }.padding(horizontal = 4.dp, vertical = 6.dp))
            if (showBest) Box {
                Text("Modello migliore", color = C.accent, fontSize = 12.sp, fontWeight = link,
                    modifier = Modifier.clickable {
                        if (answeredTier == Tier.FAST) bestMenu = true else onRegenerate(Tier.PRO)
                    }.padding(horizontal = 4.dp, vertical = 6.dp))
                DropdownMenu(expanded = bestMenu, onDismissRequest = { bestMenu = false }) {
                    DropdownMenuItem(text = { Text("Normale (modelli Flash)") }, onClick = { bestMenu = false; onRegenerate(Tier.NORMAL) })
                    DropdownMenuItem(text = { Text("Pro (Hydrogen)") }, onClick = { bestMenu = false; onRegenerate(Tier.PRO) })
                }
            }
        }
    }
}

/** Card di un'azione proposta dal coach: si conferma con un tocco, oppure si apre per correggere i valori. */
@Composable
internal fun ActionCard(
    action: CoachAction,
    onUndo: () -> Unit = {},
    ranker: ((String) -> List<app.pulse.data.HevyRoutine.Scored>)? = null,
    onApply: (CoachAction) -> Unit,
) {
    val spec = CoachActions.specs[action.tag] ?: return
    var editing by remember { mutableStateOf(false) }
    val wasSaved = remember { action.saved }
    val choices = remember { mutableStateMapOf<Int, String>() }
    val isRoutine = action.tag == "ROUTINE_HEVY" && ranker != null
    // Ogni esercizio parte con il nome vero di Hevy (o quello scelto da te): la routine non fallisce per un nome sbagliato.
    val send: (CoachAction) -> Unit = { a ->
        if (isRoutine) {
            val planned = app.pulse.data.HevyRoutine.parse(a.fields["esercizi"].orEmpty())
            val text = planned.mapIndexed { i, p ->
                val title = choices[i] ?: ranker!!(p.name).firstOrNull()?.takeIf { it.score >= app.pulse.data.HevyRoutine.MIN_SCORE }?.template?.title ?: p.name
                p.copy(name = title).text()
            }.joinToString("; ")
            onApply(a.copy(fields = a.fields + ("esercizi" to text)))
        } else onApply(a)
    }
    val editable = spec.fields.any { !it.hidden && (!spec.onlyPresent || it.key in action.fields) }
    Column(
        Modifier
            .fillMaxWidth(0.92f)
            .glass(RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(spec.title, color = C.dim, fontSize = 12.sp)
                val lines = spec.summary(action.fields).split("\n", limit = 2)
                Text(
                    lines[0],
                    color = C.text,
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (lines.size > 1) Text(lines[1], color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
            if (!action.saved && editable && !spec.destructive) {
                IconButton(onClick = { editing = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Modifica", tint = C.dim)
                }
            }
        }
        if (isRoutine) RoutineRows(action, ranker!!, choices, canChange = !action.saved)
        if (spec.auto && action.saved) {
            if (action.fields["stato"] == "annullato") {
                Text("Annullato", color = C.dim, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppliedCheck(C.recovery, animate = !wasSaved, modifier = Modifier.padding(end = 8.dp))
                    Text(spec.doneText, color = C.recovery, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = onUndo) { Text("Annulla", color = C.accent) }
                }
            }
        } else if (action.saved) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppliedCheck(C.recovery, animate = !wasSaved, modifier = Modifier.padding(end = 8.dp))
                Text(spec.doneText, color = C.recovery, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = { send(action) },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (spec.destructive) C.bad else C.accent, contentColor = if (spec.destructive) Color.White else C.onAccent),
            ) { Text(spec.button, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
        }
    }
    if (editing) ActionEditSheet(action, spec, { editing = false }) { edited ->
        editing = false
        send(edited)
    }
}

/** Gli esercizi della routine in colonna: nome di Hevy a sinistra, serie e peso a destra; un tocco per scegliere un altro esercizio. */
@Composable
private fun RoutineRows(
    action: CoachAction,
    ranker: (String) -> List<app.pulse.data.HevyRoutine.Scored>,
    choices: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, String>,
    canChange: Boolean,
) {
    val planned = app.pulse.data.HevyRoutine.parse(action.fields["esercizi"].orEmpty())
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        planned.forEachIndexed { i, p ->
            val options = ranker(p.name)
            val auto = options.firstOrNull()?.takeIf { it.score >= app.pulse.data.HevyRoutine.MIN_SCORE }
            val shown = choices[i] ?: auto?.template?.title
            var open by remember { mutableStateOf(false) }
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.dim.copy(alpha = 0.18f)))
            Row(
                Modifier.fillMaxWidth().then(if (canChange && options.isNotEmpty()) Modifier.clickable { open = true } else Modifier).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(shown ?: p.name, color = if (shown == null) C.bad else C.text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    when {
                        shown == null -> Text("Non esiste in Hevy: la lascio fuori", color = C.bad, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        !shown.equals(p.name, ignoreCase = true) -> Text("scritto dal Coach: ${p.name}", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (canChange && options.isNotEmpty()) Text("Tocca per cambiare", color = C.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${p.sets}×${p.reps}", color = C.text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    p.kg?.let { Text(app.pulse.data.Hevy.fmtKg(it) + " kg", color = C.dim, fontSize = 12.sp) }
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    options.forEach { o ->
                        DropdownMenuItem(text = { Text(o.template.title) }, onClick = { choices[i] = o.template.title; open = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionEditSheet(action: CoachAction, spec: ActionSpec, onDismiss: () -> Unit, onSave: (CoachAction) -> Unit) {
    val shown = spec.fields.filter { !it.hidden && (!spec.onlyPresent || it.key in action.fields) }
    val values = remember { mutableStateMapOf<String, String>().apply { shown.forEach { put(it.key, action.fields[it.key] ?: "") } } }
    DetailSheet(onDismiss) {
        Text(spec.title, color = C.text, fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Text("Sono proposte del coach: correggile se serve.", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { f ->
                if (f.time) TimeChoice(f, values[f.key] ?: "") { values[f.key] = it }
                else GlassField(
                    values[f.key] ?: "",
                    { v -> values[f.key] = if (f.numeric) v.filter { it.isDigit() || it == '.' || it == ',' } else v },
                    label = { Text(f.label) },
                    singleLine = true,
                    keyboardOptions = if (f.numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
                )
            }
        }
        Button(
            onClick = {
                val merged = action.fields.toMutableMap()
                shown.forEach { f -> values[f.key]?.let { merged[f.key] = it } }
                onSave(action.copy(fields = merged))
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
        ) { Text(spec.button, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
    }
}

/** Campo orario di una card del Coach: selettore d'orario più le eventuali parole ammesse. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TimeChoice(field: app.pulse.data.ActionField, value: String, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(field.label, color = C.dim, fontSize = 12.sp)
        TimeButton(value, onPick, Modifier.fillMaxWidth())
        if (field.choices.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field.choices.forEach { c ->
                androidx.compose.material3.FilterChip(
                    selected = value.equals(c, ignoreCase = true), onClick = { onPick(c) },
                    label = { Text(c.replaceFirstChar { it.uppercase() }) },
                )
            }
        }
    }
}

/** Slider a tre posizioni sopra la casella dei messaggi: Veloce, Normale e Pro. */
@Composable
internal fun LevelSlider(level: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.card).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Tier.names.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (i == level) C.accent else Color.Transparent).clickable { onChange(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (i == level) C.onAccent else C.dim, fontSize = 13.sp, fontWeight = if (i == level) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal)
                }
            }
        }
    }
}
