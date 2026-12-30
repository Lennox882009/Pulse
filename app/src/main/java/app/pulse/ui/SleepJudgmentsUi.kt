package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.data.SleepJudgment
import app.pulse.data.SleepJudgments
import app.pulse.data.SleepLevel
import app.pulse.data.SleepSummary

internal fun levelColor(l: SleepLevel?): Color = when (l) {
    SleepLevel.EXCELLENT, SleepLevel.GOOD -> C.recovery
    SleepLevel.FAIR -> if (C.isLight) Color(0xFF8A6100) else Color(0xFFE5B83B)
    SleepLevel.POOR -> C.warn
    SleepLevel.BAD -> C.bad
    null -> C.dim
}

/** Sei giudizi sulla notte, ognuno con parola, valore misurato e barra. Non cambiano punteggio né Recupero. */
@Composable
fun SleepJudgmentsSection(sleep: SleepSummary, targetMin: Int, dipPct: Double?) {
    val list = SleepJudgments.of(sleep, targetMin, dipPct)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopicHeader("Come hai dormito", C.sleep)
        list.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { j -> JudgmentCell(j, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Text(
            "Valori e soglie sono indicativi: le fasi misurate da un braccialetto sono meno precise di un esame del sonno, e non cambiano il punteggio.",
            color = C.dim, fontSize = 11.sp, lineHeight = 15.sp,
        )
    }
}

@Composable
private fun JudgmentCell(j: SleepJudgment, modifier: Modifier) {
    val color = levelColor(j.level)
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(topicFill(C.sleep)).padding(14.dp)) {
        Text(j.level?.word ?: "Nessun dato", color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(j.aspect.label, color = C.text, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        Text(j.detail, color = C.dim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.dim.copy(alpha = 0.18f)),
        ) {
            if (j.level != null) Box(Modifier.fillMaxWidth(j.level.fill).height(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}
