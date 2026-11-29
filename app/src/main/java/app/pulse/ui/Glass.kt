package app.pulse.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Sfondo a sfumature colorate che si spostano lentamente. Fermo con "Rimuovi animazioni". */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val motion = rememberMotionEnabled()
    val phase: State<Float> = if (motion) {
        val transition = rememberInfiniteTransition(label = "aurora")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart),
            label = "auroraPhase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val p = C.palette
    Canvas(modifier.fillMaxSize().background(p.bg)) {
        val a = (2 * PI * phase.value).toFloat()
        val w = size.width
        val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, color: Color) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.copy(alpha = p.blobAlpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }
        blob(w * 0.15f + sin(a) * w * 0.12f, h * 0.12f + cos(a) * h * 0.06f, w * 0.9f, p.blob1)
        blob(w * 0.95f + cos(a + 1f) * w * 0.10f, h * 0.45f + sin(a + 1f) * h * 0.07f, w * 0.95f, p.blob2)
        blob(w * 0.30f + sin(a + 2f) * w * 0.10f, h * 0.95f + cos(a + 2f) * h * 0.05f, w * 0.95f, p.blob3)
    }
}

/**
 * Materiale "vetro": velo traslucido con gradiente, bordo luminoso, riflesso sul bordo alto e ombra morbida.
 * Lo sfondo è già sfumato e liscio, quindi basta la trasparenza: non serve sfocare ciò che sta dietro.
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), elevation: Dp = 12.dp): Modifier = composed {
    val p = C.palette
    this
        .shadow(elevation, shape, ambientColor = p.glassShadow, spotColor = p.glassShadow)
        .clip(shape)
        .background(Brush.linearGradient(listOf(p.glassTop, p.glassBottom)))
        .border(1.dp, Brush.linearGradient(listOf(p.glassBorder, p.glassBorder.copy(alpha = p.glassBorder.alpha * 0.35f))), shape)
        .drawBehind {
            val y = 0.5.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, p.glassHighlight, Color.Transparent),
                    startX = size.width * 0.1f,
                    endX = size.width * 0.9f,
                ),
                start = Offset(size.width * 0.1f, y),
                end = Offset(size.width * 0.9f, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
}

/** Tocco con la card che si abbassa al 97% e rimbalza, più una vibrazione leggera. */
fun Modifier.pressScale(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Entrata a cascata: ogni elemento sale e appare con 45 ms di ritardo rispetto al precedente. */
fun Modifier.cascade(index: Int): Modifier = composed {
    val motion = rememberMotionEnabled()
    var shown by remember { mutableStateOf(!motion) }
    LaunchedEffect(Unit) {
        if (!shown) {
            delay(index * 45L)
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "cascade",
    )
    this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 28.dp.toPx()
    }
}

/** Pulsante tondo di vetro, per le azioni della barra in alto. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .glass(CircleShape, elevation = 6.dp)
            .pressScale(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = C.text, modifier = Modifier.size(20.dp))
    }
}

/** Barra di navigazione fluttuante di vetro con indicatore a molla. */
@Composable
fun GlassNavBar(
    titles: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val p = C.palette
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, bottom = 12.dp, top = 6.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .glass(RoundedCornerShape(34.dp), elevation = 16.dp)
                .background(p.navTint)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            titles.forEachIndexed { i, title ->
                val on = i == selected
                val fill by animateColorAsState(if (on) p.accent else Color.Transparent, label = "navFill")
                val tint by animateColorAsState(if (on) p.onAccent else p.dim, label = "navTint")
                val scale by animateFloatAsState(
                    if (on) 1f else 0.92f,
                    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "navScale",
                )
                Column(
                    Modifier
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .defaultMinSize(minWidth = 56.dp)
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(fill)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(i) }
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(icons[i], contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
                    Text(title, color = tint, fontSize = 10.sp)
                }
            }
        }
    }
}
