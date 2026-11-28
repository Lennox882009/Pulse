package app.pulse.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Blocco con riflesso che scorre. Con "Rimuovi animazioni" resta fermo. */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp)) {
    val motion = rememberMotionEnabled()
    val shift = if (motion) {
        val t = rememberInfiniteTransition(label = "shimmer")
        val v by t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmerShift",
        )
        v
    } else {
        0.5f
    }
    val start = -400f + 1200f * shift
    Box(
        modifier
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(C.card, C.cardHi, C.card), startX = start, endX = start + 400f)),
    )
}

/** Schermata di attesa con la stessa struttura di Oggi, al posto del cerchio che gira. */
@Composable
fun SkeletonScreen() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShimmerBox(Modifier.fillMaxWidth().height(170.dp), RoundedCornerShape(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShimmerBox(Modifier.weight(1f).height(96.dp), RoundedCornerShape(20.dp))
            ShimmerBox(Modifier.weight(1f).height(96.dp), RoundedCornerShape(20.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShimmerBox(Modifier.weight(1f).height(96.dp), RoundedCornerShape(20.dp))
            ShimmerBox(Modifier.weight(1f).height(96.dp), RoundedCornerShape(20.dp))
        }
    }
}
