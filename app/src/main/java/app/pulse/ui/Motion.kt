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

/**
 * Valore che raggiunge [target] con una molla. Parte da zero alla prima comparsa e quando il dato cambia,
 * non a ogni rotazione dello schermo: [id] identifica l'elemento per ricordare che l'animazione è già stata vista.
 */
@Composable
fun rememberSpringValue(target: Float, id: String): Float {
    val motion = rememberMotionEnabled()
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
    return anim.value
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
