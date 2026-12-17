package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
    SleepLevel.FAIR -> Color(0xFFE5B83B)
    SleepLevel.POOR -> C.warn
    SleepLevel.BAD -> C.bad
    null -> C.dim
}

/** Sei giudizi sulla notte, ognuno con parola, valore misurato e barra. Non cambiano punteggio né Recupero. */
@Composable
fun SleepJudgmentsCard(sleep: SleepSummary, targetMin: Int, dipPct: Double?) {
    val list = SleepJudgments.of(sleep, targetMin, dipPct)
    PCard(Modifier) {
        Text("Come hai dormito", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        list.chunked(2).forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(C.line))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { j -> JudgmentCell(j, Modifier.weight(1f)) }
            }
        }
        Text(
            "Valori e soglie sono indicativi: le fasi misurate da un braccialetto sono meno precise di un esame del sonno, e non cambiano il punteggio.",
            color = C.dim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun JudgmentCell(j: SleepJudgment, modifier: Modifier) {
    val color = levelColor(j.level)
    Column(modifier) {
        Text(j.level?.word ?: "Nessun dato", color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(j.aspect.label, color = C.text, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        Text(j.detail, color = C.dim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 1.dp))
        Box(
            Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.dim.copy(alpha = 0.18f)),
        ) {
            if (j.level != null) Box(Modifier.fillMaxWidth(j.level.fill).height(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}
