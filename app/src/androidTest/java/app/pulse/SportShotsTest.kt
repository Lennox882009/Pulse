package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.health.connect.client.records.ExerciseSessionRecord
import app.pulse.data.ChatMessage
import app.pulse.data.CoachAction
import app.pulse.data.DemoData
import app.pulse.data.HevyExercise
import app.pulse.data.HevySet
import app.pulse.data.HevyTemplate
import app.pulse.data.HevyWorkout
import app.pulse.data.Prefs
import app.pulse.data.WorkoutHistory
import app.pulse.data.WorkoutItem
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Sport ridisegnato e nuovo Storico. */
class SportShotsTest {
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

    private fun dismissTip() {
        if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) tap("Ho capito")
    }

    private val zone = ZoneId.systemDefault()

    private fun item(date: LocalDate, hour: Int, minutes: Long, title: String, strain: Double, gym: Boolean): WorkoutItem {
        val start = date.atTime(hour, if (gym) 52 else 0).atZone(zone).toInstant()
        return WorkoutItem(
            title, start, start.plusSeconds(minutes * 60), 92, 132, strain, 260 + (strain * 20).toInt(),
            id = if (gym) "hevy-$date-$hour" else "hc-$date-$hour",
            type = if (gym) ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING else ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL,
        )
    }

    private val gymTitles = listOf("Gambe e plyos", "Petto, bicipiti e plyos", "Dorso e spalle")

    private fun workouts(): List<WorkoutItem> {
        val today = LocalDate.now()
        val out = ArrayList<WorkoutItem>()
        for (back in 1L..430L) {
            val d = today.minusDays(back)
            val dow = d.dayOfWeek.value
            if (dow == 1 || dow == 3 || dow == 5) out += item(d, 9, 65, gymTitles[(dow / 2) % 3], 5.5 + (back % 4) * 0.8, true)
            if (dow == 6 || (dow == 3 && back % 2 == 1L)) out += item(d, 20, 90, if (dow == 3) "Allenamento U17" else "Basket", 3.3 + (back % 3), false)
        }
        return out.sortedByDescending { it.start }
    }

    private val templates = listOf(
        HevyTemplate("sq", "Squat", "weight_reps", "quadriceps", listOf("glutes"), "barbell"),
        HevyTemplate("bp", "Panca piana", "weight_reps", "chest", listOf("triceps"), "barbell"),
        HevyTemplate("row", "Rematore con bilanciere", "weight_reps", "upper_back", listOf("biceps", "lats"), "barbell"),
        HevyTemplate("cf", "Calf raise", "weight_reps", "calves", emptyList(), "machine"),
    ).associateBy { it.id }

    private fun hevy(list: List<WorkoutItem>): List<HevyWorkout> = list.filter { it.id.startsWith("hevy-") }.take(40).map { w ->
        val ids = when (w.title) {
            "Gambe e plyos" -> listOf("sq", "cf")
            "Petto, bicipiti e plyos" -> listOf("bp")
            else -> listOf("row")
        }
        HevyWorkout(
            w.id.removePrefix("hevy-"), w.title, "", w.start.toEpochMilli(), w.end.toEpochMilli(), w.end.toEpochMilli(),
            ids.mapIndexed { i, id ->
                HevyExercise(i, templates.getValue(id).title, "", id, null, (0..3).map { HevySet(it, "normal", 60.0, 8, null, null, null) })
            },
        )
    }

    private fun samples(w: WorkoutItem): List<Pair<Instant, Int>> {
        val len = java.time.Duration.between(w.start, w.end).seconds
        return (0..len step 20).map { t -> w.start.plusSeconds(t) to (112 + 28 * kotlin.math.sin(t / 190.0) + 12 * kotlin.math.sin(t / 47.0)).toInt() }
    }

    private fun withApp(theme: String, tab: String, block: (((MainViewModel) -> Unit) -> Unit) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            settle()
            val onVm: ((MainViewModel) -> Unit) -> Unit = { f ->
                s.onActivity { f(ViewModelProvider(it)[MainViewModel::class.java]) }
                settle()
            }
            onVm { vm ->
                vm.changeTheme(theme)
                val all = workouts()
                val recent = all.take(10)
                vm.previewMetrics(DemoData.metrics().copy(workouts = recent))
                recent.forEach { vm.previewWorkoutHr(it.id, samples(it)) }
                vm.previewArchive(all, hevy(all), templates)
            }
            dismissTip()
            tap(tab, last = true)
            block(onVm)
        }
    }

    private fun flows(theme: String, p: String) {
        shell("wm size 1080x5200")
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            screen("${p}01_allenamenti")
            tap("Muscoli")
            screen("${p}02_muscoli")
            tap("Quadricipiti")
            screen("${p}03_muscolo")
        }
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            tap("Apri lo storico", scroll = true)
            screen("${p}04_mese")
            tap("Anno", last = true)
            screen("${p}05_anno")
            tap("Settimana", last = true)
            screen("${p}06_settimana")
        }
        shell("wm size reset")
        withApp(theme, "Sport") { onVm ->
            screen("${p}07_sport_schermo")
            onVm { it.historyRequest = WorkoutHistory.request(null, null, null, LocalDate.now()) }
            screen("${p}08_storico_schermo")
            onVm { it.historyRequest = WorkoutHistory.request("mese", null, "palestra", LocalDate.now()) }
            screen("${p}09_filtro_palestra")
        }
        shell("wm size 1080x7000")
        withApp(theme, "Sport") { _ ->
            tap("Muscoli")
            screen("${p}14_muscoli_intero")
            tap("Serie per muscolo", scroll = true)
            screen("${p}15_serie")
        }
        withApp(theme, "Sport") { _ ->
            tap("Muscoli")
            tap("Esercizi", scroll = true)
            screen("${p}16_esercizi")
        }
        shell("wm size 1080x5200")
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            tap("VO₂ max e recupero cardio", scroll = true)
            screen("${p}17_vo2")
        }
        shell("wm size 1080x4200")
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            rule.onAllNodesWithText("Tutti (", substring = true).onFirst().performClick()
            screen("${p}10_tutti")
            rule.onAllNodesWithText("Petto, bicipiti e plyos").onLast().performClick()
            screen("${p}11_tutti_dettaglio")
        }
        shell("wm size reset")
        withApp(theme, "Coach") { onVm ->
            onVm { vm ->
                vm.chat.clear()
                vm.chat.add(ChatMessage("model", "Ecco lo storico.", actions = listOf(CoachAction("APRI_STORICO", mapOf("periodo" to "anno", "filtro" to "palestra")))))
            }
            screen("${p}12_card_coach")
            tap("Apri", last = true)
            settle()
            screen("${p}13_dal_coach")
        }
    }

    @Test
    fun sportScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        try {
            shell("settings put global hide_error_dialogs 1")
            flows("dark", "a")
            shell("settings put system font_scale 1.3")
            flows("light", "b")
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm size reset")
        }
    }
}
