package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

@Composable
fun SleepScreen(vm: MainViewModel, onRequest: () -> Unit) {
    HealthGate(vm, onRequest, dayNav = true) { m ->
        // legge settingsRev per ricomporre se cambia l'obiettivo
        @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
        val sl = m.sleep
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sl == null) {
                PCard {
                    Text("Nessun dato di sonno per stanotte", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Sincronizza il tuo dispositivo con Health Connect e riapri l'app.",
                        color = C.dim,
                        fontSize = 13.sp,
                    )
                }
            } else {
                PCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(progress = sl.score / 100f, color = C.sleep, diameter = 110.dp, stroke = 11.dp) {
                            Text("${sl.score}", color = C.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.padding(start = 20.dp)) {
                            Text("Punteggio sonno", color = C.dim, fontSize = 13.sp)
                            Text(fmtMin(sl.asleepMin), color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            val eff = if (sl.inBedMin > 0) sl.asleepMin * 100 / sl.inBedMin else 0
                            Text("Efficienza $eff%", color = C.dim, fontSize = 13.sp)
                            Text(
                                "Obiettivo ${"%.1f".format(vm.prefs.sleepTargetH)} h",
                                color = C.dim,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                if (sl.hasStages && sl.stages.isNotEmpty()) {
                    PCard {
                        Text("Ipnogramma", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Hypnogram(sl.stages, sl.start, sl.end)
                    }
                } else if (!sl.hasStages) {
                    PCard {
                        Text("Il dispositivo non ha fornito le fasi del sonno: vedi solo la durata complessiva.", color = C.dim, fontSize = 13.sp)
                    }
                }
                if (sl.hasStages) {
                    PCard {
                        Text("Fasi del sonno", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        val stages = listOf(
                            Triple("Profondo", sl.deepMin, C.deep),
                            Triple("REM", sl.remMin, C.rem),
                            Triple("Leggero", sl.lightMin, C.light),
                            Triple("Sveglio", sl.awakeMin, C.awake),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        ) {
                            stages.filter { it.second > 0 }.forEach { (_, min, color) ->
                                Box(
                                    Modifier
                                        .weight(min.toFloat())
                                        .height(16.dp)
                                        .background(color),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        stages.forEach { (name, min, color) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                                Text(name, color = C.text, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
                                Text(fmtMin(min), color = C.dim, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            PCard {
                Text("Ultimi 14 giorni", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                val target = (vm.prefs.sleepTargetH * 60).toInt()
                val top = max(target, m.sleepHistory.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    m.sleepHistory.forEach { (date, min) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            if (min > 0) {
                                Text(
                                    "%.1f".format(min / 60f),
                                    color = C.dim,
                                    fontSize = 10.sp,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            val h = (96f * min / top).coerceAtLeast(if (min > 0) 4f else 2f)
                            Box(
                                Modifier
                                    .size(width = 18.dp, height = h.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (min >= target) C.sleep else C.sleep.copy(alpha = 0.45f)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ITALIAN),
                                color = C.dim,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
