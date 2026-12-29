package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.Prefs
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Fotografa Oggi dall'alto in basso in più situazioni. */
class TodayShotsTest {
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

    private fun scroll(px: Float) {
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))[0]
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        settle()
    }

    private fun show(scenario: ActivityScenario<MainActivity>, name: String, m: DayMetrics, pages: Int = 4) {
        settle()
        scenario.onActivity { ViewModelProvider(it)[MainViewModel::class.java].previewMetrics(m) }
        settle()
        scroll(-100000f)
        var height = 0
        scenario.onActivity { height = it.window.decorView.height }
        for (i in 1..pages) {
            shot("${name}_$i")
            scroll(height * 0.6f)
        }
    }

    @Test
    fun todayScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true

        val base = DemoData.metrics().copy(respiratoryRate = 16.8, spo2 = 97.0, skinTempDelta = 0.2)
        val walk = base.workouts.first()
        val trained = base.copy(
            workouts = listOf(
                walk.copy(id = "a", title = "Full body con molti esercizi diversi e finale di cardio", start = walk.start.minusSeconds(3600), end = walk.end.minusSeconds(3600)),
                walk,
            ),
        )
        val rest = base.copy(workouts = emptyList(), strain = 1.2)
        val empty = base.copy(sleep = null, recovery = null, standardRecovery = null, hrv = null, rhr = null, respiratoryRate = null, spo2 = null, skinTempDelta = null, workouts = emptyList(), strain = 0.0, steps = 0, activeKcal = 0)

        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { ViewModelProvider(it)[MainViewModel::class.java].changeTheme("dark") }
            show(s, "01_allenato", trained)
            show(s, "02_riposo", rest, pages = 3)
            show(s, "03_senza_dati", empty, pages = 3)
            s.onActivity { ViewModelProvider(it)[MainViewModel::class.java].changeTheme("light") }
            show(s, "04_chiaro", trained)
            s.onActivity { ViewModelProvider(it)[MainViewModel::class.java].changeTheme("dark") }
            try {
                shell("wm density 480")
                shell("settings put system font_scale 1.3")
                show(s, "05_stretto_testo_grande", trained, pages = 6)
            } finally {
                shell("settings put system font_scale 1.0")
                shell("wm density reset")
            }
        }
    }
}
