package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.data.ChatMessage
import app.pulse.data.CoachAction
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.NightPoint
import app.pulse.data.NightSeries
import app.pulse.data.NightSignal
import app.pulse.data.Prefs
import app.pulse.data.WorkoutItem
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

/** HRV della notte, grafico nel dettaglio allenamento e selettori d'orario. */
class TimeShotsTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val dir: File by lazy {
        File(instr.targetContext.getExternalFilesDir(null), "shots").apply { deleteRecursively(); mkdirs() }
    }

    private fun shell(cmd: String) {
        instr.uiAutomation.executeShellCommand(cmd).use { fd -> java.io.FileInputStream(fd.fileDescriptor).readBytes() }
        Thread.sleep(2500)
    }

    private fun settle() {
        Thread.sleep(1500)
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val bmp = rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun screen(name: String) {
        settle()
        val bmp = instr.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun dismissTip() {
        if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) {
            rule.onAllNodesWithText("Ho capito").onFirst().performClick()
            settle()
        }
    }

    private val anyTime = SemanticsMatcher("testo HH:MM") { n ->
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.matches(Regex("""\d\d:\d\d""")) }
    }

    private fun samples(w: WorkoutItem): List<Pair<Instant, Int>> {
        val len = java.time.Duration.between(w.start, w.end).seconds
        return (0..len step 20).map { t -> w.start.plusSeconds(t) to (112 + 28 * kotlin.math.sin(t / 190.0) + 12 * kotlin.math.sin(t / 47.0)).toInt() }
    }

    private fun withApp(m: DayMetrics, theme: String, tab: String, block: ((((MainViewModel) -> Unit) -> Unit)) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            settle()
            val onVm: ((MainViewModel) -> Unit) -> Unit = { f ->
                s.onActivity { f(ViewModelProvider(it)[MainViewModel::class.java]) }
                settle()
            }
            onVm { vm ->
                vm.changeTheme(theme)
                vm.previewMetrics(m)
                m.workouts.forEach { vm.previewWorkoutHr(it.id, samples(it)) }
                m.sleep?.let { sl ->
                    val len = java.time.Duration.between(sl.start, sl.end).seconds
                    val hr = (0..len step 300).map { t -> NightPoint(sl.start.plusSeconds(t), 58.0 - 8.0 * t / len + kotlin.math.sin(t / 900.0) * 4) }
                    vm.previewNight(sl.start, NightSeries(mapOf(NightSignal.HR to hr, NightSignal.HRV to listOf(NightPoint(sl.end, 101.0)))))
                }
            }
            dismissTip()
            if (tab != "Oggi") {
                rule.onAllNodesWithText(tab).onLast().performClick()
                settle()
            }
            block(onVm)
        }
    }

    private fun flows(m: DayMetrics, theme: String, prefix: String) {
        // Schermo alto: il grafico della notte sta in fondo alla pagina.
        shell("wm size 1080x4200")
        withApp(m, theme, "Salute") { onVm ->
            onVm { it.healthSection = 0 }
            rule.onAllNodesWithText("HRV").onFirst().performScrollTo().performClick()
            settle()
            shot("${prefix}1_hrv")
        }
        shell("wm size reset")
        withApp(m, theme, "Oggi") { _ ->
            rule.onAllNodesWithText(m.workouts.first().title).onFirst().performScrollTo().performClick()
            settle()
            dismissTip()
            screen("${prefix}2_dettaglio")
        }
        withApp(m, theme, "Salute") { onVm ->
            onVm { it.healthSection = 2 }
            rule.onAllNodesWithText("Nuova sessione").onFirst().performScrollTo().performClick()
            screen("${prefix}3_recupero")
            rule.onAllNodes(anyTime).onLast().performClick()
            screen("${prefix}4_selettore")
        }
        shell("wm size 1080x4200")
        withApp(m, theme, "Sport") { _ ->
            rule.onAllNodesWithText("Registra allenamento", substring = true).onFirst().performClick()
            screen("${prefix}5_registra")
        }
        shell("wm size reset")
        withApp(m, theme, "Coach") { onVm ->
            onVm { vm ->
                vm.chat.clear()
                vm.chat.add(ChatMessage("model", "Ecco le proposte.", actions = listOf(CoachAction("SVEGLIA", mapOf("quando" to "domani", "ora" to "06:30")))))
            }
            rule.onAllNodesWithContentDescription("Modifica").onFirst().performClick()
            screen("${prefix}6_card_coach")
        }
    }

    @Test
    fun timeScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        val m = DemoData.metrics()
        try {
            shell("settings put global hide_error_dialogs 1")
            flows(m, "dark", "a")
            shell("settings put system font_scale 1.3")
            flows(m, "light", "b")
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm size reset")
        }
    }
}
