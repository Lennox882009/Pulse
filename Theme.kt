package app.pulse.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object C {
    val bg = Color(0xFF0B0B0F)
    val card = Color(0xFF16161D)
    val cardHi = Color(0xFF1F1F29)
    val text = Color(0xFFF4F4F7)
    val dim = Color(0xFF9A9AAB)
    val recovery = Color(0xFF22C55E)
    val strain = Color(0xFF3B82F6)
    val sleep = Color(0xFFA78BFA)
    val warn = Color(0xFFF59E0B)
    val bad = Color(0xFFEF4444)
    val deep = Color(0xFF6D4AE0)
    val rem = Color(0xFFC4B5FD)
    val light = Color(0xFF8B7BD8)
    val awake = Color(0xFF52526A)

    fun recoveryColor(r: Int): Color = when {
        r >= 67 -> recovery
        r >= 34 -> warn
        else -> bad
    }
}

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.recovery,
            onPrimary = Color.Black,
            background = C.bg,
            onBackground = C.text,
            surface = C.card,
            onSurface = C.text,
            surfaceVariant = C.cardHi,
            onSurfaceVariant = C.dim,
        ),
        content = content,
    )
}
