package app.pulse.ui

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pulse.data.QuietHours
import java.time.LocalTime

/** Selettore d'orario di sistema, a 24 ore; [initial] e il risultato sono minuti dalla mezzanotte. */
internal fun pickTime(context: Context, initial: Int, onPick: (Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> onPick(h * 60 + m) }, initial / 60, initial % 60, true).show()
}

/** Un orario "HH:MM" che si sceglie dal selettore, senza scriverlo. Vuoto o non valido: invita a sceglierlo. */
@Composable
internal fun TimeButton(value: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val minute = QuietHours.parse(value)
    OutlinedButton(
        onClick = {
            val now = LocalTime.now()
            pickTime(context, minute ?: (now.hour * 60 + now.minute)) { onPick(QuietHours.format(it)) }
        },
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(minute?.let { QuietHours.format(it) } ?: "Scegli l'ora", color = C.text)
    }
}
