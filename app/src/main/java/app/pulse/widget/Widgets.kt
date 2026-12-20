package app.pulse.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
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
import androidx.glance.layout.fillMaxHeight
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

/** I tre cerchi Recupero, Sforzo e Sonno: dimensione e testi scelti da [plan] in base allo spazio. */
@Composable
private fun CirclesRow(snap: WidgetSnapshot, plan: WidgetMath.RingPlan, s: Float) {
    val ringDp = plan.dp
    val labels = plan.level >= 1
    val detail = plan.level >= 2
    Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.Top) {
        Ring((snap.recovery ?: 0) / 100f, WC.recovery(snap.recovery), snap.recovery?.let { "$it%" } ?: "--", "Recupero", ringDp, s, if (detail) WidgetMath.recoveryWord(snap.recovery) ?: " " else null, labels)
        Spacer(GlanceModifier.width((ringDp * 0.12f).dp))
        Ring(((snap.strain ?: 0.0) / 21.0).toFloat(), WC.strain, WidgetMath.strainText(snap.strain), "Sforzo", ringDp, s, if (detail) "su 21" else null, labels)
        Spacer(GlanceModifier.width((ringDp * 0.12f).dp))
        Ring((snap.sleep ?: 0) / 100f, WC.sleep, snap.sleep?.toString() ?: "--", "Sonno", ringDp, s, if (detail) snap.sleepMinutes?.let { WidgetMath.durationText(it) } ?: " " else null, labels)
    }
}

/** Blocco dei cerchi alto [h]: il cerchio e i testi si adattano all'altezza e alla larghezza disponibili. */
@Composable
private fun CirclesBlock(snap: WidgetSnapshot, h: Float, m: Metrics) {
    val plan = WidgetMath.ringPlan(h, 4f * m.s, m.s, m.innerW * 0.26f, labelsFit = m.innerW >= 190f)
    CirclesRow(snap, plan, m.s)
}

/** Cibo: cerchio delle calorie a sinistra, a destra tanti macro quanti ne stanno ([macros], da 0 a 3). */
@Composable
private fun FoodPanel(snap: WidgetSnapshot, plan: WidgetMath.RingPlan, s: Float, macros: Int) {
    val f = snap.food
    Row(
        modifier = GlanceModifier.fillMaxWidth().background(ColorProvider(WC.panel)).cornerRadius(s.dp(16)).padding(s.dp(10)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = if (macros > 0) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Ring(
            f.kcalFraction, WC.food, f.kcal.toString(), "Calorie", plan.dp, s,
            if (plan.level >= 2) (if (f.kcalGoal > f.kcal) "restano ${f.kcalGoal - f.kcal}" else "obiettivo raggiunto") else null,
            plan.level >= 1,
        )
        if (macros > 0) {
            Spacer(GlanceModifier.width(s.dp(14)))
            Column(modifier = GlanceModifier.defaultWeight()) {
                MacroBar("Proteine", f.protein, f.proteinGoal, WC.protein, s)
                if (macros >= 2) {
                    Spacer(GlanceModifier.height(s.dp(8)))
                    MacroBar("Carboidrati", f.carbs, f.carbsGoal, WC.carbs, s)
                }
                if (macros >= 3) {
                    Spacer(GlanceModifier.height(s.dp(8)))
                    MacroBar("Grassi", f.fat, f.fatGoal, WC.fat, s)
                }
            }
        }
    }
}

/** Blocco del cibo alto [h]: cerchio, testi e barre dei macro scelti in base allo spazio. */
@Composable
private fun FoodBlock(snap: WidgetSnapshot, h: Float, m: Metrics) {
    val plan = WidgetMath.ringPlan(h, 24f * m.s, m.s, m.innerW * 0.30f, max = 150f)
    val macros = if (m.w >= 200f) WidgetMath.macroRows(h - 20f * m.s, m.s) else 0
    FoodPanel(snap, plan, m.s, macros)
}

@Composable
private fun WorkoutsBlock(snap: WidgetSnapshot, h: Float, s: Float) {
    val rows = WidgetMath.listRows(h - 24f * s, 24f * s, 18f * s, snap.workouts.size).coerceAtMost(5)
    WText("Allenamenti di oggi", s.sp(14), WC.text, bold = true)
    if (snap.workouts.isEmpty()) WText("Nessun allenamento ancora", s.sp(13), WC.dim)
    snap.workouts.take(rows).forEach { WorkoutRow(it, s) }
    if (snap.workouts.size > rows) WText(WidgetMath.moreText(snap.workouts.size - rows), s.sp(12), WC.dim)
}

@Composable
private fun EventsBlock(snap: WidgetSnapshot, h: Float, s: Float) {
    val rows = WidgetMath.rowsThatFit(h - 24f * s, 46f * s).coerceAtMost(WidgetData.MAX_EVENTS)
    WText("Prossimi impegni", s.sp(14), WC.text, bold = true)
    if (snap.events.isEmpty()) CalendarEmpty(snap.calendarState, s)
    snap.events.take(rows).forEach { EventRow(it, s) }
}

/** Tasti in fondo, larghi quanto il widget. */
@Composable
private fun Buttons(context: Context, s: Float, photo: Boolean, short: Boolean = false) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        LiveButton(context, s, GlanceModifier.defaultWeight())
        if (photo) {
            Spacer(GlanceModifier.width(s.dp(10)))
            DishButton(context, s, short, GlanceModifier.defaultWeight())
        }
    }
}

// ---------------------------------------------------------------- generale (solo cerchi)

/**
 * Widget con i cerchi Recupero, Sforzo e Sonno. Pensato per 5x2 e 5x3: se è largo e basso (5x2) i cerchi stanno a sinistra
 * e i tasti a destra, uno sopra l'altro; se è più alto (5x3 e oltre) i cerchi stanno sopra e i tasti sotto.
 */
class PulseWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 150f)
            Shell(m.s) {
                if (m.innerW >= 250f && m.innerH < 150f) {
                    val btnW = 88f * m.s
                    val circlesW = m.innerW - btnW - 10f * m.s
                    val plan = WidgetMath.ringPlan(m.innerH, 4f * m.s, m.s, circlesW * 0.28f, labelsFit = circlesW >= 190f)
                    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(WidgetActions.open(context)),
                            contentAlignment = Alignment.Center,
                        ) { CirclesRow(snap, plan, m.s) }
                        Spacer(GlanceModifier.width(m.s.dp(10)))
                        Column(modifier = GlanceModifier.width(btnW.dp)) {
                            LiveButton(context, m.s, GlanceModifier.fillMaxWidth())
                            if (m.innerH >= 96f * m.s) {
                                Spacer(GlanceModifier.height(m.s.dp(8)))
                                DishButton(context, m.s, short = true, modifier = GlanceModifier.fillMaxWidth())
                            }
                        }
                    }
                } else {
                    val h = m.innerH - m.buttonsH
                    Box(
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context)),
                        contentAlignment = Alignment.Center,
                    ) { CirclesBlock(snap, h, m) }
                    Spacer(GlanceModifier.height(m.s.dp(8)))
                    Buttons(context, m.s, photo = true, short = m.innerW < 240f)
                }
            }
        }
    }
}

class PulseWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PulseWidget()
}

// ---------------------------------------------------------------- calendario

class CalendarWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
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

class CalendarWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

// ---------------------------------------------------------------- cibo

class FoodWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 150f)
            Shell(m.s) {
                val panelH = m.innerH - m.buttonsH
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    Centered(GlanceModifier.fillMaxSize()) { FoodBlock(snap, panelH, m) }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true, short = m.innerW < 240f)
            }
        }
    }
}

class FoodWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FoodWidget()
}

// ---------------------------------------------------------------- generale

class OverviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 330f)
            Shell(m.s) {
                val h = WidgetMath.allocate(m.innerH - m.buttonsH, listOf(48f, 64f, 50f).map { it * m.s }, listOf(125f, 145f, 105f).map { it * m.s })
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    if (h[0] > 0f) Centered(GlanceModifier.fillMaxWidth().height(h[0].dp)) { CirclesBlock(snap, h[0], m) }
                    if (h[1] > 0f) Centered(GlanceModifier.fillMaxWidth().height(h[1].dp)) { FoodBlock(snap, h[1], m) }
                    if (h[2] > 0f) Box(modifier = GlanceModifier.fillMaxWidth().height(h[2].dp), contentAlignment = Alignment.CenterStart) {
                        Column { WorkoutsBlock(snap, h[2], m.s) }
                    }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true, short = m.innerW < 240f)
            }
        }
    }
}

class OverviewWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()
}

// ---------------------------------------------------------------- completo

/** Tutti i dati degli altri widget insieme: cerchi, cibo con macro, allenamenti e impegni. */
class GiantWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
        val snap = WidgetData.load(context)
        provideContent {
            val size = LocalSize.current
            val m = Metrics(size.width.value, size.height.value, 300f, 560f)
            Shell(m.s) {
                val h = WidgetMath.allocate(m.innerH - m.buttonsH, listOf(48f, 64f, 50f, 72f).map { it * m.s }, listOf(125f, 145f, 105f, 165f).map { it * m.s })
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(WidgetActions.open(context))) {
                    if (h[0] > 0f) Centered(GlanceModifier.fillMaxWidth().height(h[0].dp)) { CirclesBlock(snap, h[0], m) }
                    if (h[1] > 0f) Centered(GlanceModifier.fillMaxWidth().height(h[1].dp)) { FoodBlock(snap, h[1], m) }
                    if (h[2] > 0f) Box(modifier = GlanceModifier.fillMaxWidth().height(h[2].dp), contentAlignment = Alignment.CenterStart) {
                        Column { WorkoutsBlock(snap, h[2], m.s) }
                    }
                    if (h[3] > 0f) Box(modifier = GlanceModifier.fillMaxWidth().height(h[3].dp), contentAlignment = Alignment.CenterStart) {
                        Column { EventsBlock(snap, h[3], m.s) }
                    }
                }
                Spacer(GlanceModifier.height(m.s.dp(8)))
                Buttons(context, m.s, photo = true, short = m.innerW < 240f)
            }
        }
    }
}

class GiantWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GiantWidget()
}

/**
 * Base dei ricevitori dei widget. Un aggiornamento che porta id di un altro widget dell'app (per esempio mandato
 * a tutti i ricevitori insieme) viene ignorato: ogni ricevitore disegna solo i propri widget.
 */
abstract class PulseReceiver : GlanceAppWidgetReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        val action = intent.action
        val name = javaClass.simpleName
        if (action == AppWidgetManager.ACTION_APPWIDGET_UPDATE || action == AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED) {
            val mine = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, javaClass)).toSet()
            val asked = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)?.toList()
                ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }?.let { listOf(it) }.orEmpty()
            val foreign = asked.filter { it !in mine }
            WidgetLog.add(context, "$name riceve ${action.substringAfterLast('.')} id=$asked" + if (foreign.isNotEmpty()) " estranei=$foreign" else "")
            if (asked.isNotEmpty() && foreign.size == asked.size) return
            if (foreign.isNotEmpty() && action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, asked.filter { it in mine }.toIntArray())
            }
        } else {
            WidgetLog.add(context, "$name riceve ${action?.substringAfterLast('.')}")
        }
        super.onReceive(context, intent)
    }
}

/**
 * Aggiorna tutti i widget di Pulse. Gli id si chiedono ad Android ricevitore per ricevitore, senza passare dall'elenco
 * che Glance tiene per classe: così un widget non può mai essere disegnato con il contenuto di un altro.
 * Ogni errore è ignorato: un widget non deve mai bloccare l'app.
 */
object PulseWidgets {
    private val all: List<Pair<Class<out GlanceAppWidgetReceiver>, () -> GlanceAppWidget>> = listOf(
        PulseWidgetReceiver::class.java to { PulseWidget() },
        CalendarWidgetReceiver::class.java to { CalendarWidget() },
        FoodWidgetReceiver::class.java to { FoodWidget() },
        OverviewWidgetReceiver::class.java to { OverviewWidget() },
        GiantWidgetReceiver::class.java to { GiantWidget() },
    )

    suspend fun updateAll(context: Context, origin: String = "app") {
        val awm = AppWidgetManager.getInstance(context)
        val gm = GlanceAppWidgetManager(context)
        for ((receiver, make) in all) {
            runCatching {
                val widget = make()
                for (id in awm.getAppWidgetIds(ComponentName(context, receiver))) {
                    WidgetLog.add(context, "$origin aggiorna ${widget.javaClass.simpleName} id=$id")
                    runCatching { widget.update(context, gm.getGlanceIdBy(id)) }
                }
            }
        }
    }
}
