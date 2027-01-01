package app.pulse

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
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
import app.pulse.data.DemoData
import app.pulse.data.HevyExercise
import app.pulse.data.HevySet
import app.pulse.data.HevyTemplate
import app.pulse.data.HevyWorkout
import app.pulse.data.Prefs
import app.pulse.data.WorkoutItem
import app.pulse.data.WorkoutKind
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pagina di un allenamento e Apri del Sonno. */
class WorkoutPageShotsTest {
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

    private fun back() = shell("input keyevent 4")

    private val zone = ZoneId.systemDefault()

    private fun at(daysAgo: Long, hour: Int, minute: Int): Instant = LocalDate.now().minusDays(daysAgo).atTime(hour, minute).atZone(zone).toInstant()

    private fun gym(daysAgo: Long, title: String): WorkoutItem {
        val start = at(daysAgo, 10, 53)
        return WorkoutItem(
            title, start, start.plusSeconds(46 * 60), 91, 135, 7.1, 274,
            id = "hevy-g$daysAgo", type = ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, strainSource = "volume",
        )
    }

    private fun run(): WorkoutItem {
        val start = at(2, 18, 5)
        val route = (0..60).map { i -> (45.46 + 0.004 * kotlin.math.sin(i / 9.6)) to (9.19 + 0.006 * kotlin.math.cos(i / 9.6)) }
        return WorkoutItem(
            "Corsa al parco", start, start.plusSeconds(38 * 60), 148, 172, 11.4, 412,
            id = "hc-run", type = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, source = instr.targetContext.packageName,
            distanceM = 6420.0, elevGainM = 54.0, zones = intArrayOf(3, 6, 12, 14, 3), route = route,
        )
    }

    private val templates = listOf(
        HevyTemplate("bp", "Panca piana con bilanciere", "weight_reps", "chest", listOf("triceps", "shoulders"), "barbell"),
        HevyTemplate("row", "Rematore con bilanciere", "weight_reps", "upper_back", listOf("biceps", "lats"), "barbell"),
        HevyTemplate("cu", "Curl con manubri", "weight_reps", "biceps", emptyList(), "dumbbell"),
    ).associateBy { it.id }

    private fun hevy(items: List<WorkoutItem>): List<HevyWorkout> = items.filter { it.id.startsWith("hevy-") }.map { w ->
        HevyWorkout(
            w.id.removePrefix("hevy-"), w.title, "Buona sessione, ultima serie di panca tirata.", w.start.toEpochMilli(), w.end.toEpochMilli(), w.end.toEpochMilli(),
            listOf("bp", "row", "cu").mapIndexed { i, id ->
                HevyExercise(i, templates.getValue(id).title, "", id, null, (0..3).map { HevySet(it, "normal", 40.0 + 10 * i, 10 - i, null, null, null) })
            },
        )
    }

    private fun samples(w: WorkoutItem): List<Pair<Instant, Int>> {
        val len = java.time.Duration.between(w.start, w.end).seconds
        val base = w.avgHr ?: 110
        return (0..len step 20).map { t -> w.start.plusSeconds(t) to (base + 24 * kotlin.math.sin(t / 190.0) + 14 * kotlin.math.sin(t / 47.0)).toInt() }
    }

    private val items by lazy { listOf(gym(1, "Full upper"), run(), gym(4, "Petto, bicipiti e addominali con finale di richiami per le spalle")) }

    private fun withApp(theme: String, tab: String, block: (((MainViewModel) -> Unit) -> Unit) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            settle()
            val onVm: ((MainViewModel) -> Unit) -> Unit = { f ->
                s.onActivity { f(ViewModelProvider(it)[MainViewModel::class.java]) }
                settle()
            }
            onVm { vm ->
                vm.changeTheme(theme)
                vm.saveWorkoutKinds(listOf(WorkoutKind("Forza", "Pesi", listOf("upper"), null), WorkoutKind("Fondo lento", "Corsa", listOf("parco"), null)))
                vm.previewMetrics(DemoData.metrics().copy(workouts = items))
                items.forEach { vm.previewWorkoutHr(it.id, samples(it)) }
                vm.previewArchive(items, hevy(items), templates)
                items.forEach { vm.removeWorkoutRating(it.id) }
            }
            if (rule.onAllNodesWithText("Ho capito").fetchSemanticsNodes().isNotEmpty()) tap("Ho capito")
            tap(tab, last = true)
            block(onVm)
        }
    }

    private fun openFromList(title: String) {
        rule.onAllNodesWithText("Tutti (", substring = true).onFirst().performClick()
        settle()
        tap(title, last = true)
    }

    private fun flows(theme: String, p: String) {
        // Pagina intera: pesi, corsa e titolo lungo
        shell("wm size 1080x5200")
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            tap("Full upper")
            screen("${p}01_pesi_intera")
        }
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            tap("Corsa al parco")
            screen("${p}02_corsa_intera")
        }
        // Schermo normale: come si vede aprendola, dalla lista, e il tasto indietro
        shell("wm size reset")
        withApp(theme, "Sport") { onVm ->
            tap("Allenamenti")
            tap("Full upper")
            screen("${p}03_pesi_schermo")
            onVm { it.rateWorkout(items[0], 3, "") }
            // Il campo della nota, non un altro campo di una pagina sotto.
            val note = hasSetTextAction() and hasText("Nota (facoltativa)")
            rule.onNode(note).performScrollTo()
            settle()
            rule.onNode(note).performClick()
            Thread.sleep(2500)
            screen("${p}04_nota_con_tastiera")
            back()
            back()
            screen("${p}05_dopo_indietro")
        }
        shell("wm size 1080x4200")
        withApp(theme, "Sport") { _ ->
            tap("Allenamenti")
            openFromList("Petto, bicipiti e addominali con finale di richiami per le spalle")
            screen("${p}06_titolo_lungo_dalla_lista")
        }
        // Dal foglio di un muscolo: la pagina deve stare sopra
        withApp(theme, "Sport") { _ ->
            tap("Muscoli")
            tap("Bicipiti", scroll = true)
            screen("${p}07_foglio_muscolo")
            tap("Ultimo lavoro")
            screen("${p}08_dal_foglio_muscolo")
        }
        // Oggi: Apri del Sonno
        shell("wm size reset")
        withApp(theme, "Oggi") { _ ->
            rule.onAllNodesWithText("Apri").onFirst().performScrollTo()
            screen("${p}09_oggi_sonno")
            rule.onAllNodesWithText("Apri").onFirst().performClick()
            Thread.sleep(1500)
            screen("${p}10_salute_sonno")
        }
    }

    @Test
    fun workoutPageScreens() {
        val prefs = Prefs(instr.targetContext as Context)
        prefs.onboardingDone = true
        prefs.setupDone = true
        try {
            shell("settings put global hide_error_dialogs 1")
            // Chiude un eventuale avviso di sistema già aperto (capita col launcher dell'emulatore).
            shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
            flows("dark", "a")
            shell("settings put system font_scale 1.3")
            flows("light", "b")
        } finally {
            shell("settings put system font_scale 1.0")
            shell("wm size reset")
        }
    }
}
