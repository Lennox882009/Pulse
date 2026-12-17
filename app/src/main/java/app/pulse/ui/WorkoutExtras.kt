package app.pulse.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.contracts.ExerciseRouteRequestContract
import app.pulse.MainViewModel
import app.pulse.data.SportNames
import app.pulse.data.WorkoutItem
import app.pulse.data.WorkoutStats
import java.time.Duration
import kotlin.math.cos

private val zoneNames = listOf("Molto leggera (50–60 %)", "Leggera (60–70 %)", "Moderata (70–80 %)", "Intensa (80–90 %)", "Massima (oltre il 90 %)")

/** Distanza, passo, dislivello, zone cardio e percorso di un allenamento: mostra solo ciò che Health Connect ha fornito. */
@Composable
fun WorkoutExtras(vm: MainViewModel, w: WorkoutItem) {
    val seconds = Duration.between(w.start, w.end).seconds
    androidx.compose.runtime.LaunchedEffect(w.id) { if (w.route.isEmpty()) vm.loadSavedRoute(w.id) }
    val route = w.route.takeIf { it.isNotEmpty() } ?: vm.savedRoutes[w.id].orEmpty()
    val pace = if (SportNames.hasPace(w.type)) WorkoutStats.paceSecPerKm(seconds, w.distanceM) else null
    Column(Modifier.fillMaxWidth()) {
        if (w.distanceM != null || w.elevGainM != null) {
            Spacer(Modifier.height(12.dp))
            val rows = listOfNotNull(
                w.distanceM?.let { "Distanza" to WorkoutStats.distanceText(it) },
                pace?.let { "Passo medio" to WorkoutStats.paceText(it) },
                w.elevGainM?.let { "Dislivello positivo" to "%.0f m".format(it) },
            )
            DataList {
                rows.forEachIndexed { i, (label, value) ->
                    if (i > 0) RowDivider()
                    DataRow(label, value)
                }
            }
        }
        w.zones?.takeIf { z -> z.sum() > 0 }?.let { z ->
            Text("Zone cardio", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
            val top = (z.maxOrNull() ?: 1).coerceAtLeast(1)
            val colors = listOf(C.dim, C.recovery, C.accent, C.strain, C.bad)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                z.forEachIndexed { i, m ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Z${i + 1} · ${zoneNames[i]}", color = C.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(if (m == 0) "0 min" else fmtMin(m), color = C.text, fontSize = 12.sp)
                        }
                        AnimatedBar(m.toFloat() / top, colors[i], "zone-${w.id}-$i", Modifier.padding(top = 3.dp), height = 6.dp)
                    }
                }
                Text("Sotto il 50 % della frequenza massima il tempo non conta nelle zone né nello sforzo.", color = C.dim, fontSize = 12.sp)
            }
        }
        if (route.size >= 2) {
            Text("Percorso", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
            RouteCanvas(route)
            Text("Il tracciato è disegnato senza mappa di sfondo: verde la partenza, rosso l'arrivo.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        } else if (w.routeNeedsConsent && route.isEmpty()) {
            val launcher = rememberLauncherForActivityResult(ExerciseRouteRequestContract()) { route ->
                if (route != null) vm.saveWorkoutRoute(w.id, route.route.map { it.latitude to it.longitude })
            }
            OutlinedButton(onClick = { launcher.launch(w.id) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("Mostra il percorso", color = C.text)
            }
            Text("Health Connect chiede il tuo consenso per condividere il tracciato di questo allenamento.", color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun RouteCanvas(points: List<Pair<Double, Double>>) {
    val line = C.strain
    Canvas(Modifier.fillMaxWidth().height(220.dp)) {
        val lats = points.map { it.first }
        val lons = points.map { it.second }
        val minLat = lats.min(); val maxLat = lats.max()
        val minLon = lons.min(); val maxLon = lons.max()
        val k = cos(Math.toRadians((minLat + maxLat) / 2)).coerceAtLeast(0.1)
        val w = ((maxLon - minLon) * k).coerceAtLeast(1e-6)
        val h = (maxLat - minLat).coerceAtLeast(1e-6)
        val pad = 14.dp.toPx()
        val scale = minOf((size.width - 2 * pad) / w, (size.height - 2 * pad) / h).toFloat()
        val ox = (size.width - (w * scale).toFloat()) / 2
        val oy = (size.height - (h * scale).toFloat()) / 2
        fun at(p: Pair<Double, Double>) = Offset(ox + (((p.second - minLon) * k) * scale).toFloat(), oy + (((maxLat - p.first)) * scale).toFloat())
        val path = Path()
        points.forEachIndexed { i, p -> val o = at(p); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color(0xFF3DBA6A), 6.dp.toPx(), at(points.first()))
        drawCircle(Color(0xFFE5484D), 6.dp.toPx(), at(points.last()))
    }
}

/** Barra sottile con le cinque zone cardio dell'allenamento in proporzione al tempo passato in ciascuna. */
@Composable
fun ZoneStrip(z: IntArray) {
    val colors = listOf(C.dim, C.recovery, C.accent, C.strain, C.bad)
    Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        z.forEachIndexed { i, m -> if (m > 0) Box(Modifier.weight(m.toFloat()).height(6.dp).background(colors[i])) }
    }
}
