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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Sfondo pieno, nero profondo nel tema scuro. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, color: Color = C.bg) {
    Box(modifier.fillMaxSize().background(color))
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

/**
 * Barra di navigazione fluttuante di vetro. L'indicatore è uno solo e scivola da una voce all'altra:
 * con [position] (pagina + frazione di scorrimento) segue il dito durante lo swipe, senza va alla voce [selected] con una molla.
 */
@Composable
fun GlassNavBar(
    titles: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    position: (() -> Float)? = null,
) {
    val p = C.palette
    val tick = rememberTick()
    val lefts = remember { mutableStateListOf<Float>().apply { repeat(titles.size) { add(0f) } } }
    val widths = remember { mutableStateListOf<Float>().apply { repeat(titles.size) { add(0f) } } }
    var barLeft by remember { mutableFloatStateOf(0f) }
    val springPos by animateFloatAsState(
        selected.coerceAtLeast(0).toFloat(),
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "navPos",
    )
    val visible by animateFloatAsState(if (selected >= 0) 1f else 0f, label = "navVisible")
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, bottom = 12.dp, top = 6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(p.navTint)
                .border(1.dp, C.line, RoundedCornerShape(34.dp))
                .onGloballyPositioned { barLeft = it.positionInRoot().x },
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer { alpha = visible }
                    .offset {
                        val pos = (position?.invoke() ?: springPos).coerceIn(0f, (titles.size - 1).toFloat())
                        val i = pos.toInt().coerceAtMost(titles.size - 1)
                        val j = (i + 1).coerceAtMost(titles.size - 1)
                        val f = pos - i
                        IntOffset((lefts[i] + (lefts[j] - lefts[i]) * f).roundToInt(), 0)
                    }
                    .layout { measurable, constraints ->
                        val pos = (position?.invoke() ?: springPos).coerceIn(0f, (titles.size - 1).toFloat())
                        val i = pos.toInt().coerceAtMost(titles.size - 1)
                        val j = (i + 1).coerceAtMost(titles.size - 1)
                        val w = (widths[i] + (widths[j] - widths[i]) * (pos - i)).roundToInt().coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(p.accent),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                titles.forEachIndexed { i, title ->
                    val on = i == selected
                    val tint by animateColorAsState(if (on) p.onAccent else p.dim, label = "navTint")
                    val scale by animateFloatAsState(
                        if (on) 1f else 0.92f,
                        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                        label = "navScale",
                    )
                    Column(
                        Modifier
                            .onGloballyPositioned {
                                lefts[i] = it.positionInRoot().x - barLeft
                                widths[i] = it.size.width.toFloat()
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .defaultMinSize(minWidth = 56.dp)
                            .height(52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { if (i != selected) tick(); onSelect(i) }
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
}

/**
 * Interruttore di Pulse: il pallino scivola con una molla e, mentre si muove, si allunga e si schiaccia
 * (squash and stretch); mentre lo si tiene premuto si ingrandisce un poco. Sostituisce l'interruttore di Material.
 */
@Composable
fun PulseSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = C.palette
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pos by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "switchPos",
    )
    val grow by animateFloatAsState(
        if (pressed) 1f else 0f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "switchPress",
    )
    val track by animateColorAsState(if (checked) p.accent else p.text.copy(alpha = 0.12f), label = "switchTrack")
    val thumb by animateColorAsState(if (checked) p.onAccent else p.dim, label = "switchThumb")
    val trackW = 52.dp
    val trackH = 32.dp
    val pad = 6.dp
    // 0 agli estremi, 1 a metà corsa: è lì che il pallino è più lungo e più basso.
    val progress = (if (checked) pos else 1f - pos).coerceIn(0f, 1f)
    val stretch = 4f * progress * (1f - progress)
    val w = 20.dp + 12.dp * stretch + 4.dp * grow
    val h = 20.dp - 5.dp * stretch + 2.dp * grow
    val x = (pad + (trackW - pad * 2 - w) * pos).coerceIn(2.dp, trackW - 2.dp - w)
    val tick = rememberTick()
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked, enabled = enabled, role = Role.Switch,
            interactionSource = source, indication = null, onValueChange = { tick(); onCheckedChange(it) },
        )
    } else Modifier
    Box(
        modifier.sizeIn(minWidth = trackW, minHeight = 48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.then(toggle),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(trackW, trackH).clip(CircleShape).background(track).border(1.dp, C.line, CircleShape)) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = x)
                    .size(w, h)
                    .clip(CircleShape)
                    .background(thumb),
            )
        }
    }
}
