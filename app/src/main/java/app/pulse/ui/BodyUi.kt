package app.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.BodyReport
import app.pulse.data.Hevy
import app.pulse.data.MuscleRecovery
import app.pulse.data.MuscleState
import app.pulse.data.WorkoutItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Una zona della sagoma (in un riquadro di 100 × 200); [muscle] nullo = parte non allenabile, solo disegno. */
class BodyRegion(val muscle: String?, val l: Float, val t: Float, val r: Float, val b: Float, val oval: Boolean = false) {
    val area get() = (r - l) * (b - t)
    fun contains(x: Float, y: Float): Boolean =
        if (oval) {
            val cx = (l + r) / 2; val cy = (t + b) / 2
            val dx = (x - cx) / ((r - l) / 2); val dy = (y - cy) / ((b - t) / 2)
            dx * dx + dy * dy <= 1f
        } else x in l..r && y in t..b
}

object BodyShapes {
    private val neutral = listOf(
        BodyRegion(null, 41f, 2f, 59f, 22f, true),            // testa
        BodyRegion(null, 45f, 21f, 55f, 29f),                  // collo
        BodyRegion(null, 33f, 28f, 67f, 94f),                  // busto
        BodyRegion(null, 12f, 30f, 28f, 98f, true), BodyRegion(null, 72f, 30f, 88f, 98f, true), // braccia
        BodyRegion(null, 8f, 94f, 20f, 108f, true), BodyRegion(null, 80f, 94f, 92f, 108f, true), // mani
        BodyRegion(null, 32f, 92f, 68f, 140f),                  // cosce
        BodyRegion(null, 34f, 138f, 66f, 186f),                 // gambe
        BodyRegion(null, 33f, 186f, 47f, 198f, true), BodyRegion(null, 53f, 186f, 67f, 198f, true), // piedi
    )

    val front = neutral + listOf(
        BodyRegion("shoulders", 20f, 29f, 36f, 48f, true), BodyRegion("shoulders", 64f, 29f, 80f, 48f, true),
        BodyRegion("chest", 36f, 32f, 49.5f, 52f), BodyRegion("chest", 50.5f, 32f, 64f, 52f),
        BodyRegion("abdominals", 40f, 54f, 60f, 86f),
        BodyRegion("biceps", 14f, 48f, 26f, 70f, true), BodyRegion("biceps", 74f, 48f, 86f, 70f, true),
        BodyRegion("forearms", 10f, 71f, 22f, 98f, true), BodyRegion("forearms", 78f, 71f, 90f, 98f, true),
        BodyRegion("quadriceps", 33f, 94f, 47f, 138f), BodyRegion("quadriceps", 53f, 94f, 67f, 138f),
        BodyRegion("adductors", 47.5f, 98f, 52.5f, 124f),
        BodyRegion("calves", 35f, 142f, 47f, 184f, true), BodyRegion("calves", 53f, 142f, 65f, 184f, true),
    )

    val back = neutral + listOf(
        BodyRegion("traps", 40f, 25f, 60f, 42f),
        BodyRegion("shoulders", 20f, 29f, 36f, 48f, true), BodyRegion("shoulders", 64f, 29f, 80f, 48f, true),
        BodyRegion("upper_back", 38f, 43f, 62f, 60f),
        BodyRegion("lats", 33f, 48f, 40f, 72f), BodyRegion("lats", 60f, 48f, 67f, 72f),
        BodyRegion("triceps", 14f, 48f, 26f, 70f, true), BodyRegion("triceps", 74f, 48f, 86f, 70f, true),
        BodyRegion("forearms", 10f, 71f, 22f, 98f, true), BodyRegion("forearms", 78f, 71f, 90f, 98f, true),
        BodyRegion("lower_back", 41f, 62f, 59f, 82f),
        BodyRegion("glutes", 34f, 84f, 66f, 104f, true),
        BodyRegion("abductors", 28f, 88f, 34f, 108f, true), BodyRegion("abductors", 66f, 88f, 72f, 108f, true),
        BodyRegion("hamstrings", 34f, 106f, 47f, 140f), BodyRegion("hamstrings", 53f, 106f, 66f, 140f),
        BodyRegion("calves", 35f, 142f, 47f, 184f, true), BodyRegion("calves", 53f, 142f, 65f, 184f, true),
    )

    /** Il muscolo sotto il dito (in coordinate 100 × 200), preferendo la zona più piccola. */
    fun hit(regions: List<BodyRegion>, x: Float, y: Float): String? =
        regions.filter { it.muscle != null && it.contains(x, y) }.minByOrNull { it.area }?.muscle
}

private fun stateColor(s: MuscleState?): Color {
    if (s == null || s.lastMs == null) return C.dim.copy(alpha = 0.28f)
    val f = s.fatigue.toFloat()
    return if (f < 0.5f) lerp(C.recovery, C.warn, f / 0.5f) else lerp(C.warn, C.bad, (f - 0.5f) / 0.5f)
}

@Composable
private fun BodyCanvas(back: Boolean, report: BodyReport, selected: String?, modifier: Modifier, onTap: ((String) -> Unit)? = null) {
    val regions = if (back) BodyShapes.back else BodyShapes.front
    val base = C.text.copy(alpha = 0.10f)
    val accent = C.accent
    val dim = C.dim
    val mod = if (onTap == null) modifier else modifier.pointerInput(back) {
        detectTapGestures { p ->
            BodyShapes.hit(regions, p.x / size.width * 100f, p.y / size.height * 200f)?.let(onTap)
        }
    }
    Canvas(mod.aspectRatio(0.5f)) {
        val k = size.width / 100f
        regions.forEach { rg ->
            val color = if (rg.muscle == null) base else stateColor(report.states[rg.muscle])
            val tl = Offset(rg.l * k, rg.t * k); val sz = Size((rg.r - rg.l) * k, (rg.b - rg.t) * k)
            val corner = CornerRadius(minOf(sz.width, sz.height) * 0.28f)
            if (rg.oval) drawOval(color, tl, sz) else drawRoundRect(color, tl, sz, corner)
            if (rg.muscle != null && rg.muscle == selected) {
                val st = Stroke(width = 2.5f * k / 2f)
                if (rg.oval) drawOval(accent, tl, sz, style = st) else drawRoundRect(accent, tl, sz, corner, style = st)
            }
        }
    }
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

/** Scheda "Corpo" nello Sport: sagoma colorata per recupero e consiglio su cosa allenare. */
@Composable
fun BodyCard(vm: MainViewModel, live: List<WorkoutItem>) {
    val data = vm.bodyData(live)
    var open by remember { mutableStateOf(false) }
    val r = data.first
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).clickable { open = true }.padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        BodyCanvas(false, r, null, Modifier.width(54.dp))
        BodyCanvas(true, r, null, Modifier.width(54.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Corpo", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(summaryLine(r), color = C.dim, fontSize = 13.sp)
            if (data.second.isNotEmpty()) Text("${data.second.size} allenament${if (data.second.size == 1) "o" else "i"}: dimmi quali muscoli hai affaticato", color = C.accent, fontSize = 12.sp)
            Text("Tocca per i dettagli", color = C.dim.copy(alpha = 0.8f), fontSize = 11.sp)
        }
    }
    if (open) BodySheet(vm, live) { open = false }
}

private fun names(l: List<MuscleState>) = l.joinToString(", ") { Hevy.muscleName(it.muscle) }

private fun summaryLine(r: BodyReport): String {
    val ready = r.ready.take(4); val rest = r.resting.take(3)
    return when {
        ready.isEmpty() && rest.isEmpty() -> "Ancora nessun dato sui muscoli: registra un allenamento e comparirà qui."
        else -> buildString {
            if (ready.isNotEmpty()) append("Da allenare: ${names(ready)}. ")
            if (rest.isNotEmpty()) append("In recupero: ${names(rest)}.")
        }.trim()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BodySheet(vm: MainViewModel, live: List<WorkoutItem>, onDismiss: () -> Unit) {
    val (report, pending) = vm.bodyData(live)
    var back by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<String?>(null) }
    DetailSheet(onDismiss) {
        SheetHeader("Corpo", "", C.strain, "recupero muscolare stimato")
        PillSelector(listOf("Davanti", "Dietro"), if (back) 1 else 0, { back = it == 1 }, Modifier.padding(vertical = 8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BodyCanvas(back, report, sel, Modifier.height(340.dp)) { sel = it }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Legend(C.recovery, "Riposato"); Legend(C.warn, "In recupero"); Legend(C.bad, "Affaticato"); Legend(C.dim.copy(alpha = 0.4f), "Nessun dato")
        }
        sel?.let { m ->
            val s = report.states[m]
            if (s != null) {
                SectionTitle(Hevy.muscleName(m))
                DataList {
                    DataRow("Stato", MuscleRecovery.statusText(s))
                    RowDivider()
                    DataRow("Ultimo lavoro", s.lastMs?.let { dayFmt.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) + (if (s.lastLabel.isNotBlank()) " · ${s.lastLabel}" else "") } ?: "--")
                    RowDivider()
                    DataRow("Serie negli ultimi 7 giorni", "${Hevy.fmtKg(Math.round(s.weeklySets * 2) / 2.0)} su ${MuscleRecovery.WEEKLY_GOAL.toInt()}")
                }
            }
        } ?: SheetNote("Tocca un muscolo per vedere quando l'hai allenato e quanto manca al recupero.")
        SectionTitle("Cosa allenare")
        Text(
            if (report.ready.isEmpty() && report.resting.isEmpty()) "Ancora nessun dato."
            else (if (report.ready.isNotEmpty()) "Pronti e sotto le ${MuscleRecovery.WEEKLY_GOAL.toInt()} serie settimanali: ${names(report.ready)}.\n" else "") +
                (if (report.resting.isNotEmpty()) "Ancora in recupero: " + report.resting.joinToString(", ") { Hevy.muscleName(it.muscle) + " (~${it.hoursLeft} h)" } + "." else ""),
            color = C.text, fontSize = 14.sp,
        )
        if (report.readiness != null) Text(
            "Recupero di oggi ${report.readiness}/100: " + when {
                report.readinessFactor > 1.0 -> "i tempi di recupero dei muscoli sono allungati di circa il 25 %."
                report.readinessFactor < 1.0 -> "i tempi di recupero sono accorciati di circa il 10 %."
                else -> "i tempi di recupero restano quelli normali."
            },
            color = C.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (pending.isNotEmpty()) {
            SectionTitle("Quali muscoli hai affaticato?")
            pending.forEach { w -> PendingQuestion(vm, w) }
        }
        SheetNote("Pesi: i muscoli vengono dalle serie di Hevy (principale per intero, secondari per metà). Gli altri sport usano regole (basket e corsa → gambe, nuoto → spalle e schiena…) o la tua risposta. Il recupero del Fitbit allunga o accorcia i tempi.")
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(c))
        Text(label, color = C.dim, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingQuestion(vm: MainViewModel, w: WorkoutItem) {
    var chosen by remember(w.id) { mutableStateOf(setOf<String>()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${w.title} · " + dayFmt.format(w.start.atZone(ZoneId.systemDefault())), color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MuscleRecovery.groups.keys.forEach { g ->
                val on = g in chosen
                Text(
                    g, color = if (on) C.onAccent else C.text, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) C.accent else C.dim.copy(alpha = 0.16f))
                        .clickable { chosen = if (g == "Nessuno") (if (on) emptySet() else setOf(g)) else if (on) chosen - g else (chosen - "Nessuno") + g }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        TextButton(onClick = { vm.setWorkoutMuscles(w.id, chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("Conferma", color = C.accent) }
    }
}

/** "Consiglio per oggi" nello Sport: stessa regola della notifica del mattino. */
@Composable
fun AdviceCard(vm: MainViewModel) {
    val a = vm.todayAdvice() ?: return
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Oggi", color = C.dim, fontSize = 12.sp)
        Text(a.title, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(a.text, color = C.dim, fontSize = 14.sp)
    }
}
