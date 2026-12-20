package app.pulse.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.pulse.MainActivity
import app.pulse.data.HealthHistoryStore
import java.time.LocalDate

/** Widget con Recupero, Sforzo e Sonno di oggi, letti dal database locale. Toccandolo si apre l'app. */
class PulseWidget : GlanceAppWidget() {
    override val sizeMode = androidx.glance.appwidget.SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetLog.add(context, "disegna ${javaClass.simpleName} $id")
        val today = runCatching { HealthHistoryStore(context).loadDay(LocalDate.now(), emptyList()) }.getOrNull()
        val recovery = today?.recovery
        val recoveryText = recovery?.let { "$it%" } ?: "--"
        val strainText = today?.takeIf { it.strain > 0 }?.let { "%.1f".format(it.strain) } ?: "--"
        val sleepText = today?.sleep?.score?.toString() ?: "--"
        val recoveryColor = when {
            recovery == null -> Color(0xFF9A9AAB)
            recovery >= 67 -> Color(0xFF22C55E)
            recovery >= 34 -> Color(0xFFF59E0B)
            else -> Color(0xFFEF4444)
        }
        provideContent {
            val size = androidx.glance.LocalSize.current
            val sc = WidgetMath.scale(size.width.value, size.height.value, 180f, 110f)
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFF16161D)))
                    .cornerRadius(24.dp)
                    .padding(14.dp)
                    .clickable(actionStartActivity(android.content.Intent(context, MainActivity::class.java))),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Metric("Recupero", recoveryText, recoveryColor, sc)
                    Metric("Sforzo", strainText, Color(0xFF3B82F6), sc)
                    Metric("Sonno", sleepText, Color(0xFFA78BFA), sc)
                }
                Text(
                    if (today == null) "Apri Pulse per sincronizzare" else "Oggi",
                    style = TextStyle(color = ColorProvider(Color(0xFF9A9AAB)), fontSize = (11 * sc).sp),
                    modifier = GlanceModifier.padding(top = 8.dp),
                )
                LiveButton(context, sc, GlanceModifier.padding(top = 8.dp))
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Metric(label: String, value: String, color: Color, sc: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.padding(horizontal = 10.dp)) {
        Text(
            value,
            style = TextStyle(color = ColorProvider(color), fontSize = (26 * sc).sp, fontWeight = FontWeight.Bold),
        )
        Text(label, style = TextStyle(color = ColorProvider(Color(0xFFF4F4F7)), fontSize = (11 * sc).sp))
    }
}

class PulseWidgetReceiver : PulseReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PulseWidget()
}
