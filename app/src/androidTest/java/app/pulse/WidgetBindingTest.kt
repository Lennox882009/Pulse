package app.pulse

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.widget.CalendarWidget
import app.pulse.widget.FoodWidget
import app.pulse.widget.GiantWidget
import app.pulse.widget.OverviewWidget
import app.pulse.widget.OverviewWidgetReceiver
import app.pulse.widget.PulseWidget
import app.pulse.widget.PulseWidgets
import app.pulse.widget.GiantWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File

/** Collega davvero un widget Generale e uno Completo, lancia l'aggiornamento di tutti e scrive quali id Glance associa a ogni widget. */
class WidgetBindingTest {
    @Test
    fun idsPerWidget() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val out = StringBuilder()
        val grant = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            inst.uiAutomation.executeShellCommand("cmd appwidget grantbind --package app.pulse --user 0"),
        ).use { it.readBytes().decodeToString() }
        out.appendLine("grantbind: $grant")
        inst.uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
        val awm = AppWidgetManager.getInstance(ctx)
        val host = AppWidgetHost(ctx, 0x504c)
        val ids = listOf(OverviewWidgetReceiver::class.java, GiantWidgetReceiver::class.java).map { r ->
            val id = host.allocateAppWidgetId()
            val ok = awm.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, r))
            out.appendLine("bind ${r.simpleName} id=$id ok=$ok")
            id
        }
        runBlocking {
            val gm = GlanceAppWidgetManager(ctx)
            suspend fun dump(tag: String) {
                out.appendLine("-- $tag")
                for ((name, cls) in listOf(
                    "Pulse" to PulseWidget::class.java, "Calendar" to CalendarWidget::class.java, "Food" to FoodWidget::class.java,
                    "Overview" to OverviewWidget::class.java, "Giant" to GiantWidget::class.java,
                )) out.appendLine("$name -> ${runCatching { gm.getGlanceIds(cls) }.getOrElse { "ERR $it" }}")
            }
            dump("prima")
            PulseWidgets.updateAll(ctx)
            Thread.sleep(3000)
            dump("dopo updateAll")
        }
        ids.forEach { host.deleteAppWidgetId(it) }
        inst.uiAutomation.dropShellPermissionIdentity()
        val dir = File(ctx.getExternalFilesDir(null), "anim").apply { mkdirs() }
        File(dir, "binding.txt").writeText(out.toString())
    }
}

/** Un aggiornamento destinato al widget Generale, mandato senza indirizzarlo a un solo ricevitore, non deve cambiarne il contenuto. */
class WidgetCrossUpdateTest {
    private fun texts(v: android.view.View, acc: MutableList<String>) {
        if (v is android.widget.TextView) acc += v.text.toString()
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), acc)
    }

    @Test
    fun updateForOverviewKeepsOverview() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val out = StringBuilder()
        inst.uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
        val awm = AppWidgetManager.getInstance(ctx)
        val host = AppWidgetHost(ctx, 0x504d)
        val id = host.allocateAppWidgetId()
        out.appendLine("bind ok=" + awm.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, OverviewWidgetReceiver::class.java)))
        var view: android.view.View? = null
        inst.runOnMainSync {
            host.startListening()
            view = host.createView(ctx, id, awm.getAppWidgetInfo(id))
            view!!.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1400, android.view.View.MeasureSpec.EXACTLY),
            )
            view!!.layout(0, 0, 1000, 1400)
        }
        fun dump(tag: String) {
            val acc = mutableListOf<String>()
            inst.runOnMainSync { texts(view!!, acc) }
            out.appendLine("$tag: $acc")
        }
        // 1) aggiorna il widget con il suo ricevitore
        ctx.sendBroadcast(
            android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(ComponentName(ctx, OverviewWidgetReceiver::class.java))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)),
        )
        Thread.sleep(5000)
        dump("dopo update proprio")
        // 2) lo stesso aggiornamento, mandato a tutti i ricevitori dell'app
        ctx.sendBroadcast(
            android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(ctx.packageName)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)),
        )
        Thread.sleep(6000)
        dump("dopo update a tutti")
        // 3) l'aggiornamento che l'app fa da sola all'apertura
        runBlocking { PulseWidgets.updateAll(ctx) }
        Thread.sleep(6000)
        dump("dopo PulseWidgets.updateAll")
        runBlocking { PulseWidgets.updateAll(ctx) }
        Thread.sleep(4000)
        dump("dopo secondo updateAll")
        inst.runOnMainSync { host.stopListening() }
        host.deleteAppWidgetId(id)
        inst.uiAutomation.dropShellPermissionIdentity()
        out.appendLine("--- registro widget")
        app.pulse.widget.WidgetLog.read(ctx).forEach { out.appendLine(it) }
        val dir = File(ctx.getExternalFilesDir(null), "anim").apply { mkdirs() }
        File(dir, "cross.txt").writeText(out.toString())
    }
}
