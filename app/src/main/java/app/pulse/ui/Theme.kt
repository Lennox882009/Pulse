package app.pulse.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.core.view.WindowCompat

/** Colore del tema a scelta: [fill] riempie pulsanti e barra, [blobs] colora lo sfondo a sfumature. */
data class Accent(
    val key: String,
    val label: String,
    val darkFill: Color,
    val lightFill: Color,
    val onFill: Color,
    val secondary: Color,
)

object Accents {
    val all = listOf(
        Accent("blue", "Blu", Color(0xFF2563EB), Color(0xFF1D4ED8), Color.White, Color(0xFF06B6D4)),
        Accent("indigo", "Indaco", Color(0xFF8B92FF), Color(0xFF4F46E5), Color(0xFF0A0A0C), Color(0xFFA78BFA)),
        Accent("violet", "Viola", Color(0xFF7C3AED), Color(0xFF6D28D9), Color.White, Color(0xFFEC4899)),
        Accent("pink", "Rosa", Color(0xFFDB2777), Color(0xFFBE185D), Color.White, Color(0xFFF59E0B)),
        Accent("orange", "Arancio", Color(0xFFEA580C), Color(0xFFC2410C), Color.White, Color(0xFFEF4444)),
        Accent("amber", "Ambra", Color(0xFFF59E0B), Color(0xFFB45309), Color(0xFF1A1204), Color(0xFFF97316)),
        Accent("emerald", "Smeraldo", Color(0xFF059669), Color(0xFF047857), Color.White, Color(0xFF06B6D4)),
        Accent("teal", "Turchese", Color(0xFF0D9488), Color(0xFF0F766E), Color.White, Color(0xFF3B82F6)),
    )
    const val DEFAULT = "indigo"
    fun byKey(key: String): Accent = all.firstOrNull { it.key == key } ?: all.first { it.key == DEFAULT }
}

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
    val body: Color,
    val illness: Color,
    val warn: Color,
    val bad: Color,
    val deep: Color,
    val rem: Color,
    val light: Color,
    val awake: Color,
    val accent: Color,
    val onAccent: Color,
    val blob1: Color,
    val blob2: Color,
    val blob3: Color,
    val blobAlpha: Float,
    val glassTop: Color,
    val glassBottom: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val glassShadow: Color,
    val navTint: Color,
    val isLight: Boolean,
)

private val DarkBase = Palette(
    bg = Color(0xFF0A0A0C),
    card = Color(0xFF131316),
    cardHi = Color(0xFF1B1B20),
    text = Color(0xFFF2F2F5),
    dim = Color(0xFF8C8C98),
    recovery = Color(0xFF4ADE80),
    strain = Color(0xFFFB923C),
    sleep = Color(0xFFA78BFA),
    body = Color(0xFF2DD4BF),
    illness = Color(0xFFFB7185),
    warn = Color(0xFFFBBF24),
    bad = Color(0xFFF87171),
    deep = Color(0xFF5B5FEF),
    rem = Color(0xFFC58AF9),
    light = Color(0xFF7DB4FF),
    awake = Color(0xFFFB923C),
    accent = Color.Unspecified,
    onAccent = Color.White,
    blob1 = Color.Unspecified,
    blob2 = Color(0xFF22C55E),
    blob3 = Color.Unspecified,
    blobAlpha = 0.62f,
    glassTop = Color(0x24FFFFFF),
    glassBottom = Color(0x0AFFFFFF),
    glassBorder = Color(0x2EFFFFFF),
    glassHighlight = Color(0x47FFFFFF),
    glassShadow = Color(0x59000000),
    navTint = Color(0xCC14141C),
    isLight = false,
)

private val LightBase = Palette(
    bg = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    cardHi = Color(0xFFFFFFFF),
    text = Color(0xFF14141A),
    dim = Color(0xFF555566),
    recovery = Color(0xFF15803D),
    strain = Color(0xFFEA580C),
    sleep = Color(0xFF7C3AED),
    body = Color(0xFF0F766E),
    illness = Color(0xFFBE123C),
    warn = Color(0xFFB45309),
    bad = Color(0xFFDC2626),
    deep = Color(0xFF5B3FD0),
    rem = Color(0xFF8B6FE0),
    light = Color(0xFF7C6BCF),
    awake = Color(0xFFA0A0B5),
    accent = Color.Unspecified,
    onAccent = Color.White,
    blob1 = Color.Unspecified,
    blob2 = Color(0xFF86EFAC),
    blob3 = Color.Unspecified,
    blobAlpha = 0.75f,
    glassTop = Color(0xC7FFFFFF),
    glassBottom = Color(0x6BFFFFFF),
    glassBorder = Color(0xE6FFFFFF),
    glassHighlight = Color(0xFFFFFFFF),
    glassShadow = Color(0x2E3C3C78),
    navTint = Color(0xE6FFFFFF),
    isLight = true,
)

private fun build(light: Boolean, amoled: Boolean, accent: Accent): Palette {
    val base = if (light) LightBase else DarkBase
    val fill = if (light) accent.lightFill else accent.darkFill
    val blob1 = if (light) fill.copy(alpha = 0.55f) else fill
    val p = base.copy(
        accent = fill,
        onAccent = if (light) Color.White else accent.onFill,
        blob1 = blob1,
        blob3 = accent.secondary,
    )
    return if (!light && amoled) {
        p.copy(bg = Color.Black, card = Color(0xFF0E0E10), navTint = Color(0xE6000000))
    } else {
        p
    }
}

/**
 * Colori semantici usati da tutta l'app. Leggono la palette del tema attivo, impostata da [PulseTheme]
 * prima che il contenuto venga composto (non è uno stato: al cambio tema tutto il contenuto viene ricomposto).
 */
object C {
    @Volatile
    internal var palette: Palette = build(light = false, amoled = false, accent = Accents.byKey(Accents.DEFAULT))

    val bg get() = palette.bg
    val card get() = palette.card
    val cardHi get() = palette.cardHi
    val text get() = palette.text
    val dim get() = palette.dim
    val recovery get() = palette.recovery
    val strain get() = palette.strain
    val sleep get() = palette.sleep
    val body get() = palette.body
    val illness get() = palette.illness
    val warn get() = palette.warn
    val bad get() = palette.bad
    val deep get() = palette.deep
    val rem get() = palette.rem
    val light get() = palette.light
    val awake get() = palette.awake
    val accent get() = palette.accent
    val onAccent get() = palette.onAccent
    val isLight get() = palette.isLight
    /** Sfondo opaco di popup e fogli. */
    val sheet get() = palette.cardHi.compositeOver(palette.bg)
    /** Bordo sottile delle card piene. */
    val line get() = palette.text.copy(alpha = if (palette.isLight) 0.08f else 0.07f)

    fun recoveryColor(r: Int): Color = when (app.pulse.data.PulseThresholds.band(r)) {
        app.pulse.data.RecoveryBand.GOOD -> recovery
        app.pulse.data.RecoveryBand.FAIR -> warn
        app.pulse.data.RecoveryBand.LOW -> bad
    }
}

/** Modo chiaro/scuro: segue il telefono, oppure fisso. */
object ThemeModes {
    const val AUTO = "auto"
    const val LIGHT = "light"
    const val DARK = "dark"
    val all = listOf(AUTO to "Auto", LIGHT to "Chiaro", DARK to "Scuro")

    /** Normalizza i valori delle versioni precedenti ("amoled" e "dynamic"). */
    fun normalize(stored: String): String = when (stored) {
        LIGHT, DARK, AUTO -> stored
        "amoled" -> DARK
        else -> AUTO
    }
}

private fun schemeFor(p: Palette): ColorScheme =
    if (p.isLight) {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.bg, onSurface = p.text, surfaceVariant = p.cardHi, onSurfaceVariant = p.dim,
        )
    } else {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.text,
            surface = p.bg, onSurface = p.text, surfaceVariant = p.cardHi, onSurfaceVariant = p.dim,
        )
    }

@Composable
fun PulseTheme(
    mode: String = ThemeModes.AUTO,
    amoled: Boolean = false,
    accentKey: String = Accents.DEFAULT,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val light = when (mode) {
        ThemeModes.LIGHT -> true
        ThemeModes.DARK -> false
        else -> !systemDark
    }
    val palette = build(light, amoled, Accents.byKey(accentKey))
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
        MaterialTheme(colorScheme = schemeFor(palette)) {
            // Cifre a larghezza fissa: i numeri non "ballano" quando cambiano.
            ProvideTextStyle(TextStyle(fontFeatureSettings = "tnum")) { content() }
        }
    }
}
