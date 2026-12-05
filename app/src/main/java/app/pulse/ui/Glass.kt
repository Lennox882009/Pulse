package app.pulse.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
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

/** Sfondo pieno, nero profondo nel tema scuro. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(C.bg))
}

/** Card piena e sobria: superficie opaca con bordo sottile. Il vetro resta solo su barra in basso e popup. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), @Suppress("UNUSED_PARAMETER") elevation: Dp = 0.dp): Modifier = composed {
    this
        .clip(shape)
        .background(C.card)
        .border(1.dp, C.line, shape)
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
            delay(index * 70L)
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessVeryLow),
        label = "cascade",
    )
    this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 56.dp.toPx()
        val sc = 0.94f + 0.06f * progress
        scaleX = sc
        scaleY = sc
    }
}

/** Pulsante tondo di vetro, per le azioni della barra in alto. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .glass(CircleShape)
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
                .clip(RoundedCornerShape(34.dp))
                .background(p.navTint)
                .border(1.dp, C.line, RoundedCornerShape(34.dp))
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
