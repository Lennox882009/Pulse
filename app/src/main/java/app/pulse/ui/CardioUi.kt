package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.CardioStats
import app.pulse.data.WorkoutItem
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun durationText(min: Double): String {
    val m = Math.round(min).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

/**
 * Schede Cardio in cima alla pagina Sport: durata e energia degli allenamenti del mese (linea del mese scorso a confronto),
 * VO2 max e calo della frequenza cardiaca dopo l'ultimo allenamento adatto. Senza dato dicono «Nessun dato».
 */
@Composable
fun CardioCards(vm: MainViewModel, workouts: List<WorkoutItem>) {
    LaunchedEffect(workouts.size) { vm.loadCardioExtras(workouts) }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val dur = remember(workouts, today) { CardioStats.cumulative(workouts, CardioStats.Kind.DURATION, today, zone) }
    val en = remember(workouts, today) { CardioStats.cumulative(workouts, CardioStats.Kind.ENERGY, today, zone) }
    val extras = vm.cardioExtras
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TrendCard("Durata attività", dur, ::durationText, Modifier.weight(1f))
            TrendCard("Energia attiva", en, { "%.0f kcal".format(it) }, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val vo2 = extras?.vo2
            SimpleCard(
                "VO₂ max",
                vo2?.let { "%.1f".format(it.second) } ?: "Nessun dato",
                vo2?.let { "ml/kg/min · " + DateTimeFormatter.ofPattern("d MMM").withZone(zone).format(it.first) }
                    ?: if (extras == null) "Leggo…" else "Il dispositivo non lo fornisce a Health Connect",
                Color.Unspecified, Modifier.weight(1f),
            )
            val bpm = extras?.recoveryBpm
            SimpleCard(
                "Recupero dopo l'allenamento",
                bpm?.let { "$it bpm" } ?: "Nessun dato",
                bpm?.let { CardioStats.recoveryLevel(it).word + " · ${extras.recoveryTitle}, primo minuto" }
                    ?: if (extras == null) "Leggo…" else "Serve un allenamento recente con i battiti anche dopo la fine",
                bpm?.let { levelColor(CardioStats.recoveryLevel(it)) } ?: Color.Unspecified, Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TrendCard(title: String, c: CardioStats.Cumulative, fmt: (Double) -> String, modifier: Modifier) {
    Column(modifier.glass(RoundedCornerShape(20.dp)).padding(14.dp)) {
        Text(title, color = C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val shownTotal = rememberSpringValue(c.total.toFloat(), "cardio-$title")
        Text(fmt(shownTotal.toDouble()), color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        Text("questo mese · mese scorso ${fmt(c.prevAtSameDay)}", color = C.dim, fontSize = 11.sp, lineHeight = 14.sp)
        Spacer(Modifier.height(8.dp))
        val top = maxOf(c.previous.maxOrNull() ?: 0.0, c.total, 1.0)
        val cur = C.strain
        val prev = C.dim
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val pad = 4.dp.toPx()
            val w = size.width - 2 * pad
            val h = size.height - 2 * pad
            val n = c.previous.size.coerceAtLeast(2)
            fun line(v: List<Double>, color: Color, width: Float) {
                if (v.size < 2) return
                val path = Path()
                v.forEachIndexed { i, y ->
                    val px = pad + w * i / (n - 1)
                    val py = pad + h * (1f - (y / top).toFloat())
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
            }
            line(c.previous, prev.copy(alpha = 0.55f), 2.dp.toPx())
            line(c.current, cur, 2.5.dp.toPx())
            if (c.current.isNotEmpty()) {
                val i = c.current.lastIndex
                drawCircle(cur, 3.5.dp.toPx(), Offset(pad + w * i / (n - 1), pad + h * (1f - (c.total / top).toFloat())))
            }
        }
    }
}

@Composable
private fun SimpleCard(title: String, value: String, caption: String, valueColor: Color, modifier: Modifier) {
    Column(modifier.glass(RoundedCornerShape(20.dp)).padding(14.dp)) {
        Text(title, color = C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            value, color = if (valueColor == Color.Unspecified) C.text else valueColor,
            fontSize = if (value == "Nessun dato") 18.sp else 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp),
        )
        Text(caption, color = C.dim, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
