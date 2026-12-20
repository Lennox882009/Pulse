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
