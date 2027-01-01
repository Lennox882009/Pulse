package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Cinque tasti da 1 a 5: quello scelto si colora con l'accento. */
@Composable
fun RatingButtons(
    selected: Int?,
    modifier: Modifier = Modifier,
    range: IntRange = 1..5,
    color: Color = C.accent,
    onColor: Color = C.onAccent,
    onSelect: (Int) -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        range.forEach { n ->
            val on = selected == n
            // Un velo invece di un colore pieno: cardHi è uguale al fondo dei fogli (e, nel chiaro, alle schede) e i tasti non si vedevano.
            val idle = C.text.copy(alpha = if (C.isLight) 0.06f else 0.08f)
            val bg by animateColorAsState(if (on) color else idle, label = "rate")
            val fg by animateColorAsState(if (on) onColor else C.text, label = "rateText")
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .clickable { onSelect(n) },
                contentAlignment = Alignment.Center,
            ) { Text("$n", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

fun effortWord(n: Int?): String = when (n) {
    1 -> "molto facile"
    2 -> "facile"
    3 -> "medio"
    4 -> "duro"
    5 -> "massimo sforzo"
    else -> ""
}

fun feelingWord(n: Int?): String = when (n) {
    1 -> "distrutto"
    2 -> "stanco"
    3 -> "così così"
    4 -> "in forma"
    5 -> "al top"
    else -> ""
}

/** Spiegazione dei cinque voti, mostrata sotto i tasti. */
const val EFFORT_LEGEND = "1 Molto leggero · 2 Leggero · 3 Moderato · 4 Duro · 5 Massimale"
const val RECOVERY_LEGEND = "1 Esausto · 2 Stanco · 3 Normale · 4 Riposato · 5 Al top"
