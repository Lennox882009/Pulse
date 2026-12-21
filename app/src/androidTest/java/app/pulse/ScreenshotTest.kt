package app.pulse

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Percorre tutte le schermate in modalità demo e salva uno screenshot per ognuna. */
class ScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val dir: File by lazy {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        File(ctx.getExternalFilesDir(null), "shots").apply { deleteRecursively(); mkdirs() }
    }
    private val failures = mutableListOf<String>()

    private fun shot(name: String) {
        rule.waitForIdle()
        // Con una finestra di dialogo aperta le radici sono due: si fotografa quella dell'attività (la prima).
        val bmp = rule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun step(name: String, block: () -> Unit) {
        try {
            block()
            shot(name)
        } catch (t: Throwable) {
            failures += "$name: ${t.javaClass.simpleName} ${t.message?.take(300)}"
            runCatching { shot("FAIL_$name") }
        }
    }

    private fun click(text: String) {
        runCatching { rule.onNodeWithText(text).performScrollTo() }
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    private fun setField(label: String, value: String) {
        val node = rule.onNode(hasSetTextAction() and hasText(label))
        runCatching { node.performScrollTo() }
        node.performTextInput(value)
        rule.waitForIdle()
    }

    private fun clickDesc(desc: String) {
        rule.onNodeWithContentDescription(desc).performClick()
        rule.waitForIdle()
    }

    private fun clickDescNoWait(desc: String) {
        rule.onNodeWithContentDescription(desc).performClick()
    }

    private fun hideKeyboard() {
        rule.runOnUiThread {
            val imm = rule.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            rule.activity.currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
        }
    }

    private fun settle() {
        Thread.sleep(1200)
        rule.waitForIdle()
    }

    @Test
    fun walkThroughApp() {
        step("01_onboarding") { settle() }
        step("02_onboarding_2") { click("Avanti") }
        step("03_onboarding_3") { click("Avanti") }
        step("04_setup_su_di_te") { click("Avanti"); settle() }
        step("04_setup_dati") { setField("Altezza (cm)", "178"); setField("Peso attuale (kg)", "76"); settle() }
        step("04_setup_obiettivo") { click("Avanti"); settle() }
        step("04_setup_attivita") { click("Avanti"); settle() }
        step("04_setup_sonno") { click("Avanti"); settle() }
        step("04_setup_chisei") { click("Avanti"); settle() }
        step("04_setup_risultato") { click("Avanti"); settle() }
        step("05_dopo_onboarding") { click("Conferma e inizia"); settle() }
        step("06_oggi_senza_dati") { settle() }
        step("07_oggi_demo") {
            click("Prova con dati demo"); settle()
        }
        step("08_dettaglio_recupero") { rule.onAllNodesWithText("Recupero")[0].performClick(); settle() }
        step("09_dettaglio_indietro") { clickDesc("Indietro"); settle() }
        for ((i, t) in listOf("Salute", "Sport", "Cibo", "Coach").withIndex()) {
            step("1${i}_tab_$t") { clickDesc(t); settle() }
        }
        step("14b_swipe_destra") { rule.onRoot().performTouchInput { swipeRight() }; settle() }
        step("14c_swipe_sinistra") { rule.onRoot().performTouchInput { swipeLeft() }; settle() }
        // Fotografia a metà del passaggio Coach -> Oggi: la pillola deve stare fra le due voci, non su una sola.
        try {
            rule.mainClock.autoAdvance = false
            clickDescNoWait("Oggi")
            for ((ms, name) in listOf(90L to "14d_glide_90ms", 120L to "14e_glide_210ms")) {
                rule.mainClock.advanceTimeBy(ms)
                val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
                File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            }
        } catch (t: Throwable) {
            failures += "glide: ${t.javaClass.simpleName} ${t.message?.take(300)}"
        } finally {
            rule.mainClock.autoAdvance = true
        }
        settle()
        step("15_cibo_cerca") { clickDesc("Cibo"); click("Cerca o scansiona"); settle() }
        step("16_cibo_chiudi") { click("Chiudi"); settle() }
        // Interruttore nella scheda Cibo: fotografie durante lo scorrimento del pallino (allungato e schiacciato) e alla fine.
        try {
            rule.onAllNodes(isToggleable())[0].performScrollTo()
            rule.mainClock.autoAdvance = false
            rule.onAllNodes(isToggleable())[0].performClick()
            var elapsed = 0L
            for ((at, name) in listOf(40L to "16b_switch_40ms", 70L to "16c_switch_110ms", 90L to "16d_switch_200ms")) {
                rule.mainClock.advanceTimeBy(at)
                elapsed += at
                val bmp = rule.onAllNodes(isToggleable())[0].captureToImage().asAndroidBitmap()
                File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            }
        } catch (t: Throwable) {
            failures += "switch: ${t.javaClass.simpleName} ${t.message?.take(300)}"
        } finally {
            rule.mainClock.autoAdvance = true
        }
        settle()
        step("16e_switch_fine") { rule.onAllNodes(isToggleable())[0].performScrollTo() }
        step("20_oggi") { clickDesc("Oggi"); settle() }
        step("21_impostazioni") { clickDesc("Impostazioni"); settle() }
        // Impostazioni ora è organizzata in pagine: Profilo, Obiettivi, Allenamento, Notifiche, Coach AI, Collegamenti e aspetto.
        step("22_aspetto") { click("Collegamenti e aspetto"); settle() }
        step("23_tema_chiaro") { click("Chiaro"); settle() }
        step("24_tema_scuro") { click("Scuro"); settle() }
        step("25_indietro") { clickDesc("Indietro"); settle() }
        step("26_obiettivi") { click("Obiettivi"); settle() }
        step("27_obiettivi_indietro") { clickDesc("Indietro"); settle() }
        step("28_dati") { click("Collegamenti e aspetto"); settle() }
        step("29_diagnostica") {
            click("Prepara diagnostica"); settle()
        }
        step("30_dati_indietro") { clickDesc("Indietro"); settle() }
        step("32_coach_ai") { click("Coach AI"); settle() }
        step("33_chiavi") { click("Chiavi API"); settle() }
        step("34_chiavi_indietro") { clickDesc("Indietro"); settle() }
        step("35_utilizzo") { click("Utilizzo e limiti"); settle() }
        step("36_limiti") { click("Modifica i limiti"); settle() }
        step("37_limiti_indietro") { clickDesc("Indietro"); clickDesc("Indietro"); clickDesc("Indietro"); settle() }
        step("38_coach_chat") { clickDesc("Coach"); settle() }
        // Chat del Coach: messaggi di prova, modifica sul posto, rigenera su una risposta vecchia, barra con del testo.
        step("38b_coach_messaggi") {
            val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[MainViewModel::class.java]
            rule.runOnUiThread {
                // Una chiave finta, così la scheda «Serve una chiave Gemini» non occupa lo spazio dei messaggi.
                vm.saveKey(null, "Prova", "AIzaSyDUMMYDUMMYDUMMYDUMMYDUMMYDUMMY123")
                vm.setCoachIntensity(vm.prefs.coachIntensity)
                vm.chat.clear()
                vm.chat.addAll(
                    listOf(
                        app.pulse.data.ChatMessage(role = "user", text = "Come sto oggi?"),
                        app.pulse.data.ChatMessage(role = "model", text = "Hai dormito poco ma il recupero è discreto: oggi va bene un allenamento leggero.", modelLabel = "Gemini Flash"),
                        app.pulse.data.ChatMessage(role = "user", text = "E domani cosa mi consigli di fare per recuperare meglio?"),
                        app.pulse.data.ChatMessage(role = "model", text = "Domani punta su una camminata e vai a letto un'ora prima.", modelLabel = "Gemini Flash"),
                    ),
                )
            }
            settle()
        }
        step("38c_modifica_sul_posto") { rule.onAllNodesWithContentDescription("Modifica il messaggio")[0].performClick(); settle() }
        step("38d_modifica_annulla") { rule.onNodeWithText("Annulla").performClick(); hideKeyboard(); settle() }
        step("38e_modifica_vecchia") { rule.onAllNodesWithContentDescription("Modifica il messaggio")[1].performClick(); settle() }
        step("38f_modifica_annulla") { rule.onNodeWithText("Annulla").performClick(); hideKeyboard(); settle() }
        step("38g_rigenera_vecchia") {
            // Fuori dalla modifica (con la modifica aperta Rigenera non c'è) e sulla risposta più in alto, cioè la vecchia.
            rule.runOnUiThread { androidx.lifecycle.ViewModelProvider(rule.activity)[MainViewModel::class.java].cancelEdit() }
            settle()
            val nodes = rule.onAllNodesWithText("Rigenera")
            val oldest = (0 until nodes.fetchSemanticsNodes().size).minByOrNull { nodes[it].fetchSemanticsNode().boundsInRoot.top } ?: 0
            nodes[oldest].performClick(); settle()
        }
        step("38h_rigenera_annulla") { rule.onNodeWithText("Annulla").performClick(); settle() }
        step("38i_scrivendo") {
            rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("Ciao coach, una domanda")
            settle()
        }
        step("39_cronologia") { clickDesc("Cronologia chat"); settle() }
        step("40_cronologia_chiusa") { rule.onAllNodesWithText("Nuova chat")[1].performClick(); settle() }
        step("45_foto_avviso") {
            clickDesc("Allega una foto"); settle()
            rule.onNodeWithText("Prima di allegare una foto").assertIsDisplayed()
            click("Annulla"); settle()
        }
        // L'ingranaggio del Coach apre subito la pagina Coach AI: si torna al menu e si entra in Profilo.
        step("41_chi_sei") { clickDesc("Impostazioni"); clickDesc("Indietro"); click("Profilo"); click("Chi sei"); settle() }
        step("42_chi_sei_indietro") { clickDesc("Indietro"); settle() }
        step("42b_profilo_indietro") { clickDesc("Indietro"); settle() }
        step("43_imposta_obiettivi") { click("Obiettivi"); click("Calcola dalle mie risposte"); settle() }
        step("44_imposta_indietro") { clickDesc("Indietro"); clickDesc("Indietro"); settle() }
        step("31_oggi_dopo_tema") { clickDesc("Oggi"); settle() }
        File(dir, "failures.txt").writeText(failures.joinToString("\n"))
        assertTrue("Passi falliti:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
