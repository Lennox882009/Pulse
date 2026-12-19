package app.pulse.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.pulse.MainActivity

/** Colori dei widget: gli stessi dell'app scura, così si riconoscono a colpo d'occhio. */
object WC {
    val bg = Color(0xFF16161D)
    val panel = Color(0xFF1F1F29)
    val track = Color(0xFF2A2A35)
    val text = Color(0xFFF4F4F7)
    val dim = Color(0xFFA4A4B5)
    val live = Color(0xFFF97316)
    val onLive = Color(0xFF1A0B00)
    val strain = Color(0xFF3B82F6)
    val sleep = Color(0xFFA78BFA)
    val protein = Color(0xFF3B82F6)
    val carbs = Color(0xFF22C55E)
    val fat = Color(0xFFF59E0B)
    val food = Color(0xFFF97316)

    fun recovery(v: Int?): Color = when {
        v == null -> dim
        v >= 67 -> Color(0xFF22C55E)
        v >= 34 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
}

/** Azioni dei widget: aprono Pulse e gli dicono cosa fare. */
object WidgetActions {
    const val ACTION_LIVE = "app.pulse.widget.LIVE"
    const val ACTION_DISH = "app.pulse.widget.DISH_PHOTO"
    const val ACTION_CALENDAR = "app.pulse.widget.CALENDAR"

    fun open(context: Context): Action = actionStartActivity(Intent(context, MainActivity::class.java).setAction("app.pulse.widget.OPEN"))

    /** Apre Pulse già dentro la conversazione vocale con il Coach. */
    fun live(context: Context): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).setAction(ACTION_LIVE).putExtra(MainActivity.EXTRA_START_LIVE, true),
    )

    /** Apre la fotocamera: il Coach stima il piatto e propone la card da confermare. */
    fun dish(context: Context): Action = actionStartActivity(
        Intent(context, MainActivity::class.java).setAction(ACTION_DISH).putExtra(MainActivity.EXTRA_DISH_PHOTO, true),
    )
}

fun ringBitmap(fraction: Float, color: Color, sizePx: Int = 200): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val stroke = sizePx * 0.11f
    val rect = RectF(stroke / 2, stroke / 2, sizePx - stroke / 2, sizePx - stroke / 2)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
    p.color = WC.track.toArgbInt()
    c.drawArc(rect, 0f, 360f, false, p)
    if (fraction > 0f) {
        p.color = color.toArgbInt()
        c.drawArc(rect, -90f, 360f * fraction.coerceIn(0f, 1f), false, p)
    }
    return bmp
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

private fun cp(c: Color) = ColorProvider(c)

/** Fattore di ingrandimento: tutto (testi, cerchi, barre, tasti) cresce con il widget. */
fun Float.sp(base: Int): Int = (base * this).toInt().coerceAtLeast(base)
fun Float.dp(base: Int): Dp = (base * this).dp

@Composable
fun WText(text: String, size: Int = 13, color: Color = WC.text, bold: Boolean = false, modifier: GlanceModifier = GlanceModifier) {
    Text(text, modifier = modifier, style = TextStyle(color = cp(color), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
}

/** Il tasto Live: in ogni widget, sempre dello stesso colore. */
@Composable
fun LiveButton(context: Context, s: Float = 1f, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier = modifier.height(s.dp(40)).cornerRadius(s.dp(20)).background(cp(WC.live))
            .padding(horizontal = s.dp(8)).clickable(WidgetActions.live(context)),
        contentAlignment = Alignment.Center,
    ) { WText("Live", s.sp(14), WC.onLive, bold = true) }
}

@Composable
fun DishButton(context: Context, s: Float = 1f, short: Boolean = false, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier = modifier.height(s.dp(40)).cornerRadius(s.dp(20)).background(cp(WC.track))
            .padding(horizontal = s.dp(8)).clickable(WidgetActions.dish(context)),
        contentAlignment = Alignment.Center,
    ) { WText(if (short) "Foto" else "Foto piatto", s.sp(14), WC.text, bold = true) }
}

/** Cerchio con il valore dentro, [label] sotto e, se c'è spazio, una riga di dettaglio ([sub]). */
@Composable
fun Ring(fraction: Float, color: Color, value: String, label: String, ringDp: Float, s: Float, sub: String? = null, showLabel: Boolean = true) {
    val px = (ringDp * 3f).toInt().coerceIn(120, 420)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(ringDp.dp)) {
            Image(ImageProvider(ringBitmap(fraction, color, px)), contentDescription = "$label $value", modifier = GlanceModifier.size(ringDp.dp))
            WText(value, WidgetMath.ringValueSp(ringDp, value.length), WC.text, bold = true)
        }
        if (showLabel) WText(label, s.sp(12), WC.text, bold = true, modifier = GlanceModifier.padding(top = s.dp(2)))
        if (showLabel && sub != null) WText(sub, s.sp(11), WC.dim)
    }
}

@Composable
fun MacroBar(label: String, value: Int, goal: Int, color: Color, s: Float = 1f) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WText(label, s.sp(12), WC.text, modifier = GlanceModifier.defaultWeight())
            WText("$value / $goal g", s.sp(12), WC.dim)
        }
        LinearProgressIndicator(
            progress = WidgetMath.fraction(value, goal),
            modifier = GlanceModifier.fillMaxWidth().height(s.dp(7)),
            color = cp(color), backgroundColor = cp(WC.track),
        )
    }
}

@Composable
fun EventRow(e: WidgetEvent, s: Float = 1f) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth().padding(vertical = s.dp(3))) {
        Box(modifier = GlanceModifier.width(s.dp(4)).height(s.dp(34)).cornerRadius(2.dp).background(cp(Color(e.color)))) {}
        Spacer(GlanceModifier.width(s.dp(10)))
        Column {
            WText(e.whenLabel, s.sp(12), WC.dim)
            WText(e.title, s.sp(14), WC.text, bold = true)
        }
    }
}

@Composable
fun CalendarEmpty(state: CalendarState, s: Float = 1f) {
    WText(
        when (state) {
            CalendarState.NO_PERMISSION -> "Concedi a Pulse il permesso del calendario"
            CalendarState.NONE_CHOSEN -> "Scegli i calendari in Impostazioni, Calendario"
            CalendarState.READY -> "Nessun impegno nei prossimi giorni"
        },
        s.sp(12), WC.dim,
    )
}

@Composable
fun WorkoutRow(w: WidgetWorkout, s: Float = 1f) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = s.dp(3)), verticalAlignment = Alignment.CenterVertically) {
        WText("${w.title} · ${w.minutes} min", s.sp(13), WC.text, modifier = GlanceModifier.defaultWeight())
        WText("Sforzo " + WidgetMath.strainText(w.strain), s.sp(13), WC.strain, bold = true)
    }
}
