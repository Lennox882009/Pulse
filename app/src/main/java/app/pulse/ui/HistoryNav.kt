package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pulse.data.HistoryRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Scorrimento di un periodo con le frecce, "Oggi" per tornare al presente e "Storico" per aprire la vista a tutto schermo. */
@Composable
fun PeriodHeader(
    label: String,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onNow: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        TextButton(onClick = onPrev, enabled = canPrev) { Text("‹", color = if (canPrev) C.text else C.dim.copy(alpha = 0.3f), fontSize = 22.sp) }
        Text(label, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = onNext, enabled = canNext) { Text("›", color = if (canNext) C.text else C.dim.copy(alpha = 0.3f), fontSize = 22.sp) }
    }
    if (onNow != null || onExpand != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (onNow != null) TextButton(onClick = onNow) { Text("Torna a oggi", color = C.accent, fontSize = 13.sp) } else Spacer(Modifier.width(1.dp))
            if (onExpand != null) TextButton(onClick = onExpand) { Text("Tutto lo storico ⤢", color = C.accent, fontSize = 13.sp) }
        }
    }
}

/** Scorrimento laterale: verso destra il periodo precedente, verso sinistra il successivo. */
fun Modifier.periodSwipe(onPrev: () -> Unit, onNext: () -> Unit): Modifier = pointerInput(onPrev, onNext) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            if (total > 90f) onPrev() else if (total < -90f) onNext()
            total = 0f
        },
        onDragCancel = { total = 0f },
        onHorizontalDrag = { _, d -> total += d },
    )
}

private val monthFmt = DateTimeFormatter.ofPattern("MMM yy", Locale.ITALIAN)
private val dayFmtLong = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ITALIAN)

/**
 * Tutta la storia di una serie in una pagina a tutto schermo: scorre di lato, parte da oggi e si può raggruppare
 * per giorni, settimane o mesi. [sum] = somma invece della media quando si raggruppa.
 */
@Composable
fun HistoryExplorer(
    title: String,
    color: Color,
    series: List<Pair<LocalDate, Double?>>,
    fmt: (Double) -> String,
    bars: Boolean = true,
    goal: Double? = null,
    sum: Boolean = false,
    initialScale: Int = 0,
    extra: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableIntStateOf(initialScale) }
    var selected by remember(scale) { mutableStateOf<Int?>(null) }
    val data = remember(series, scale) { HistoryRange.bucket(series, scale, sum) }
    val scroll = rememberScrollState()
    val slotDp = when (scale) { 0 -> 16.dp; 1 -> 28.dp; else -> 44.dp }
    val measurer = rememberTextMeasurer()
    val labelColor = C.dim
    LaunchedEffect(scale, data.size) { scroll.scrollTo(scroll.maxValue) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Chiudi", onDismiss)
                Text(title, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
            }
            PillSelector(listOf("Giorni", "Settimane", "Mesi"), scale, { scale = it })
            if (extra != null) { Spacer(Modifier.height(8.dp)); extra() }
            Spacer(Modifier.height(16.dp))
            val picked = selected?.let { data.getOrNull(it) }
            val values = data.mapNotNull { it.second }
            Text(
                picked?.second?.let { fmt(it) } ?: if (picked != null) "nessun dato" else values.lastOrNull()?.let { fmt(it) } ?: "--",
                color = color, fontSize = 36.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                picked?.let { (d, _) ->
                    when (scale) { 0 -> d.format(dayFmtLong); 1 -> "settimana dal ${d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN))}"; else -> d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN)) }
                } ?: "Tocca una barra per vedere il valore. Scorri di lato per tornare indietro nel tempo.",
                color = C.dim, fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            val top = (values + listOfNotNull(goal)).maxOrNull()?.takeIf { it > 0 } ?: 1.0
            val bottom = if (bars) 0.0 else (values.minOrNull() ?: 0.0).let { lo -> lo - (top - lo) * 0.15 }
            val span = (top - bottom).takeIf { it > 1e-9 } ?: 1.0
            Box(Modifier.fillMaxWidth().weight(1f).horizontalScroll(scroll)) {
                Canvas(
                    Modifier
                        .width(slotDp * data.size.coerceAtLeast(1))
                        .fillMaxSize()
                        .pointerInput(data.size, slotDp) {
                            detectTapGestures { pos ->
                                val slot = size.width.toFloat() / data.size.coerceAtLeast(1)
                                val i = (pos.x / slot).toInt().coerceIn(0, (data.size - 1).coerceAtLeast(0))
                                selected = if (selected == i) null else i
                            }
                        },
                ) {
                    val labelH = 22.dp.toPx()
                    val h = size.height - labelH
                    val slot = size.width / data.size.coerceAtLeast(1)
                    goal?.let {
                        val gy = (h * (1 - (it - bottom) / span)).toFloat()
                        drawLine(
                            labelColor.copy(alpha = 0.6f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        )
                    }
                    if (bars) {
                        val barW = (slot * 0.64f).coerceAtLeast(2f)
                        data.forEachIndexed { i, (_, v) ->
                            val value = v ?: return@forEachIndexed
                            val bh = (h * ((value - bottom) / span)).toFloat().coerceAtLeast(2f)
                            drawRoundRect(
                                if (selected == null || selected == i) color else color.copy(alpha = 0.35f),
                                Offset(slot * i + (slot - barW) / 2, h - bh), Size(barW, bh), CornerRadius(barW / 3, barW / 3),
                            )
                        }
                    } else {
                        var path = Path()
                        var open = false
                        data.forEachIndexed { i, (_, v) ->
                            if (v == null) {
                                if (open) { drawPath(path, color, style = Stroke(2.dp.toPx())); path = Path(); open = false }
                                return@forEachIndexed
                            }
                            val x = slot * i + slot / 2
                            val y = (h * (1 - (v - bottom) / span)).toFloat()
                            if (!open) { path.moveTo(x, y); open = true } else path.lineTo(x, y)
                            if (selected == i) drawCircle(color, 5.dp.toPx(), Offset(x, y))
                        }
                        if (open) drawPath(path, color, style = Stroke(2.dp.toPx()))
                    }
                    var lastLabel = ""
                    var lastX = -1000f
                    data.forEachIndexed { i, (d, _) ->
                        val text = if (scale == 2) d.format(monthFmt) else d.format(DateTimeFormatter.ofPattern("MMM yy", Locale.ITALIAN))
                        val x = slot * i
                        if (text != lastLabel && x - lastX > 56.dp.toPx()) {
                            drawText(measurer, text, Offset(x, h + 4.dp.toPx()), style = TextStyle(color = labelColor, fontSize = 11.sp))
                            lastX = x
                        }
                        lastLabel = text
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (values.isNotEmpty()) Text(
                "Media ${fmt(values.average())} · minimo ${fmt(values.min())} · massimo ${fmt(values.max())} · ${values.size} ${if (scale == 0) "giorni" else if (scale == 1) "settimane" else "mesi"} con dati",
                color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

/** Serie giornaliera completa dal primo giorno con dati fino a oggi, con null dove manca il dato. */
fun fullSeries(oldest: LocalDate?, today: LocalDate, byDate: Map<LocalDate, Double?>): List<Pair<LocalDate, Double?>> {
    val first = oldest ?: today.minusDays(6)
    val n = java.time.temporal.ChronoUnit.DAYS.between(first, today).toInt().coerceAtLeast(6) + 1
    return (n - 1 downTo 0).map { off -> today.minusDays(off.toLong()).let { it to byDate[it] } }
}
