package app.pulse.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch

/** False se l'utente ha disattivato le animazioni nel sistema ("Rimuovi animazioni"). */
@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        }.getOrDefault(true)
    }
}

/** Vero dopo un cambio di giorno: i valori si mostrano subito, senza risalire mentre la pagina ricompare. */
val LocalSnapValues = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Valore che raggiunge [target] con una molla. Parte da zero alla prima comparsa e quando il dato cambia,
 * non a ogni rotazione dello schermo: [id] identifica l'elemento per ricordare che l'animazione è già stata vista.
 */
@Composable
fun rememberSpringValue(target: Float, id: String): Float {
    val motion = rememberMotionEnabled() && !LocalSnapValues.current
    var played by rememberSaveable(id) { mutableStateOf(false) }
    val anim = remember { Animatable(if (!motion || played) target else 0f) }
    LaunchedEffect(target, motion) {
        if (!motion) {
            anim.snapTo(target)
        } else {
            anim.animateTo(target, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
        }
        played = true
    }
    return if (motion) anim.value else target
}

/** Scorrimento orizzontale oltre ~96 dp: a destra chiama [onRight], a sinistra [onLeft]. Non toglie i gesti ai figli. */
fun Modifier.swipeHorizontal(onLeft: () -> Unit = {}, onRight: () -> Unit = {}): Modifier = pointerInput(onLeft, onRight) {
    var total = 0f
    val threshold = 96.dp.toPx()
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            if (total > threshold) onRight() else if (total < -threshold) onLeft()
            total = 0f
        },
        onDragCancel = { total = 0f },
    ) { _, dx -> total += dx }
}

/** Vibrazione leggera da dare quando una scelta cambia (selettore, interruttore, scheda). */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

/**
 * Piccolo «pop» (ingrandisce e torna) ogni volta che [key] cambia dopo la prima comparsa.
 * Non parte alla prima apertura né con le animazioni di sistema disattivate.
 */
fun Modifier.popOn(key: Any?, peak: Float = 1.12f): Modifier = composed {
    val motion = rememberMotionEnabled()
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) { first = false; return@LaunchedEffect }
        if (!motion) return@LaunchedEffect
        scale.snapTo(peak)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Giorno per cui la comparsa a cascata delle schede è già stata mostrata in questo avvio. */
private object EntranceSeen {
    var day: String? = null
}

/**
 * Comparsa a cascata: la scheda sale di qualche dp e appare, con 40 ms di ritardo per posto ([index]).
 * Si vede solo alla prima apertura del giorno, non a ogni ritorno sulla schermata.
 */
fun Modifier.enterStagger(index: Int): Modifier = composed {
    val motion = rememberMotionEnabled()
    val today = remember { java.time.LocalDate.now().toString() }
    val play = remember { motion && EntranceSeen.day != today }
    val p = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (play) {
            kotlinx.coroutines.delay(index * 40L)
            p.animateTo(1f, androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        EntranceSeen.day = today
    }
    graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * 24.dp.toPx()
    }
}

/** Tre puntini che pulsano uno dopo l'altro: «il coach sta scrivendo». Fermi se le animazioni sono disattivate. */
@Composable
fun TypingDots(color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "typing")
    androidx.compose.foundation.layout.Row(
        modifier.withDescription("Il coach sta scrivendo"),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            val a by t.animateFloat(
                0.3f, 1f,
                androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.keyframes {
                        durationMillis = 1200
                        0.3f at (i * 160)
                        1f at (i * 160 + 260)
                        0.3f at (i * 160 + 560)
                    },
                ),
                label = "dot$i",
            )
            val v = if (motion) a else 0.6f
            androidx.compose.foundation.layout.Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer { alpha = v; scaleX = 0.75f + 0.25f * v; scaleY = 0.75f + 0.25f * v }
                    .background(color, androidx.compose.foundation.shape.CircleShape),
            )
        }
    }
}

private fun Modifier.withDescription(text: String): Modifier =
    this.then(Modifier.semantics { contentDescription = text })

/** Spunta che si disegna (e fa un piccolo pop) quando un'azione viene applicata. Se [animate] è falso appare già completa. */
@Composable
fun AppliedCheck(color: androidx.compose.ui.graphics.Color, animate: Boolean, modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val go = animate && motion
    val draw = remember { Animatable(if (go) 0f else 1f) }
    val pop = remember { Animatable(if (go) 0.6f else 1f) }
    LaunchedEffect(Unit) {
        if (go) {
            launch { pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium)) }
            draw.animateTo(1f, androidx.compose.animation.core.tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }
    androidx.compose.foundation.Canvas(modifier.size(20.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        drawCircle(color.copy(alpha = 0.18f))
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.68f)
            lineTo(size.width * 0.74f, size.height * 0.34f)
        }
        val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
        val seg = androidx.compose.ui.graphics.Path()
        measure.getSegment(0f, measure.length * draw.value, seg, true)
        drawPath(
            seg, color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}
