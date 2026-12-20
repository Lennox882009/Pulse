package app.pulse

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Da Oggi a Coach con un tocco: a metà strada non deve comparire nessuna schermata intermedia (Salute, Sport, Cibo). Serve animazioni di sistema attive. */
class TabJumpTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun click(text: String) {
        runCatching { rule.onNodeWithText(text).performScrollTo() }
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    private fun settle() { Thread.sleep(1200); rule.waitForIdle() }

    private fun setField(label: String, value: String) {
        val node = rule.onNode(hasSetTextAction() and hasText(label))
        runCatching { node.performScrollTo() }
        node.performTextInput(value)
        rule.waitForIdle()
    }

    @Test
    fun jump() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(ctx.getExternalFilesDir(null), "anim").apply { mkdirs() }
        settle()
        repeat(3) { click("Avanti") }
        click("Avanti"); settle()
        setField("Altezza (cm)", "178"); setField("Peso attuale (kg)", "76"); settle()
        repeat(5) { click("Avanti"); settle() }
        click("Conferma e inizia"); settle()
        click("Prova con dati demo"); settle()
        rule.mainClock.autoAdvance = false
        try {
            rule.onNodeWithContentDescription("Coach").performClick()
            var t = 0L
            for (step in listOf(30L, 40L, 40L, 60L, 80L, 100L, 150L, 250L)) {
                rule.mainClock.advanceTimeBy(step)
                t += step
                val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
                File(dir, "jump_%04d.png".format(t)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 85, it) }
            }
        } finally {
            rule.mainClock.autoAdvance = true
        }
    }
}
