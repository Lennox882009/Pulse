package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fondo di una scheda che appartiene a un argomento (sonno, allenamento, corpo): il suo colore, appena accennato. */
fun topicFill(color: Color): Color = color.copy(alpha = if (C.isLight) 0.09f else 0.11f).compositeOver(C.card)

/** Titolo di sezione di un argomento: barretta del suo colore, titolo grande e, se serve, "Apri". */
@Composable
fun TopicHeader(title: String, color: Color, hint: String? = null, onOpen: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(6.dp).height(24.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(
            title,
            color = if (C.isLight) color else lerp(color, Color.White, 0.35f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (hint != null) Text(hint, color = C.dim, fontSize = 12.sp)
        if (onOpen != null) TextButton(onClick = onOpen) { Text("Apri", color = C.accent, fontSize = 13.sp) }
    }
}
