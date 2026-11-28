package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.records.SleepSessionRecord
import app.pulse.data.SleepStageItem
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

/** Riga dell'ipnogramma: 0 sveglio, 1 REM, 2 leggero, 3 profondo; null per le fasi non classificate. */
internal fun hypnogramRow(stage: Int): Int? = when (stage) {
    SleepSessionRecord.STAGE_TYPE_AWAKE,
    SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
    SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> 0
    SleepSessionRecord.STAGE_TYPE_REM -> 1
    SleepSessionRecord.STAGE_TYPE_LIGHT,
    SleepSessionRecord.STAGE_TYPE_SLEEPING -> 2
    SleepSessionRecord.STAGE_TYPE_DEEP -> 3
    else -> null
}

/** Grafico a gradini con quattro righe (sveglio, REM, leggero, profondo) su asse orario. */
@Composable
fun Hypnogram(stages: List<SleepStageItem>, start: Instant, end: Instant) {
    val total = Duration.between(start, end).toMillis().coerceAtLeast(1L).toFloat()
    val colors = listOf(C.awake, C.rem, C.light, C.deep)
    val labels = listOf("Sveglio", "REM", "Leggero", "Profondo")
    val reveal = rememberSpringValue(1f, "hypnogram-${start.toEpochMilli()}")
    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.height(140.dp).padding(end = 8.dp),
            verticalArrangement = Arrangement.SpaceAround,
        ) {
            labels.forEach { Text(it, color = C.dim, fontSize = 10.sp) }
        }
        Canvas(Modifier.weight(1f).height(140.dp)) {
            val rowH = size.height / 4f
            for (r in 0..3) {
                drawLine(
                    C.dim.copy(alpha = 0.12f),
                    Offset(0f, rowH * r + rowH / 2),
                    Offset(size.width, rowH * r + rowH / 2),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            var prevRow: Int? = null
            stages.sortedBy { it.start }.forEach { st ->
                val row = hypnogramRow(st.stage) ?: return@forEach
                val x0 = size.width * (Duration.between(start, st.start).toMillis() / total)
                val x1 = size.width * (Duration.between(start, st.end).toMillis() / total)
                val y = rowH * row + rowH * 0.15f
                val w = ((x1 - x0) * reveal).coerceAtLeast(1f)
                drawRoundRect(colors[row], Offset(x0, y), Size(w, rowH * 0.7f), CornerRadius(4.dp.toPx()))
                prevRow?.let { pr ->
                    if (pr != row) {
                        drawLine(
                            colors[row].copy(alpha = 0.5f),
                            Offset(x0, rowH * pr + rowH / 2),
                            Offset(x0, rowH * row + rowH / 2),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                prevRow = row
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(hm.format(start), color = C.dim, fontSize = 11.sp)
        Text(hm.format(end), color = C.dim, fontSize = 11.sp)
    }
}
