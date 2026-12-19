package app.pulse.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider

/**
 * Misura reale del widget: con SizeMode.Exact i widget si ridisegnano a ogni ridimensionamento e
 * ogni elemento (cerchi, testi, barre, tasti) cresce con lo spazio, senza lasciare vuoti.
 */
private class Metrics(val w: Float, val h: Float, baseW: Float, baseH: Float) {
    val s = WidgetMath.scale(w, h, baseW, baseH)
    val pad = s.dp(14)
    val innerW = w - 28f * s
    val innerH = h - 28f * s
    val buttonsH = 40f * s + 8f * s
}

@Composable
private fun Shell(s: Float, content: @Composable androidx.glance.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(ColorProvider(WC.bg)).cornerRadius(s.dp(24)).padding(s.dp(14)),
    ) { content() }
}

@Composable
private fun Centered(modifier: GlanceModifier, content: @Composable () -> Unit) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) { content() }
}

/** Altezza riservata alla nota "dati non sincronizzati" sotto i cerchi (zero se i dati di oggi ci sono). */
private fun syncNoteH(snap: WidgetSnapshot, s: Float): Float = if (snap.hasHealth) 0f else s * 20f

/** I tre cerchi Recupero, Sforzo e Sonno: grandi quanto lo spazio permette, con una riga di dettaglio quando il widget è grande. */
@Composable
private fun CirclesRow(snap: WidgetSnapshot, ringDp: Float, s: Float, detail: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Ring((snap.recovery ?: 0) / 100f, WC.recovery(snap.recovery), snap.recovery?.let { "$it%" } ?: "--", "Recupero", ringDp, s, if (detail) WidgetMath.recoveryWord(snap.recovery) else null)
            Spacer(GlanceModifier.width((ringDp * 0.12f).dp))
            Ring(((snap.strain ?: 0.0) / 21.0).toFloat(), WC.strain, WidgetMath.strainText(snap.strain), "Sforzo", ringDp, s, if (detail) "su 21" else null)
            Spacer(GlanceModifier.width((ringDp * 0.12f).dp))
            Ring((snap.sleep ?: 0) / 100f, WC.sleep, snap.sleep?.toString() ?: "--", "Sonno", ringDp, s, if (detail) snap.sleepMinutes?.let { WidgetMath.durationText(it) } else null)
        }
        if (!snap.hasHealth) WText("Apri Pulse per sincronizzare i dati di oggi", s.sp(11), WC.dim)
    }
}

/** Cibo: cerchio delle calorie a sinistra, i tre macro a destra con barre corte (la colonna è mezza larghezza). */
@Composable
private fun FoodPanel(snap: WidgetSnapshot, ringDp: Float, s: Float, withMacros: Boolean, detail: Boolean) {
    val f = snap.food
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(ColorProvider(WC.panel)).cornerRadius(s.dp(16)).padding(s.dp(10)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(
            f.kcalFraction, WC.food, f.kcal.toString(), "Calorie", ringDp, s,
            if (detail) (if (f.kcalGoal > f.kcal) "restano ${f.kcalGoal - f.kcal}" else "obiettivo raggiunto") else "di ${f.kcalGoal}",
        )
        if (withMacros) {
            Spacer(GlanceModifier.width(s.dp(14)))
            Column(modifier = GlanceModifier.defaultWeight()) {
                MacroBar("Proteine", f.protein, f.proteinGoal, WC.protein, s)
                Spacer(GlanceModifier.height(s.dp(8)))
                MacroBar("Carboidrati", f.carbs, f.carbsGoal, WC.carbs, s)
                Spacer(GlanceModifier.height(s.dp(8)))
                MacroBar("Grassi", f.fat, f.fatGoal, WC.fat, s)
            }
        }
    }
}

@Composable
private fun WorkoutsBlock(snap: WidgetSnapshot, max: Int, s: Float) {
    WText("Allenamenti di oggi", s.sp(14), WC.text, bold = true)
    if (snap.workouts.isEmpty()) WText("Nessun allenamento ancora", s.sp(13), WC.dim)
    snap.workouts.take(max).forEach { WorkoutRow(it, s) }
    if (snap.workouts.size > max) WText("e altri ${snap.workouts.size - max}", s.sp(12), WC.dim)
}

@Composable
private fun EventsBlock(snap: WidgetSnapshot, max: Int, s: Float) {
    WText("Prossimi impegni", s.sp(14), WC.text, bold = true)
    if (snap.events.isEmpty()) CalendarEmpty(snap.calendarState, s)
    snap.events.take(max).forEach { EventRow(it, s) }
}

/** Tasti in fondo, larghi quanto il widget. */
@Composable
private fun Buttons(context: Context, s: Float, photo: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        LiveButton(context, s, GlanceModifier.defaultWeight())
        if (photo) {
            Spacer(GlanceModifier.width(s.dp(10)))
            DishButton(context, s, modifier = GlanceModifier.defaultWeight())
        }
    }
}

// ---------------------------------------------------------------- calendario

class CalendarWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 150f)
            Shell(m.s) {
                Row(modifier = GlanceModifier.fillMaxWidth().clickable(WidgetActions.open(context)), verticalAlignment = Alignment.CenterVertically) {
                    WText("Prossimi impegni", m.s.sp(15), WC.text, bold = true, modifier = GlanceModifier.defaultWeight())
                    LiveButton(context, m.s)
                }
                Spacer(GlanceModifier.height(m.s.dp(6)))
                if (snap.events.isEmpty()) CalendarEmpty(snap.calendarState, m.s)
                val rows = WidgetMath.rowsThatFit(m.innerH - m.buttonsH, m.s * 46f).coerceAtMost(WidgetData.MAX_EVENTS)
                snap.events.take(rows).forEach { EventRow(it, m.s) }
            }
        }
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

// ---------------------------------------------------------------- cibo

class FoodWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 150f)
            Shell(m.s) {
                val panelH = m.innerH - m.buttonsH
                val ring = WidgetMath.ringFit(panelH, WidgetMath.ringTextHeight(m.s, true), 24f * m.s, m.innerW * 0.36f, max = 190f)
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    Centered(GlanceModifier.fillMaxSize()) { FoodPanel(snap, ring, m.s, withMacros = m.w >= 220f, detail = m.h >= 190f) }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true)
            }
        }
    }
}

class FoodWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FoodWidget()
}

// ---------------------------------------------------------------- generale

class OverviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 330f)
            Shell(m.s) {
                val avail = m.innerH - m.buttonsH
                val detail = m.h >= 420f
                val slot = avail / 3f
                val ring = WidgetMath.ringFit(slot, WidgetMath.ringTextHeight(m.s, detail) + syncNoteH(snap, m.s), 4f * m.s, m.innerW * 0.26f, max = 160f)
                val foodRing = WidgetMath.ringFit(slot, WidgetMath.ringTextHeight(m.s, true), 24f * m.s, m.innerW * 0.30f, max = 150f)
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    Centered(GlanceModifier.fillMaxWidth().defaultWeight()) { CirclesRow(snap, ring, m.s, detail) }
                    Centered(GlanceModifier.fillMaxWidth().defaultWeight()) { FoodPanel(snap, foodRing, m.s, withMacros = m.w >= 230f, detail = detail) }
                    Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        WorkoutsBlock(snap, WidgetMath.rowsThatFit(avail * 0.25f - 24f * m.s, 24f * m.s).coerceAtMost(5), m.s)
                    }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true)
            }
        }
    }
}

class OverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()
}

// ---------------------------------------------------------------- completo

/** Tutti i dati degli altri widget insieme: cerchi, cibo con macro, allenamenti e impegni. */
class GiantWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 560f)
            Shell(m.s) {
                val avail = m.innerH - m.buttonsH
                val detail = m.h >= 480f
                val slot = avail / 4f
                val ring = WidgetMath.ringFit(slot, WidgetMath.ringTextHeight(m.s, detail) + syncNoteH(snap, m.s), 4f * m.s, m.innerW * 0.26f)
                val foodRing = WidgetMath.ringFit(slot, WidgetMath.ringTextHeight(m.s, true), 24f * m.s, m.innerW * 0.30f, max = 150f)
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    Centered(GlanceModifier.fillMaxWidth().defaultWeight()) { CirclesRow(snap, ring, m.s, detail) }
                    Centered(GlanceModifier.fillMaxWidth().defaultWeight()) { FoodPanel(snap, foodRing, m.s, withMacros = m.w >= 230f, detail = detail) }
                    Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        WorkoutsBlock(snap, WidgetMath.rowsThatFit(avail * 0.18f - 24f * m.s, 24f * m.s).coerceAtMost(5), m.s)
                    }
                    Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        EventsBlock(snap, WidgetMath.rowsThatFit(avail * 0.27f - 24f * m.s, 46f * m.s).coerceAtMost(WidgetData.MAX_EVENTS), m.s)
                    }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true)
            }
        }
    }
}

class GiantWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GiantWidget()
}

/** Aggiorna tutti i widget di Pulse. Ogni errore è ignorato: un widget non deve mai bloccare l'app. */
object PulseWidgets {
    suspend fun updateAll(context: Context) {
        runCatching { PulseWidget().updateAll(context) }
        runCatching { CalendarWidget().updateAll(context) }
        runCatching { FoodWidget().updateAll(context) }
        runCatching { OverviewWidget().updateAll(context) }
        runCatching { GiantWidget().updateAll(context) }
    }
}
