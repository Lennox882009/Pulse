package app.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayTitleFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

/** Etichetta del giorno: Oggi, Ieri oppure la data. */
fun dayLabel(date: LocalDate?, today: LocalDate): String = when (date) {
    null -> "Oggi"
    today -> "Oggi"
    today.minusDays(1) -> "Ieri"
    else -> date.format(dayTitleFmt)
}

/** Intestazione con frecce e selettore di data. Il giorno corrente si aggiorna a ogni sincronizzazione. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayHeader(vm: MainViewModel, inbox: Boolean = false) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val shown = vm.selectedDate ?: today
    var picking by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        // Con l'icona, stesso margine sui due lati: la data resta al centro.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (inbox) 48.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { vm.selectDate(shown.minusDays(1)) }) { Text("‹", color = C.text, fontSize = 22.sp) }
            TextButton(onClick = { picking = true }) {
                Text(dayLabel(vm.selectedDate, today), color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                onClick = { vm.selectDate(shown.plusDays(1).takeIf { it.isBefore(today) }) },
                enabled = vm.selectedDate != null,
            ) { Text("›", color = if (vm.selectedDate != null) C.text else C.dim.copy(alpha = 0.3f), fontSize = 22.sp) }
        }
        if (inbox) FeedbackInboxButton(vm, Modifier.align(Alignment.CenterEnd))
    }

    if (picking) {
        val todayUtcMs = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = shown.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayUtcMs
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        vm.selectDate(if (d.isBefore(today)) d else null)
                    }
                    picking = false
                }) { Text("Vai") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Annulla") } },
        ) { DatePicker(state = state) }
    }
}
