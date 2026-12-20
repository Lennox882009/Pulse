package app.pulse.widget

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Piccolo registro dei passaggi dei widget (chi riceve un aggiornamento, chi viene disegnato, per quale id).
 * Niente dati personali: solo nomi di widget e numeri di id. Si legge in Impostazioni, Diagnostica.
 */
object WidgetLog {
    private const val FILE = "widget_log.txt"
    private const val MAX = 80
    private val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss")

    @Synchronized
    fun add(context: Context, text: String) {
        runCatching {
            val f = File(context.filesDir, FILE)
            val old = if (f.exists()) f.readLines() else emptyList()
            f.writeText((old + "${LocalDateTime.now().format(fmt)} $text").takeLast(MAX).joinToString("\n") + "\n")
        }
    }

    @Synchronized
    fun read(context: Context): List<String> =
        runCatching { File(context.filesDir, FILE).takeIf { it.exists() }?.readLines() }.getOrNull().orEmpty()
}
