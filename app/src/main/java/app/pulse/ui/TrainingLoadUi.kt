package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.LoadSummary
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

private fun ratioText(l: LoadSummary): String = l.ratio?.let {
    val pct = ((it - 1) * 100).toInt()
    (if (pct >= 0) "+$pct" else "$pct") + " % sulla media delle 3 settimane precedenti"
} ?: "Nessuna settimana precedente con cui confrontare"

/** Carico degli ultimi 7 giorni: somma degli sforzi, con confronto sulle 3 settimane prima. Tocca per il dettaglio. */
@Composable
fun LoadCard(vm: MainViewModel, compact: Boolean = false, modifier: Modifier = Modifier) {
    val l = vm.trainingLoad() ?: return
    if (l.weeks.all { it.sessions == 0 }) return
    var open by remember { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .pressScale { open = true }
            .glass(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Carico ultimi 7 giorni", color = C.dim, fontSize = 13.sp)
            Text("${l.current.sessions} sessioni · ${fmtMin(l.current.minutes)}", color = C.dim, fontSize = 13.sp)
        }
        val shownLoad = rememberSpringValue(l.current.load.toFloat(), "load-now")
        Text("%.0f".format(shownLoad), color = if (l.warning) C.warn else C.strain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(ratioText(l), color = C.dim, fontSize = 12.sp)
        if (l.warning) {
            Text(
                "Stai aumentando il carico più in fretta del consueto: occhio al recupero.",
                color = C.warn, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (!compact) {
            Spacer(Modifier.height(8.dp))
            BarChart(
                l.weeks.map { ChartPoint(it.end, it.load) },
                if (l.warning) C.warn else C.strain, "load-card", chartHeight = 90.dp,
            )
        }
    }
    if (open) LoadSheet(vm, l) { open = false }
}

@Composable
internal fun LoadSheet(vm: MainViewModel, l: LoadSummary, onDismiss: () -> Unit) {
    DetailSheet(onDismiss) {
        SheetHeader(
            "Carico di allenamento", "%.0f".format(l.current.load), if (l.warning) C.warn else C.strain,
            "somma degli sforzi · ultimi 7 giorni",
        )
        Spacer(Modifier.height(12.dp))
        BarChart(l.weeks.map { ChartPoint(it.end, it.load) }, if (l.warning) C.warn else C.strain, "load-sheet", chartHeight = 140.dp)
        var explore by remember { mutableStateOf(false) }
        androidx.compose.material3.TextButton(onClick = { explore = true }) { Text("Tutto lo storico ⤢", color = C.accent, fontSize = 13.sp) }
        if (explore) {
            val full = remember(vm.history, vm.showRawHistory) { trendSeries(vm.personalHistory(), TrendMetric.STRAIN, 36500.coerceAtMost(java.time.temporal.ChronoUnit.DAYS.between(vm.oldestDataDate() ?: java.time.LocalDate.now().minusDays(6), java.time.LocalDate.now()).toInt() + 1)).map { it.date to it.value } }
            HistoryExplorer("Sforzo", C.strain, full, TrendMetric.STRAIN.fmt, sum = true, initialScale = 1, onDismiss = { explore = false })
        }
        Spacer(Modifier.height(16.dp))
        DataList {
            l.weeks.reversed().forEachIndexed { i, w ->
                if (i > 0) RowDivider()
                DataRow(
                    "${dayFmt.format(w.start)} – ${dayFmt.format(w.end)}",
                    "%.0f".format(w.load),
                    "${w.sessions} sessioni · ${fmtMin(w.minutes)}",
                )
            }
        }
        SheetNote(
            ratioText(l) + ". " +
                if (vm.prefs.loadWarnPct == 0) "L'avviso di aumento rapido è disattivato."
                else "Ti avviso se sale oltre il ${vm.prefs.loadWarnPct} % sulla media: aumenti rapidi del carico sono il momento in cui il corpo fatica di più a recuperare. Puoi cambiare la soglia in Impostazioni o chiedendolo al Coach."
        )
    }
}
