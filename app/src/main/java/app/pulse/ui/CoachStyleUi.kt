package app.pulse.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import app.pulse.MainViewModel
import app.pulse.data.CoachStyle

/** Barra continua della durezza del Coach, con cinque tappe con nome. Si salva appena la lasci. */
@Composable
internal fun IntensityControl(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var value by remember(vm.prefs.coachIntensity) { mutableFloatStateOf(vm.prefs.coachIntensity.toFloat()) }
    val shown = value.toInt()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(CoachStyle.name(shown), color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(CoachStyle.description(shown), color = C.dim, fontSize = 13.sp, modifier = Modifier.heightIn(min = 54.dp))
        Slider(
            value = value, onValueChange = { value = it }, valueRange = 0f..100f,
            onValueChangeFinished = { vm.setCoachIntensity(value.toInt()) },
            colors = SliderDefaults.colors(thumbColor = C.accent, activeTrackColor = C.accent, inactiveTrackColor = C.dim.copy(alpha = 0.25f)),
        )
        Row(Modifier.fillMaxWidth()) {
            val current = CoachStyle.name(shown)
            CoachStyle.stops.forEach { (at, name) ->
                Text(
                    name, color = if (name == current) C.accent else C.dim, fontSize = 11.sp,
                    fontWeight = if (name == current) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f).clickable { value = at.toFloat(); vm.setCoachIntensity(at) }.padding(vertical = 6.dp),
                )
            }
        }
    }
}
