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
import app.pulse.data.DayMetrics
import app.pulse.data.DemoData
import app.pulse.data.Prefs
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Fotografa l'orario di sveglia: scheda Stanotte, riquadro di scelta, Impostazioni e Oggi la sera. */
class WakeShotsTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val dir: File by lazy {
        File(instr.targetContext.getExternalFilesDir(null), "shots").apply { deleteRecursively(); mkdirs() }
    }

    private fun shell(cmd: String): String {
        val out = instr.uiAutomation.executeShellCommand(cmd).use { fd -> String(java.io.FileInputStream(fd.fileDescriptor).readBytes()) }
        Thread.sleep(2500)
        return out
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
        val bmp = instr.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun click(text: String) {
        rule.onAllNodesWithText(text, substring = true).onFirst().performClick()
        settle()
    }

    private fun withApp(m: DayMetrics, theme: String, block: (((MainViewModel) -> Unit) -> Unit) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            settle()
            val onVm: ((MainViewModel) -> Unit) -> Unit = { f ->
                s.onActivity { f(ViewModelProvider(it)[MainViewModel::class.java]) }
                settle()
            }
            onVm { vm -> vm.changeTheme(theme); vm.previewMetrics(m) }
            if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) click("Ho capito")
            block(onVm)
        }
    }

    private fun salute(onVm: ((MainViewModel) -> Unit) -> Unit) {
        rule.onAllNodesWithText("Salute").onLast().performClick()
        settle()
        onVm { it.healthSection = 0 }
    }

    @Test
    fun wakeScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        val m = DemoData.metrics()
        val zone = ZoneId.systemDefault()
        // le 21 di oggi: la carta in Oggi compare solo la sera
        val evening = LocalDate.now().atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        try {
            // l'avviso "Pixel Launcher non risponde" dell'emulatore copriva i fogli
            shell("settings put global hide_error_dialogs 1")
            shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
            shell("settings put global auto_time 0")
            shell("cmd alarm set-time $evening")
            shell("wm size 1080x3200")
            withApp(m, "dark") { onVm ->
                shot("01_oggi_sera")
                salute(onVm)
                shot("02_stanotte")
                click("sveglia di ")
                screen("03_scelta")
                click("Salta ")
                shot("04_saltata")
                click("sveglia di ")
                screen("05_scelta_saltata")
                click("Programma i giorni")
                shot("06_impostazioni_sveglia")
                onVm { vm ->
                    val next = vm.nextWakeDate()
                    vm.changeWakeSchedule(
                        vm.wakeSchedule.withDays(listOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY), 9 * 60 + 30)
                            .withDays(listOf(java.time.DayOfWeek.FRIDAY), null).withOverride(next, 6 * 60 + 15),
                    )
                }
                shot("07_impostazioni_miste")
                onVm { it.settingsRequest = null }
            }
            withApp(m, "light") { onVm ->
                shot("08_oggi_chiaro")
                onVm { it.settingsRequest = "wake" }
                shot("09_impostazioni_chiaro")
            }
            shell("wm density 480")
            shell("settings put system font_scale 1.3")
            shell("wm size 1080x3600")
            withApp(m, "dark") { onVm ->
                shot("10_oggi_grande")
                onVm { it.settingsRequest = "wake" }
                shot("11_impostazioni_grande")
                onVm { it.settingsRequest = null }
            }
            withApp(m, "dark") { onVm ->
                salute(onVm)
                click("sveglia di ")
                screen("12_scelta_grande")
            }
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm density reset")
            shell("wm size reset")
            shell("settings put global auto_time 1")
        }
    }
}
