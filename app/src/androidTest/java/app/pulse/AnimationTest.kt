package app.pulse

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.ui.AppliedCheck
import app.pulse.ui.C
import app.pulse.ui.PulseTheme
import app.pulse.ui.TypingDots
import app.pulse.ui.popOn
import app.pulse.ui.rememberSpringValue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Fotogrammi a metà animazione: puntini, spunta, pop e numero che sale. Servono le animazioni di sistema attive. */
class AnimationTest {
    @get:Rule
    val rule = createComposeRule()

    private val dir: File by lazy {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        File(ctx.getExternalFilesDir(null), "anim").apply { deleteRecursively(); mkdirs() }
    }

    private fun frame(name: String) {
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    @Test
    fun frames() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PulseTheme {
                var water by remember { mutableIntStateOf(500) }
                Column(
                    Modifier.fillMaxWidth().background(C.bg).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Row { TypingDots(C.dim) }
                    Row { AppliedCheck(C.recovery, animate = true); Text("  Registrato", color = C.recovery) }
                    val shown = rememberSpringValue(water.toFloat(), "anim-water")
                    Text("${shown.toInt()} ml", color = C.text, fontSize = 32.sp, modifier = Modifier.popOn(water))
                    Button(onClick = { water += 250 }) { Text("+250 ml") }
                }
            }
        }
        for (ms in listOf(0L, 60L, 120L, 200L, 400L)) {
            rule.mainClock.advanceTimeBy(if (ms == 0L) 16 else 60)
            frame("a_%03d".format(ms))
        }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("+250 ml").performClick()
        for (ms in listOf(0L, 50L, 100L, 200L, 600L, 1500L)) {
            rule.mainClock.advanceTimeBy(if (ms == 0L) 16 else 50)
            frame("b_%04d".format(ms))
        }
    }
}
