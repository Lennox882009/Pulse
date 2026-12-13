package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pulse.MainViewModel
import app.pulse.data.TimerRun
import kotlinx.coroutines.delay

private fun clock(sec: Int) = "%02d:%02d".format(sec / 60, sec % 60)

/** Timer guidato a tutto schermo: un passo alla volta, con pausa, salta e termina. Resta acceso lo schermo. */
@Composable
fun RecoveryTimerScreen(vm: MainViewModel) {
    val run = vm.timerRun ?: return
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var confirmEnd by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val haptic = LocalHapticFeedback.current
    val finished = run.finished(now)
    val index = run.stepIndex(now)
    LaunchedEffect(finished) { if (finished) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.timerComplete() } }
    LaunchedEffect(index) { if (!finished && index > 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    Dialog(
        onDismissRequest = { if (finished) vm.timerClose(false) else confirmEnd = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize().background(C.bg)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(run.plan.type, color = C.dim, fontSize = 15.sp)
                if (finished) {
                    Spacer(Modifier.height(40.dp))
                    Text("Sessione completata", color = C.text, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(
                        "Registrata nel Recupero: ${run.sessionMinutes(now).coerceAtLeast(1)} min" +
                            (if (run.skippedMs > 0) " (i passi saltati non contano)" else "") + ".",
                        color = C.dim, fontSize = 15.sp, textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { vm.timerClose(false) },
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).height(52.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                    ) { Text("Chiudi", fontWeight = FontWeight.Bold) }
                } else {
                    val step = run.plan.steps[index]
                    Text("Passo ${index + 1} di ${run.plan.steps.size}", color = C.dim, fontSize = 14.sp)
                    Text(step.name, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    val left = run.stepRemainingSec(now)
                    val frac = if (step.seconds > 0) 1f - left.toFloat() / step.seconds else 0f
                    val track = C.text.copy(alpha = 0.10f)
                    val accent = C.accent
                    Box(Modifier.fillMaxWidth(0.72f).aspectRatio(1f).padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.minDimension * 0.07f
                            val inset = w / 2
                            val sz = Size(size.width - w, size.height - w)
                            drawArc(track, -90f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
                            drawArc(accent, -90f, 360f * frac, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
                        }
                        Text(clock(left), color = C.text, fontSize = 54.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        run.plan.steps.getOrNull(index + 1)?.let { "Prossimo: ${it.name}" } ?: "Ultimo passo",
                        color = C.dim, fontSize = 15.sp, textAlign = TextAlign.Center,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (run.running) vm.timerPause() else vm.timerResume() },
                            modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = C.accent, contentColor = C.onAccent),
                        ) { Text(if (run.running) "Pausa" else "Riprendi", fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = { vm.timerSkip() }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp)) { Text("Salta", color = C.text) }
                    }
                    TextButton(onClick = { confirmEnd = true }, modifier = Modifier.fillMaxWidth()) { Text("Termina", color = C.bad) }
                    Text(
                        "Il timer segue l'orologio anche se esci dall'app, ma suona e vibra solo con lo schermo acceso qui.",
                        color = C.dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    if (confirmEnd && !finished) EndDialog(vm, run, now) { confirmEnd = false }
}

@Composable
private fun EndDialog(vm: MainViewModel, run: TimerRun, now: Long, onBack: () -> Unit) {
    val min = run.sessionMinutes(now)
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text("Terminare la sessione?") },
        text = { Text(if (min > 0) "Hai fatto circa $min min. Vuoi registrarli nel Recupero?" else "Hai fatto meno di mezzo minuto: non verrà registrato nulla.") },
        confirmButton = {
            TextButton(onClick = { vm.timerClose(true) }) { Text(if (min > 0) "Registra $min min" else "Chiudi", color = C.accent) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onBack) { Text("Continua") }
                if (min > 0) TextButton(onClick = { vm.timerClose(false) }) { Text("Scarta", color = C.bad) }
            }
        },
    )
}
