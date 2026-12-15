package app.pulse.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider

private val SIZES = setOf(DpSize(110.dp, 110.dp), DpSize(180.dp, 110.dp), DpSize(110.dp, 250.dp), DpSize(250.dp, 250.dp), DpSize(250.dp, 400.dp))

@Composable
private fun Shell(context: Context, content: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(ColorProvider(WC.bg)).cornerRadius(24.dp).padding(14.dp),
    ) { content() }
}

/** Tre cerchi Recupero, Sforzo e Sonno più il tasto Live, riga unica. */
@Composable
private fun CirclesRow(s: WidgetSnapshot, big: Boolean) {
    val size = if (big) 72.dp else 60.dp
    Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Ring((s.recovery ?: 0) / 100f, WC.recovery(s.recovery), s.recovery?.let { "$it%" } ?: "--", "Recupero", size)
        Spacer(GlanceModifier.width(10.dp))
        Ring(((s.strain ?: 0.0) / 21.0).toFloat(), WC.strain, WidgetMath.strainText(s.strain), "Sforzo", size)
        Spacer(GlanceModifier.width(10.dp))
        Ring((s.sleep ?: 0) / 100f, WC.sleep, s.sleep?.toString() ?: "--", "Sonno", size)
    }
}

@Composable
private fun FoodPanel(s: WidgetSnapshot, withMacros: Boolean) {
    val f = s.food
    Column(modifier = GlanceModifier.fillMaxWidth().background(ColorProvider(WC.panel)).cornerRadius(14.dp).padding(10.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WText("Cibo", 13, WC.text, bold = true, modifier = GlanceModifier.defaultWeight())
            WText("${f.kcal}", 13, WC.text, bold = true)
            WText(" / ${f.kcalGoal} kcal", 12, WC.dim)
        }
        androidx.glance.appwidget.LinearProgressIndicator(
            progress = f.kcalFraction,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp).padding(top = 0.dp),
            color = ColorProvider(WC.food), backgroundColor = ColorProvider(WC.track),
        )
        if (withMacros) {
            Spacer(GlanceModifier.height(6.dp))
            MacroBar("Proteine", f.protein, f.proteinGoal, WC.protein)
            Spacer(GlanceModifier.height(4.dp))
            MacroBar("Carboidrati", f.carbs, f.carbsGoal, WC.carbs)
            Spacer(GlanceModifier.height(4.dp))
            MacroBar("Grassi", f.fat, f.fatGoal, WC.fat)
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
                WText("P ${f.protein} g", 11, WC.dim, modifier = GlanceModifier.defaultWeight())
                WText("C ${f.carbs} g", 11, WC.dim, modifier = GlanceModifier.defaultWeight())
                WText("G ${f.fat} g", 11, WC.dim)
            }
        }
    }
}

@Composable
private fun WorkoutsBlock(s: WidgetSnapshot, max: Int) {
    WText("Allenamenti di oggi", 13, WC.text, bold = true)
    if (s.workouts.isEmpty()) WText("Nessun allenamento ancora", 12, WC.dim)
    s.workouts.take(max).forEach { WorkoutRow(it) }
    if (s.workouts.size > max) WText("e altri ${s.workouts.size - max}", 11, WC.dim)
}

@Composable
private fun EventsBlock(s: WidgetSnapshot, max: Int) {
    WText("Prossimi impegni", 13, WC.text, bold = true)
    if (s.events.isEmpty()) CalendarEmpty(s.calendarState)
    s.events.take(max).forEach { EventRow(it) }
}

@Composable
private fun Buttons(context: Context, photo: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LiveButton(context)
        if (photo) {
            Spacer(GlanceModifier.width(10.dp))
            DishButton(context)
        }
    }
}

/** Righe che entrano in [heightDp]: ogni riga di impegno occupa circa 42 dp. */
private fun rowsFor(heightDp: Float, reserved: Int, perRow: Int): Int = ((heightDp - reserved) / perRow).toInt().coerceAtLeast(1)

// ---------------------------------------------------------------- calendario

class CalendarWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(SIZES)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.load(context)
        provideContent {
            Shell(context) {
                val h = LocalSize.current.height.value
                Row(modifier = GlanceModifier.fillMaxWidth().clickable(WidgetActions.open(context)), verticalAlignment = Alignment.CenterVertically) {
                    WText("Prossimi impegni", 14, WC.text, bold = true, modifier = GlanceModifier.defaultWeight())
                    LiveButton(context, compact = true)
                }
                Spacer(GlanceModifier.height(6.dp))
                if (s.events.isEmpty()) CalendarEmpty(s.calendarState)
                s.events.take(rowsFor(h, 70, 42)).forEach { EventRow(it) }
            }
        }
    }
}

class CalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

// ---------------------------------------------------------------- cibo

class FoodWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(SIZES)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.load(context)
        provideContent {
            Shell(context) {
                val size = LocalSize.current
                Column(modifier = GlanceModifier.fillMaxWidth().clickable(WidgetActions.open(context))) {
                    FoodPanel(s, withMacros = size.height.value >= 140f)
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    DishButton(context, compact = true)
                    Spacer(GlanceModifier.width(8.dp))
                    LiveButton(context, compact = true)
                }
            }
        }
    }
}

class FoodWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FoodWidget()
}

// ---------------------------------------------------------------- generale

class OverviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(SIZES)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.load(context)
        provideContent {
            Shell(context) {
                val h = LocalSize.current.height.value
                Column(modifier = GlanceModifier.fillMaxWidth().clickable(WidgetActions.open(context))) {
                    CirclesRow(s, big = false)
                    Spacer(GlanceModifier.height(8.dp))
                    FoodPanel(s, withMacros = false)
                    Spacer(GlanceModifier.height(8.dp))
                    WorkoutsBlock(s, max = if (h >= 330f) 4 else 2)
                }
                Spacer(GlanceModifier.height(8.dp))
                Buttons(context, photo = true)
            }
        }
    }
}

class OverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()
}

// ---------------------------------------------------------------- gigante

/** Tutti i dati degli altri widget insieme: cerchi, cibo con macro, allenamenti e impegni. */
class GiantWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(SIZES)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.load(context)
        provideContent {
            Shell(context) {
                val h = LocalSize.current.height.value
                Column(modifier = GlanceModifier.fillMaxWidth().clickable(WidgetActions.open(context))) {
                    CirclesRow(s, big = true)
                    Spacer(GlanceModifier.height(10.dp))
                    FoodPanel(s, withMacros = true)
                    Spacer(GlanceModifier.height(10.dp))
                    WorkoutsBlock(s, max = 4)
                    Spacer(GlanceModifier.height(10.dp))
                    EventsBlock(s, max = rowsFor(h, 430, 42).coerceAtMost(5))
                }
                Spacer(GlanceModifier.height(8.dp))
                Buttons(context, photo = true)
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
