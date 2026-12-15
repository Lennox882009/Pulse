package app.pulse.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.LiveState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Icona del microfono (non c'è nel set base delle icone). */
internal val MicIcon: ImageVector by lazy {
    ImageVector.Builder("Mic", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"),
        fill = SolidColor(Color.Black),
    ).build()
}

/** Microfono sbarrato: il microfono è silenziato. */
internal val MicOffIcon: ImageVector by lazy {
    ImageVector.Builder("MicOff", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"),
        fill = SolidColor(Color.Black),
    ).addPath(
        pathData = addPathNodes("M3.2,4.6L4.6,3.2L20.8,19.4L19.4,20.8z"),
        fill = SolidColor(Color.Black),
    ).build()
}

/** Icona della fotocamera. */
internal val CameraIcon: ImageVector by lazy {
    ImageVector.Builder("Camera", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9z M12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z"),
        fill = SolidColor(Color.Black),
        pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
    ).build()
}

/** Icona a barre: avvia la conversazione a voce. */
internal val WaveIcon: ImageVector by lazy {
    ImageVector.Builder("Wave", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M3,10h2v4H3z M7,6h2v12H7z M11,3h2v18h-2z M15,7h2v10h-2z M19,10h2v4h-2z"),
        fill = SolidColor(Color.Black),
    ).build()
}

private fun stateText(s: LiveState?): String = when (s) {
    LiveState.Connecting -> "Mi collego…"
    LiveState.Listening -> "Ti ascolto"
    LiveState.Thinking -> "Sto pensando…"
    LiveState.Speaking -> "Parlo"
    LiveState.Error -> "Problema di connessione"
    else -> ""
}

/** Sfera che respira e si deforma seguendo il volume: quello del microfono mentre parli, quello del coach mentre risponde. */
@Composable
fun VoiceOrb(level: Float, state: LiveState?, modifier: Modifier = Modifier) {
    val lvl by animateFloatAsState(level, tween(110), label = "livello")
    val transition = rememberInfiniteTransition(label = "sfera")
    val p1 by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "fase1")
    val p2 by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(4300, easing = LinearEasing)), label = "fase2")
    val breathe by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "respiro")
    val (c1, c2) = when (state) {
        LiveState.Speaking -> C.sleep to C.accent
        LiveState.Thinking -> C.strain to C.accent
        LiveState.Connecting, LiveState.Error, null -> C.dim to C.accent
        else -> C.accent to C.recovery
    }
    val calm = state == LiveState.Thinking || state == LiveState.Connecting || state == LiveState.Error || state == null
    Canvas(modifier) {
        val c = center
        val base = size.minDimension * 0.27f
        val amp = if (calm) 0.10f + 0.04f * breathe else 0.05f + 0.34f * lvl
        val scale = 1f + (if (calm) 0.06f * breathe else 0.12f * lvl)
        val glow = base * 2.4f * scale
        drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.32f), Color.Transparent), center = c, radius = glow), radius = glow, center = c)
        fun blob(k: Float, a1: Float, a2: Float, brush: Brush) {
            val path = Path()
            val n = 96
            for (i in 0..n) {
                val a = (i * 2.0 * PI / n).toFloat()
                val r = base * scale * (1f + amp * 0.6f * sin(3f * a + a1 * k) + amp * 0.5f * sin(2f * a - a2 * k) + 0.03f * sin(5f * a + a2))
                val x = c.x + r * cos(a)
                val y = c.y + r * sin(a)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, brush)
        }
        blob(1f, p1, p2, Brush.radialGradient(listOf(c1.copy(alpha = 0.95f), c2.copy(alpha = 0.75f)), center = c, radius = base * 1.5f))
        blob(-1.3f, p2, p1, Brush.radialGradient(listOf(c2.copy(alpha = 0.55f), c1.copy(alpha = 0.10f)), center = Offset(c.x, c.y - base * 0.2f), radius = base * 1.6f))
        blob(0.8f, p1, -p2, Brush.radialGradient(listOf(Color.White.copy(alpha = 0.40f), Color.Transparent), center = Offset(c.x - base * 0.2f, c.y - base * 0.3f), radius = base * 0.9f))
    }
}

private fun pendingCards(vm: MainViewModel): Int {
    val last = vm.chat.lastOrNull { it.role == "model" } ?: return 0
    return last.actions.count { a -> !a.saved }
}

/** Conversazione a voce: schermata intera con la sfera, oppure una barra in alto quando è ridotta. */
@Composable
fun VoiceOverlay(vm: MainViewModel) {
    val state = vm.voiceState ?: return
    if (vm.voiceMinimized) VoiceMiniBar(vm, state) else VoiceFull(vm, state)
}

@Composable
private fun VoiceFull(vm: MainViewModel, state: LiveState) {
    BackHandler { vm.voiceMinimized = true }
    var modelMenu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        vm.voiceCameraOpen = false
        if (ok) cameraUri?.let { vm.sendVoicePhoto(it) }
    }
    fun launchCamera() {
        val dir = java.io.File(context.cacheDir, "camera").also { it.mkdirs() }
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", java.io.File.createTempFile("foto", ".jpg", dir))
        cameraUri = uri
        vm.voiceCameraOpen = true
        camera.launch(uri)
    }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera()
    }
    val lastIdx = vm.chat.indexOfLast { it.role == "model" }
    val actions = if (lastIdx >= 0) vm.chat[lastIdx].actions else emptyList()
    Box(
        Modifier.fillMaxSize().background(C.bg).pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.voiceMinimized = true }) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Riduci", tint = C.text)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        (vm.voiceModel?.label ?: "Voce") + if (vm.voiceModels.size > 1) "  ▾" else "",
                        color = C.dim, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = vm.voiceModels.size > 1) { modelMenu = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        vm.voiceModels.forEach { m ->
                            DropdownMenuItem(text = { Text(m.label) }, onClick = { modelMenu = false; vm.chooseVoiceModel(m) })
                        }
                    }
                }
                Box(Modifier.size(48.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                VoiceOrb(vm.voiceLevel, state, Modifier.size(300.dp))
            }
            Text(stateText(state), color = C.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                vm.voiceCaption,
                color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 6, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp).heightIn(min = 60.dp),
            )
            if (actions.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    actions.forEachIndexed { ai, a ->
                        ActionCard(a, onUndo = { vm.undoAuto(lastIdx, ai) }, ranker = vm::hevyRanked) { edited -> vm.applyCoachAction(lastIdx, ai, edited) }
                    }
                }
            }
            Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
                        else cameraPermission.launch(android.Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.size(60.dp).clip(CircleShape).background(C.card),
                ) { Icon(CameraIcon, contentDescription = "Scatta una foto e mostrala al coach", tint = C.text) }
                IconButton(
                    onClick = { vm.toggleVoiceMute() },
                    modifier = Modifier.size(60.dp).clip(CircleShape).background(if (vm.voiceMuted) C.bad.copy(alpha = 0.85f) else C.card),
                ) { Icon(if (vm.voiceMuted) MicOffIcon else MicIcon, contentDescription = if (vm.voiceMuted) "Riattiva il microfono" else "Silenzia il microfono", tint = if (vm.voiceMuted) Color.White else C.text) }
                IconButton(
                    onClick = { vm.stopVoice() },
                    modifier = Modifier.size(68.dp).clip(CircleShape).background(C.bad),
                ) { Icon(Icons.Filled.Close, contentDescription = "Termina la conversazione", tint = Color.White) }
            }
        }
    }
}

@Composable
private fun VoiceMiniBar(vm: MainViewModel, state: LiveState) {
    val cards = pendingCards(vm)
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .padding(top = 6.dp, start = 12.dp, end = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(C.sheet)
                .clickable { vm.voiceMinimized = false }
                .padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoiceOrb(vm.voiceLevel, state, Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(stateText(state), color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (cards > 0) Text(if (cards == 1) "1 card da confermare" else "$cards card da confermare", color = C.accent, fontSize = 12.sp)
                else if (vm.voiceCaption.isNotBlank()) Text(vm.voiceCaption, color = C.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { vm.toggleVoiceMute() }, modifier = Modifier.size(40.dp)) {
                Icon(if (vm.voiceMuted) MicOffIcon else MicIcon, contentDescription = if (vm.voiceMuted) "Riattiva il microfono" else "Silenzia il microfono", tint = if (vm.voiceMuted) C.bad else C.dim)
            }
            IconButton(onClick = { vm.stopVoice() }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Termina la conversazione", tint = C.bad)
            }
        }
    }
}
