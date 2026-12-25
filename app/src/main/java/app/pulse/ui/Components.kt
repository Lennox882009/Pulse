package app.pulse.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.HcStatus
import app.pulse.MainViewModel
import app.pulse.data.DayMetrics

fun fmtMin(m: Int): String = "${m / 60}h ${m % 60}m"

@Composable
fun PCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp))
            .padding(16.dp),
        content = content,
    )
}

/**
 * Anello di avanzamento. Con [animationId] si riempie con una molla alla prima comparsa e quando [progress] cambia.
 * Il tratto usa un gradiente angolare e un leggero alone dello stesso colore.
 */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    diameter: Dp,
    stroke: Dp = 10.dp,
    animationId: String? = null,
    goalArc: ClosedFloatingPointRange<Float>? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val target = progress.coerceIn(0f, 1f)
    val shown = if (animationId != null) rememberSpringValue(target, animationId).coerceIn(0f, 1f) else target
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val topLeft = Offset(w / 2, w / 2)
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(
                color = color.copy(alpha = 0.18f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arc,
                style = Stroke(w, cap = StrokeCap.Round),
            )
            if (shown > 0.005f) {
                val sweep = 360f * shown
                // Alone leggero sotto il tratto
                drawArc(
                    color = color.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = Stroke(w * 1.5f, cap = StrokeCap.Round),
                )
                rotate(-90f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to color.copy(alpha = 0.75f),
                            shown to color,
                            1f to color,
                        ),
                        startAngle = 0f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arc,
                        style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
            }
            goalArc?.let { g ->
                // Arco tratteggiato interno con l'obiettivo del giorno (g in 0..1)
                val inset = w * 1.6f
                drawArc(
                    color = C.text.copy(alpha = 0.55f),
                    startAngle = -90f + 360f * g.start.coerceIn(0f, 1f),
                    sweepAngle = 360f * (g.endInclusive.coerceIn(0f, 1f) - g.start.coerceIn(0f, 1f)),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(this.size.width - 2 * inset, this.size.height - 2 * inset),
                    style = Stroke(
                        2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    ),
                )
            }
        }
        content()
    }
}

@Composable
fun StatTile(label: String, value: String, sub: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .glass(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Text(label, color = C.dim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text(value, color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (sub != null) {
            Spacer(Modifier.height(2.dp))
            Text(sub, color = C.dim, fontSize = 12.sp)
        }
    }
}

@Composable
fun CenterMessage(
    title: String,
    body: String,
    buttonText: String? = null,
    onClick: () -> Unit = {},
    secondaryButtonText: String? = null,
    onSecondaryClick: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, color = C.dim, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (buttonText != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
            ) { Text(buttonText) }
        }
        if (secondaryButtonText != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSecondaryClick) { Text(secondaryButtonText, color = C.text) }
        }
    }
}

/** Durata della dissolvenza tra due giorni: uscita breve, poi ingresso. */
internal const val DAY_FADE_OUT_MS = 90
private const val DAY_FADE_IN_MS = 180

/** Mostra caricamento, errore di disponibilita o richiesta permessi; altrimenti il contenuto. */
@Composable
fun HealthGate(
    vm: MainViewModel,
    onRequest: () -> Unit,
    dayNav: Boolean = false,
    inbox: Boolean = false,
    content: @Composable (DayMetrics) -> Unit,
) {
    when (vm.status) {
        HcStatus.CHECKING -> SkeletonScreen()
        HcStatus.UNAVAILABLE -> CenterMessage(
            "Health Connect non disponibile",
            "Questo telefono non ha Health Connect attivo. Aprilo da Impostazioni > Salute e Fitness (o installalo dal Play Store) e riprova.",
            secondaryButtonText = "Prova con dati demo",
            onSecondaryClick = vm::showDemoData,
        )
        HcStatus.NEEDS_PERMISSION -> CenterMessage(
            "Collega i tuoi dati",
            "Pulse legge sonno, battito, HRV, passi e allenamenti da Health Connect. I dati del Fitbit sincronizzati in Health Connect compaiono qui quando concedi i permessi.",
            "Concedi i permessi",
            onRequest,
            secondaryButtonText = "Prova con dati demo",
            onSecondaryClick = vm::showDemoData,
        )
        HcStatus.READY -> {
            val m = if (dayNav) vm.shownMetrics() else vm.metrics?.let { vm.personalize(it) }
            val pastDay = dayNav && vm.selectedDate != null
            Column(Modifier.fillMaxSize()) {
                if (dayNav) DayHeader(vm, inbox)
                val shown = vm.requestedDate ?: java.time.LocalDate.now()
                // Cambio di giorno: le schede sfumano, cambiano mentre non si vedono e ricompaiono allo stesso punto.
                val motion = rememberMotionEnabled()
                val switching = dayNav && vm.daySwitching
                val fade by animateFloatAsState(
                    targetValue = if (switching) 0f else 1f,
                    animationSpec = if (!motion) snap() else tween(if (switching) DAY_FADE_OUT_MS else DAY_FADE_IN_MS),
                    label = "day-fade",
                )
                Box(
                    Modifier.weight(1f).then(
                        if (dayNav) Modifier.swipeHorizontal(
                            onLeft = { vm.selectDate(shown.plusDays(1).takeIf { it.isBefore(java.time.LocalDate.now()) }) },
                            onRight = { vm.selectDate(shown.minusDays(1)) },
                        ) else Modifier,
                    ).graphicsLayer { alpha = fade },
                ) {
                    CompositionLocalProvider(LocalSnapValues provides (dayNav && vm.dayChanged)) {
                        when {
                            m != null -> content(m)
                            pastDay -> CenterMessage(
                                "Nessun dato per questo giorno",
                                "Pulse non ha dati salvati per questa data. L'importazione dello storico copre i giorni scelti in Impostazioni.",
                            )
                            else -> SkeletonScreen()
                        }
                    }
                }
            }
        }
        HcStatus.DEMO -> {
            val m = vm.metrics?.let { vm.personalize(it) }
            if (m == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = C.accent)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    PCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text("Modalità demo", color = C.warn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Questi valori sono di esempio, non provengono da te. Premi Aggiorna per tornare a Health Connect.",
                            color = C.dim,
                            fontSize = 12.sp,
                        )
                    }
                    Box(Modifier.weight(1f)) { content(m) }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        color = C.text,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
fun LabeledBar(label: String, value: Int, goal: Int, color: Color, unit: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = C.text, fontSize = 14.sp)
            Text("$value / $goal $unit", color = C.dim, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        AnimatedBar(if (goal > 0) value.toFloat() / goal else 0f, color, "bar-$label-$goal-$value", height = 8.dp)
    }
}
