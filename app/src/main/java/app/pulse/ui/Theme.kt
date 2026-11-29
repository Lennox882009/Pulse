package app.pulse.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.core.view.WindowCompat

/** Insieme di colori di un tema. */
data class Palette(
    val bg: Color,
    val card: Color,
    val cardHi: Color,
    val text: Color,
    val dim: Color,
    val recovery: Color,
    val strain: Color,
    val sleep: Color,
    val warn: Color,
    val bad: Color,
    val deep: Color,
    val rem: Color,
    val light: Color,
    val awake: Color,
    val isLight: Boolean,
)

private val DarkPalette = Palette(
    bg = Color(0xFF0B0B0F),
    card = Color(0xFF16161D),
    cardHi = Color(0xFF1F1F29),
    text = Color(0xFFF4F4F7),
    dim = Color(0xFF9A9AAB),
    recovery = Color(0xFF22C55E),
    strain = Color(0xFF3B82F6),
    sleep = Color(0xFFA78BFA),
    warn = Color(0xFFF59E0B),
    bad = Color(0xFFEF4444),
    deep = Color(0xFF6D4AE0),
    rem = Color(0xFFC4B5FD),
    light = Color(0xFF8B7BD8),
    awake = Color(0xFF52526A),
    isLight = false,
)

private val AmoledPalette = DarkPalette.copy(
    bg = Color.Black,
    card = Color(0xFF0E0E12),
    cardHi = Color(0xFF17171D),
)

private val LightPalette = Palette(
    bg = Color(0xFFF6F6F9),
    card = Color(0xFFFFFFFF),
    cardHi = Color(0xFFEDEDF3),
    text = Color(0xFF14141A),
    dim = Color(0xFF626272),
    recovery = Color(0xFF15803D),
    strain = Color(0xFF2563EB),
    sleep = Color(0xFF7C3AED),
    warn = Color(0xFFB45309),
    bad = Color(0xFFDC2626),
    deep = Color(0xFF5B3FD0),
    rem = Color(0xFF8B6FE0),
    light = Color(0xFF7C6BCF),
    awake = Color(0xFFA0A0B5),
    isLight = true,
)

/**
 * Colori semantici usati da tutta l'app. Leggono la palette del tema attivo, impostata da [PulseTheme]
 * prima che il contenuto venga composto (non è uno stato: al cambio tema tutto il contenuto viene ricomposto).
 */
object C {
    @Volatile
    internal var palette: Palette = DarkPalette

    val bg get() = palette.bg
    val card get() = palette.card
    val cardHi get() = palette.cardHi
    val text get() = palette.text
    val dim get() = palette.dim
    val recovery get() = palette.recovery
    val strain get() = palette.strain
    val sleep get() = palette.sleep
    val warn get() = palette.warn
    val bad get() = palette.bad
    val deep get() = palette.deep
    val rem get() = palette.rem
    val light get() = palette.light
    val awake get() = palette.awake

    fun recoveryColor(r: Int): Color = when {
        r >= 67 -> recovery
        r >= 34 -> warn
        else -> bad
    }
}

object ThemeModes {
    const val AUTO = "auto"
    const val DARK = "dark"
    const val AMOLED = "amoled"
    const val LIGHT = "light"
    const val DYNAMIC = "dynamic"
    val all = listOf(
        AUTO to "Automatico",
        DARK to "Scuro",
        AMOLED to "AMOLED",
        LIGHT to "Chiaro",
        DYNAMIC to "Colori dinamici",
    )
}

private fun schemeFor(p: Palette): ColorScheme =
    if (p.isLight) {
        lightColorScheme(
            primary = p.recovery, onPrimary = Color.White, background = p.bg, onBackground = p.text,
            surface = p.card, onSurface = p.text, surfaceVariant = p.cardHi, onSurfaceVariant = p.dim,
        )
    } else {
        darkColorScheme(
            primary = p.recovery, onPrimary = Color.Black, background = p.bg, onBackground = p.text,
            surface = p.card, onSurface = p.text, surfaceVariant = p.cardHi, onSurfaceVariant = p.dim,
        )
    }

@Composable
fun PulseTheme(mode: String = ThemeModes.AUTO, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val base = when (mode) {
        ThemeModes.DARK -> DarkPalette
        ThemeModes.AMOLED -> AmoledPalette
        ThemeModes.LIGHT -> LightPalette
        else -> if (systemDark) DarkPalette else LightPalette
    }
    var scheme = schemeFor(base)
    var palette = base
    if (mode == ThemeModes.DYNAMIC) {
        runCatching {
            val dyn = if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            palette = base.copy(
                bg = dyn.background,
                card = dyn.surfaceContainer,
                cardHi = dyn.surfaceContainerHigh,
                text = dyn.onBackground,
                dim = dyn.onSurfaceVariant,
                isLight = !systemDark,
            )
            scheme = dyn
        }
    }
    C.palette = palette

    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            val controller = WindowCompat.getInsetsController(w, view)
            controller.isAppearanceLightStatusBars = palette.isLight
            controller.isAppearanceLightNavigationBars = palette.isLight
        }
    }

    // La chiave forza la ricomposizione completa al cambio tema, così ogni colore letto da C si aggiorna.
    key(palette) {
        MaterialTheme(colorScheme = scheme) {
            // Cifre a larghezza fissa: i numeri non "ballano" quando cambiano.
            ProvideTextStyle(TextStyle(fontFeatureSettings = "tnum")) { content() }
        }
    }
}
