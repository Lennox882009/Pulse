package app.pulse

import android.content.Context
import android.graphics.Bitmap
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
import app.pulse.data.DayMetrics
import app.pulse.data.HealthHistoryStore
import app.pulse.data.Prefs
import app.pulse.data.SleepSummary
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Lo Storico del sonno: settimana, mese, anno, apertura di una notte e tema chiaro con caratteri grandi. */
class SleepHistoryShotsTest {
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

    private fun previousPeriod() {
        rule.onAllNodesWithContentDescription("Periodo precedente").onLast().performClick()
        settle()
    }

    /** Un anno e mezzo di notti finte, salvate come quelle vere. */
    private fun seed(context: Context) = runBlocking {
        val store = HealthHistoryStore(context)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        for (back in 420L downTo 0L) {
            if (back % 47 == 13L) continue
            val d = today.minusDays(back)
            val wave = ((back * 37) % 101).toInt()
            val minutes = 360 + wave * 3 / 2 + if (back < 40) 15 else 0
            val score = if (back % 29 == 5L) 0 else 52 + (wave * 45 / 100) + if (back % 5 == 0L) 8 else 0
            val end = d.atTime(7, 0).plusMinutes((wave % 70).toLong()).atZone(zone).toInstant()
            val sleep = SleepSummary(
                start = end.minusSeconds((minutes + 25) * 60L), end = end, asleepMin = minutes, inBedMin = minutes + 25,
                deepMin = minutes / 6, remMin = minutes / 5, lightMin = minutes - minutes / 6 - minutes / 5, awakeMin = 25,
                hasStages = false, score = score,
            )
            store.saveSnapshot(
                d,
                DayMetrics(
                    sleep = sleep, sleepHistory = emptyList(), hrv = 60.0, hrvBase = 58.0, rhr = 55.0, rhrBase = 56.0,
                    steps = 6000, activeKcal = 300, strain = 8.0, recovery = 70, workouts = emptyList(),
                    napMin = if (back % 11 == 3L) 35 else 0,
                ),
                pruneWorkouts = false,
            )
        }
    }

    @Test
    fun sleepHistory() {
        val context = instr.targetContext as Context
        val prefs = Prefs(context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        seed(context)
        try {
            shell("settings put global hide_error_dialogs 1")
            shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
            ActivityScenario.launch(MainActivity::class.java).use { s ->
                settle()
                s.onActivity {
                    val vm = ViewModelProvider(it)[MainViewModel::class.java]
                    vm.changeTheme("dark")
                    vm.previewReady()
                }
                settle()
                if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) tap("Ho capito")
                tap("Salute", last = true)
                shell("wm size 1080x5200")
                screen("01_salute_sonno")
                tap("Tutto lo storico ⤢", last = true, scroll = true)
                screen("02_mese_in_corso")
                previousPeriod()
                screen("03_mese_scorso")
                rule.onAllNodesWithContentDescription("9: ", substring = true).onLast().performClick()
                screen("04_mese_notte_scelta")
                tap("Punteggio", last = true)
                screen("05_mese_punteggio")
                tap("Ore dormite", last = true)
                tap("Settimana", last = true)
                screen("06_settimana")
                tap("Anno", last = true)
                screen("07_anno_in_corso")
                previousPeriod()
                screen("08_anno_scorso")
                tap("Mese", last = true)
                tap("Apri la notte")
                screen("09_notte_aperta")
                // Dalla pagina del punteggio del sonno
                s.onActivity { ViewModelProvider(it)[MainViewModel::class.java].selectDate(null) }
                settle()
                tap("punteggio", scroll = true)
                screen("10_pagina_punteggio")
                tap("Tutto lo storico ⤢", last = true)
                screen("11_storico_da_punteggio")
                shell("input keyevent 4")
                screen("12_dopo_indietro")
                // Richiesta del Coach, tema chiaro e caratteri grandi
                shell("settings put system font_scale 1.3")
                s.onActivity {
                    val vm = ViewModelProvider(it)[MainViewModel::class.java]
                    vm.changeTheme("light")
                }
                settle()
                s.onActivity {
                    val vm = ViewModelProvider(it)[MainViewModel::class.java]
                    vm.sleepHistoryRequest = app.pulse.data.SleepHistory.request("mese", LocalDate.now().minusMonths(1).toString(), LocalDate.now())
                }
                settle()
                screen("13_chiaro_mese")
                tap("Settimana", last = true)
                screen("14_chiaro_settimana")
                tap("Anno", last = true)
                previousPeriod()
                screen("15_chiaro_anno")
            }
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm size reset")
        }
    }
}
