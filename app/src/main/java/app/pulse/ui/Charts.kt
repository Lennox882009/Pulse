package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.data.ChartMath
import app.pulse.data.SickDays
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un punto di un grafico: [value] è null se quel giorno non ha dati. */
data class ChartPoint(val date: LocalDate, val value: Double?)

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** Selettore 7 / 30 / 90 giorni. */
@Composable
fun RangeSelector(selected: Int, onSelect: (Int) -> Unit, options: List<Int> = listOf(7, 30, 90)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { d ->
            FilterChip(selected = selected == d, onClick = { onSelect(d) }, label = { Text("$d g") })
        }
    }
}

/** Tocco e trascinamento: restituisce l'indice del punto più vicino, con una vibrazione leggera a ogni cambio. */
@Composable
private fun Modifier.chartTouch(count: Int, onSelect: (Int?) -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    var last by remember { mutableStateOf(-1) }
    fun pick(x: Float, width: Float) {
        val i = ChartMath.nearestIndex(x, width, count)
        if (i != last) {
            last = i
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onSelect(i)
    }
    fun clear() {
        last = -1
        onSelect(null)
    }
    return this
        .pointerInput(count) {
            detectTapGestures(onPress = { pos ->
                pick(pos.x, size.width.toFloat())
                tryAwaitRelease()
                clear()
            })
        }
        .pointerInput(count) {
            detectDragGestures(
                onDragStart = { pos -> pick(pos.x, size.width.toFloat()) },
                onDrag = { change, _ -> pick(change.position.x, size.width.toFloat()) },
                onDragEnd = { clear() },
                onDragCancel = { clear() },
            )
        }
}

@Composable
private fun ChartHeader(point: ChartPoint?, fallback: String, color: Color, fmt: (Double) -> String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            point?.value?.let(fmt) ?: if (point != null) "--" else fallback,
            color = color,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(point?.date?.format(dayFmt) ?: "", color = C.dim, fontSize = 12.sp)
    }
}

@Composable
private fun AxisDates(points: List<ChartPoint>) {
    if (points.size < 2) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(points.first().date.format(shortFmt), color = C.dim, fontSize = 11.sp)
        Text(points[points.size / 2].date.format(shortFmt), color = C.dim, fontSize = 11.sp)
        Text(points.last().date.format(shortFmt), color = C.dim, fontSize = 11.sp)
    }
}

/**
 * Grafico a linea. Si disegna progressivamente da sinistra, mostra la fascia della norma (mediana ± 1 dev. std.)
 * e, trascinando il dito, una guida con il valore del giorno.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    color: Color,
    animationId: String,
    modifier: Modifier = Modifier,
    chartHeight: androidx.compose.ui.unit.Dp = 170.dp,
    showBand: Boolean = true,
    /** Giorni che si vedono nel grafico ma non entrano nella fascia della norma. */
    sick: SickDays = SickDays(),
    fmt: (Double) -> String = { "%.0f".format(it) },
) {
    var selected by remember { mutableStateOf<Int?>(null) }
    val values = points.map { it.value }
    val norm = if (showBand) ChartMath.norm(points.map { it.date to it.value }, sick) else null
    val band = norm?.band
    val (lo, hi) = ChartMath.range(values, band)
    val reveal = rememberSpringValue(1f, "$animationId-${points.size}")
    val last = points.lastOrNull { it.value != null }

    Column(modifier) {
        ChartHeader(selected?.let { points.getOrNull(it) } ?: last, "--", color, fmt)
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .chartTouch(points.size) { selected = it },
        ) {
            val w = size.width
            val h = size.height
            fun x(i: Int) = if (points.size <= 1) w / 2 else w * i / (points.size - 1)
            fun y(v: Double) = (h * (1 - (v - lo) / (hi - lo))).toFloat()

            for (g in 0..2) {
                val gy = h * g / 2f
                drawLine(C.dim.copy(alpha = 0.15f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
            }
            band?.let { (b0, b1) ->
                drawRect(color.copy(alpha = 0.10f), Offset(0f, y(b1)), Size(w, y(b0) - y(b1)))
            }
            clipRect(right = w * reveal.coerceIn(0f, 1f)) {
                val path = Path()
                var open = false
                points.forEachIndexed { i, p ->
                    val v = p.value
                    if (v == null) {
                        open = false
                    } else if (!open) {
                        path.moveTo(x(i), y(v))
                        open = true
                    } else {
                        path.lineTo(x(i), y(v))
                    }
                }
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (points.size <= 31) {
                    points.forEachIndexed { i, p ->
                        p.value?.let { drawCircle(color, 3.dp.toPx(), Offset(x(i), y(it))) }
                    }
                }
            }
            selected?.let { i ->
                drawLine(C.text.copy(alpha = 0.5f), Offset(x(i), 0f), Offset(x(i), h), strokeWidth = 1.dp.toPx())
                points.getOrNull(i)?.value?.let {
                    drawCircle(C.bg, 6.dp.toPx(), Offset(x(i), y(it)))
                    drawCircle(color, 4.5.dp.toPx(), Offset(x(i), y(it)))
                }
            }
        }
        AxisDates(points)
        val note = when {
            norm == null -> null
            norm.waiting -> "La tua norma è in calibrazione dopo il malessere: ${norm.healthy}/${app.pulse.data.HrvBaseline.MIN_NIGHTS} giorni sani in questo periodo"
            band == null -> null
            else -> "Fascia chiara: la tua norma (mediana ± 1 dev. std.)" + if (norm.excluded > 0) ", senza i giorni di malessere" else ""
        }
        note?.let { Text(it, color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)) }
    }
}

/** Grafico a barre che crescono dal basso, con linea facoltativa dell'obiettivo. */
@Composable
fun BarChart(
    points: List<ChartPoint>,
    color: Color,
    animationId: String,
    modifier: Modifier = Modifier,
    chartHeight: androidx.compose.ui.unit.Dp = 170.dp,
    goal: Double? = null,
    fmt: (Double) -> String = { "%.0f".format(it) },
) {
    var selected by remember { mutableStateOf<Int?>(null) }
    val top = (points.mapNotNull { it.value } + listOfNotNull(goal)).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val grow = rememberSpringValue(1f, "$animationId-${points.size}")
    val last = points.lastOrNull { it.value != null }

    Column(modifier) {
        ChartHeader(selected?.let { points.getOrNull(it) } ?: last, "--", color, fmt)
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .chartTouch(points.size) { selected = it },
        ) {
            val w = size.width
            val h = size.height
            val slot = w / points.size.coerceAtLeast(1)
            val barW = (slot * 0.62f).coerceAtLeast(2f)
            points.forEachIndexed { i, p ->
                val v = p.value ?: return@forEachIndexed
                val bh = (h * (v / top)).toFloat() * grow.coerceIn(0f, 1f)
                val isSel = selected == i
                drawRoundRect(
                    color = if (isSel || selected == null) color else color.copy(alpha = 0.4f),
                    topLeft = Offset(slot * i + (slot - barW) / 2, h - bh),
                    size = Size(barW, bh.coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(barW / 3, barW / 3),
                )
            }
            goal?.let {
                val gy = (h * (1 - it / top)).toFloat()
                drawLine(
                    C.text.copy(alpha = 0.5f), Offset(0f, gy), Offset(w, gy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                )
            }
        }
        AxisDates(points)
    }
}
