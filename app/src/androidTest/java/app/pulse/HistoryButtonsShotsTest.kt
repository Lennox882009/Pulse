package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.pulse.data.DemoData
import app.pulse.data.Prefs
import app.pulse.data.WorkoutItem
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** I tasti «Tutto lo storico» dello sforzo aprono il nuovo Storico. */
class HistoryButtonsShotsTest {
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

    private fun screen(name: String) {
        settle()
        val bmp = instr.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun tap(text: String, last: Boolean = false, scroll: Boolean = false) {
        val nodes = rule.onAllNodesWithText(text)
        val node = if (last) nodes.onLast() else nodes.onFirst()
        if (scroll) node.performScrollTo()
        node.performClick()
        settle()
    }

    private fun items(): List<WorkoutItem> = (0..8).map { i ->
        val start = LocalDate.now().minusDays(i * 3L).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
        WorkoutItem("Seduta ${i + 1}", start, start.plusSeconds(3600), 110, 150, 8.0 + i % 3, 300, id = "t$i", type = ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING)
    }

    @Test
    fun effortHistoryButtons() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        try {
            shell("settings put global hide_error_dialogs 1")
            shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
            ActivityScenario.launch(MainActivity::class.java).use { s ->
                settle()
                s.onActivity {
                    val vm = ViewModelProvider(it)[MainViewModel::class.java]
                    vm.changeTheme("dark")
                    vm.previewMetrics(DemoData.metrics().copy(workouts = items()))
                    vm.previewArchive(items(), emptyList(), emptyMap())
                }
                settle()
                if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) tap("Ho capito")
                // Foglio del carico, dallo Sport
                tap("Sport", last = true)
                shell("wm size 1080x4200")
                // Dall'Apri accanto a «Carico ultimi 7 giorni» (il secondo della pagina)
                rule.onAllNodesWithText("Apri")[1].performClick()
                settle()
                screen("01_carico")
                tap("Tutto lo storico ⤢", last = true)
                screen("02_storico_da_carico")
                shell("input keyevent 4")
                screen("03_dopo_indietro")
                shell("input keyevent 4")
                // Pagina dello sforzo, da Oggi
                tap("Oggi", last = true)
                tap("Sforzo")
                screen("04_pagina_sforzo")
                tap("Tutto lo storico ⤢", last = true)
                screen("05_storico_da_sforzo")
            }
        } finally {
            shell("wm size reset")
        }
    }
}
