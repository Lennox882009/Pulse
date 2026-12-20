package app.pulse

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.runComposition
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.widget.CalendarState
import app.pulse.widget.CalendarWidget
import app.pulse.widget.FoodWidget
import app.pulse.widget.GiantWidget
import app.pulse.widget.OverviewWidget
import app.pulse.widget.PulseWidget
import app.pulse.widget.WidgetData
import app.pulse.widget.WidgetEvent
import app.pulse.widget.WidgetFood
import app.pulse.widget.WidgetSnapshot
import app.pulse.widget.WidgetWorkout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import java.io.File

/**
 * Disegna ogni widget a più dimensioni, con dati di prova e senza dati, e salva un PNG per ciascuno.
 * Usa gli stessi RemoteViews che Android mostra nella schermata Home, senza passare dal launcher.
 */
@OptIn(ExperimentalGlanceApi::class)
class WidgetScreenshotTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ctx = instrumentation.targetContext
    private val dir = File(ctx.getExternalFilesDir(null), "widgets").apply { deleteRecursively(); mkdirs() }
    private val failures = StringBuilder()

    private val full = WidgetSnapshot(
        hasHealth = true, recovery = 72, strain = 9.4, sleep = 81, sleepMinutes = 445,
        food = WidgetFood(1240, 2200, 82, 135, 140, 425, 38, 70),
        workouts = listOf(WidgetWorkout("Corsa", 42, 8.1), WidgetWorkout("Palestra", 65, 10.2), WidgetWorkout("Camminata", 30, 3.0)),
        events = listOf(
            WidgetEvent("Oggi 18:30", "Cena con Marco", 0xFF3B82F6.toInt()),
            WidgetEvent("Domani 09:00", "Visita dal dentista", 0xFFEF4444.toInt()),
            WidgetEvent("Dom 21 dic, tutto il giorno", "Compleanno di Giulia", 0xFF22C55E.toInt()),
            WidgetEvent("Lun 22 dic 07:00", "Allenamento in palestra", 0xFFF59E0B.toInt()),
            WidgetEvent("Mar 23 dic 19:00", "Cena di Natale in ufficio", 0xFF3B82F6.toInt()),
        ),
        calendarState = CalendarState.READY,
    )
    private val empty = WidgetSnapshot(
        hasHealth = false, recovery = null, strain = null, sleep = null, sleepMinutes = null,
        food = WidgetFood(0, 2200, 0, 135, 0, 425, 0, 70),
        workouts = emptyList(), events = emptyList(), calendarState = CalendarState.NONE_CHOSEN,
    )

    @After fun reset() { WidgetData.testSnapshot = null }

    private fun options(w: Int, h: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
        putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(w.toFloat(), h.toFloat())))
    }

    private fun shoot(name: String, widget: GlanceAppWidget, w: Int, h: Int) {
        try {
            val views = runBlocking { widget.runComposition(ctx, options = options(w, h)).first() }
            val d = ctx.resources.displayMetrics.density
            val wPx = (w * d).toInt()
            val hPx = (h * d).toInt()
            var bmp: Bitmap? = null
            instrumentation.runOnMainSync {
                val view = views.apply(ctx, FrameLayout(ctx))
                view.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, wPx, hPx)
                bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888).also {
                    val c = Canvas(it)
                    c.drawColor(0xFF555566.toInt())
                    view.draw(c)
                }
            }
            File(dir, "$name.png").outputStream().use { bmp!!.compress(Bitmap.CompressFormat.PNG, 90, it) }
        } catch (t: Throwable) {
            failures.append(name).append(": ").append(t.stackTraceToString().take(1500)).append('\n')
        }
    }

    @Test
    fun allWidgets() {
        val cases = listOf(
            Triple("giant", { GiantWidget() }, listOf(180 to 260, 250 to 420, 300 to 560, 360 to 640)),
            Triple("overview", { OverviewWidget() }, listOf(180 to 200, 250 to 260, 300 to 330, 360 to 420)),
            Triple("food", { FoodWidget() }, listOf(150 to 130, 220 to 130, 300 to 150, 360 to 200)),
            Triple("pulse", { PulseWidget() }, listOf(180 to 110, 290 to 130, 360 to 140, 360 to 190, 360 to 230, 360 to 330)),
            Triple("calendar", { CalendarWidget() }, listOf(180 to 120, 300 to 150, 300 to 300)),
        )
        for ((snapName, snap) in listOf("dati" to full, "vuoto" to empty)) {
            WidgetData.testSnapshot = snap
            for ((name, make, sizes) in cases) {
                for ((w, h) in sizes) shoot("${name}_${w}x${h}_$snapName", make(), w, h)
            }
        }
        if (failures.isNotEmpty()) File(dir, "FAILURES.txt").writeText(failures.toString())
    }
}
