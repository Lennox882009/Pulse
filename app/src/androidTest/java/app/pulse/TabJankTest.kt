package app.pulse

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Misura la durata dei fotogrammi mentre si passa da una schermata all'altra: serve a trovare quale schermata fa scattare lo scorrimento. */
class TabJankTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun click(text: String) {
        runCatching { rule.onAllNodesWithText(text)[0].performScrollTo() }
        rule.onAllNodesWithText(text)[0].performClick()
        rule.waitForIdle()
    }

    private fun settle() { Thread.sleep(1200); rule.waitForIdle() }

    private fun setField(label: String, value: String) {
        val node = rule.onNode(hasSetTextAction() and hasText(label))
        runCatching { node.performScrollTo() }
        node.performTextInput(value)
        rule.waitForIdle()
    }

    private fun shell(cmd: String): String {
        val inst = InstrumentationRegistry.getInstrumentation()
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(cmd)).use { it.readBytes().decodeToString() }
    }

    /** Durate (ms) dei fotogrammi disegnati dopo il reset, dal più lento. */
    private fun frames(): List<Double> {
        val out = shell("dumpsys gfxinfo app.pulse framestats")
        val lines = out.lines()
        val h = lines.indexOfFirst { it.startsWith("Flags,") }
        if (h < 0) return emptyList()
        val cols = lines[h].split(",")
        val a = cols.indexOf("IntendedVsync")
        val b = cols.indexOf("FrameCompleted")
        return lines.drop(h + 1).takeWhile { it.isNotBlank() && it[0].isDigit() }
            .mapNotNull { l -> l.split(",").let { p -> p.getOrNull(b)?.toLongOrNull()?.let { e -> p.getOrNull(a)?.toLongOrNull()?.let { s -> (e - s) / 1e6 } } } }
            .filter { it > 0 && it < 5000 }
    }

    @Test
    fun measure() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(ctx.getExternalFilesDir(null), "anim").apply { mkdirs() }
        val report = StringBuilder()
        settle()
        repeat(3) { click("Avanti") }
        click("Avanti"); settle()
        setField("Altezza (cm)", "178"); setField("Peso attuale (kg)", "76"); settle()
        repeat(5) { click("Avanti"); settle() }
        click("Conferma e inizia"); settle()
        click("Prova con dati demo"); settle()
        val moves = listOf("Coach" to "Oggi", "Cibo" to "Oggi", "Sport" to "Oggi", "Coach" to "Oggi")
        for ((to, back) in moves) {
            shell("dumpsys gfxinfo app.pulse reset")
            rule.onNodeWithContentDescription(to).performClick()
            Thread.sleep(1500); rule.waitForIdle()
            val f = frames()
            val top = f.sortedDescending().take(6).joinToString(" ") { "%.0f".format(it) }
            report.appendLine("Oggi -> $to: frame=${f.size} lenti(ms)=$top")
            rule.onNodeWithContentDescription(back).performClick()
            Thread.sleep(1500); rule.waitForIdle()
        }
        File(dir, "jank.txt").writeText(report.toString())
    }
}
