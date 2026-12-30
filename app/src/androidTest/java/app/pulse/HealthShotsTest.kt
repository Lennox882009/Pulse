package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.data.BodySide
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.IssueType
import app.pulse.data.NightPoint
import app.pulse.data.NightSeries
import app.pulse.data.NightSignal
import app.pulse.data.Prefs
import app.pulse.data.SleepStageItem
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Fotografa le tre schede di Salute, vuote e piene. */
class HealthShotsTest {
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

    /** Lo schermo intero com'è: serve per i fogli, che stanno in una finestra a parte. */
    private fun screen(name: String) {
        val bmp = instr.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun withApp(m: DayMetrics, theme: String, block: (ActivityScenario<MainActivity>, (((MainViewModel) -> Unit) -> Unit)) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            settle()
            val onVm: ((MainViewModel) -> Unit) -> Unit = { f ->
                s.onActivity { f(ViewModelProvider(it)[MainViewModel::class.java]) }
                settle()
            }
            onVm { vm ->
                vm.changeTheme(theme)
                vm.previewMetrics(m)
                vm.googleScoreField = true
                val sl = m.sleep
                if (sl != null) {
                    val len = java.time.Duration.between(sl.start, sl.end).seconds
                    val hr = (0..len step 300).map { t -> NightPoint(sl.start.plusSeconds(t), 58.0 - 8.0 * t / len + kotlin.math.sin(t / 900.0) * 4) }
                    vm.previewNight(sl.start, NightSeries(mapOf(NightSignal.HR to hr)))
                }
            }
            rule.onAllNodesWithText("Salute").onLast().performClick()
            settle()
            block(s, onVm)
        }
    }

    private fun three(prefix: String, m: DayMetrics, theme: String = "dark") = withApp(m, theme) { _, onVm ->
        listOf("sonno", "malanni", "recupero").forEachIndexed { i, name ->
            onVm { it.healthSection = i }
            settle()
            shot("${prefix}_$name")
        }
    }

    @Test
    fun healthScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true

        val base = DemoData.metrics()
        val sl = base.sleep!!
        // fasi finte nell'ordine di una notte normale: (minuti, tipo di Health Connect)
        val pattern = listOf(8 to 1, 30 to 4, 45 to 5, 20 to 4, 25 to 6, 40 to 4, 35 to 5, 6 to 1, 30 to 4, 35 to 6, 50 to 4, 20 to 5, 60 to 4, 12 to 1, 40 to 6, 24 to 4)
        var at = sl.start
        val stages = pattern.map { (min, type) ->
            val item = SleepStageItem("demo", at, at.plusSeconds(min * 60L), type)
            at = item.end
            item
        }
        val full = base.copy(sleep = sl.copy(stages = stages), sleepHrDip = 14.0)
        val empty = base.copy(sleep = null, recovery = null, standardRecovery = null, workouts = emptyList(), sleepHistory = emptyList())

        try {
            shell("wm size 1080x6200")
            three("01_vuoto", empty)

            val today = LocalDate.now()
            withApp(full, "dark") { _, onVm ->
                onVm { vm ->
                    vm.addIssue(IssueType.INJURY, "Ginocchio destro", listOf("quadriceps"), BodySide.RIGHT, 2, today.minusDays(3), 10, "")
                    vm.addIssue(IssueType.ILLNESS, "Influenza con un nome piuttosto lungo per la prova", emptyList(), BodySide.BOTH, 4, today.minusDays(20), 7, "")
                    vm.addIssue(IssueType.INJURY, "Spalla sinistra", listOf("shoulders"), BodySide.LEFT, 3, today.minusDays(40), 14, "")
                }
                onVm { vm ->
                    val knee = vm.healthIssues.first { it.title.startsWith("Ginocchio") }
                    vm.logPain(knee.id, 4, "", today.minusDays(3))
                    vm.logPain(knee.id, 4, "", today.minusDays(2))
                    vm.logPain(knee.id, 3, "", today.minusDays(1))
                    vm.logPain(knee.id, 2, "scale", today)
                    vm.closeIssue(vm.healthIssues.first { it.title.startsWith("Spalla") }.id, today.minusDays(26))
                    fun at(back: Long, h: Int, m: Int) = today.minusDays(back).atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    vm.addRecovery("Yoga / Mobilità", at(4, 18, 20), 10, emptyList(), "")
                    vm.addRecovery("Stretching", at(6, 21, 5), 20, listOf("quadriceps", "hamstrings"), "")
                    vm.addRecovery("Foam roller / Massaggio", at(1, 7, 40), 65, emptyList(), "")
                    vm.addRecovery("Stretching", at(12, 7, 40), 15, emptyList(), "")
                    vm.toggleRecoveryFavourite("Stretching")
                }
            }

            three("02_pieno", full)

            // Sonno è lungo: schermo più alto per vedere anche la settimana e il confronto con Google.
            shell("wm density 320")
            shell("wm size 1080x7200")
            withApp(full, "dark") { _, onVm -> onVm { it.healthSection = 0 }; shot("02_pieno_sonno_intero") }
            shell("wm density reset")
            shell("wm size 1080x6200")

            withApp(full, "dark") { _, onVm ->
                onVm { it.healthSection = 1 }
                rule.onAllNodesWithText("Segna il dolore").onFirst().performClick()
                settle()
                if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) {
                    rule.onAllNodesWithText("Ho capito").onFirst().performClick()
                    settle()
                }
                screen("03_foglio_dolore")
            }

            three("04_chiaro", full, "light")

            shell("wm density 480")
            shell("settings put system font_scale 1.3")
            shell("wm size 1080x8000")
            three("05_stretto", full)
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm density reset")
            shell("wm size reset")
        }
    }
}
