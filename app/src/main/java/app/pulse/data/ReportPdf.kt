package app.pulse.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Disegna il report del mese in un PDF (A4, sfondo bianco: si legge bene anche stampato). */
object ReportPdf {
    private const val W = 595; private const val H = 842; private const val M = 40f
    private const val INK = 0xFF1B1B1F.toInt(); private const val DIM = 0xFF6B6F76.toInt()
    private const val GOOD = 0xFF1E9E5A.toInt(); private const val BAD = 0xFFD64545.toInt(); private const val ACCENT = 0xFF3D6BF0.toInt()
    private const val SLEEP = 0xFF7A5AF0.toInt(); private const val LINE = 0xFFE3E5E8.toInt()

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    fun monthName(r: MonthReport): String =
        r.month.month.getDisplayName(TextStyle.FULL, Locale.ITALIAN).replaceFirstChar { it.uppercase() } + " " + r.month.year

    fun render(context: Context, r: MonthReport, today: LocalDate = LocalDate.now()): File {
        val doc = PdfDocument()
        var pageNo = 1
        fun newPage(): Pair<PdfDocument.Page, Canvas> = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo++).create()).let { it to it.canvas }

        var (page, c) = newPage()
        var y = M + 8
        c.drawText("Il tuo mese", M, y, paint(12f, DIM)); y += 30
        c.drawText(monthName(r), M, y, paint(30f, INK, true)); y += 20
        c.drawText("${r.daysWithData} giorni con dati · generato da Pulse il ${today.dayOfMonth}/${today.monthValue}/${today.year}", M, y, paint(11f, DIM)); y += 30

        // Misure
        val lab = paint(13f); val num = paint(14f, INK, true); val small = paint(11f, DIM)
        r.metrics.forEach { m ->
            c.drawText(m.label, M, y, lab)
            c.drawText(m.valueText, 270f, y, num)
            m.deltaText?.let { d ->
                val color = when (m.verdict) { 1 -> GOOD; -1 -> BAD; else -> DIM }
                c.drawText("$d vs mese prima", 390f, y, paint(11f, color, m.verdict != 0))
            } ?: c.drawText("—", 390f, y, small)
            y += 8
            c.drawLine(M, y, W - M, y, Paint().apply { color = LINE; strokeWidth = 0.7f })
            y += 18
        }
        y += 6

        fun bars(title: String, values: List<Double?>, max: Double, color: Int, caption: String) {
            c.drawText(title, M, y, paint(13f, INK, true)); y += 8
            val h = 70f; val w = W - 2 * M; val step = w / values.size
            val base = y + h
            c.drawLine(M, base, W - M, base, Paint().apply { this.color = LINE; strokeWidth = 0.7f })
            values.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                val bh = (v / max).coerceIn(0.02, 1.0).toFloat() * h
                c.drawRect(M + i * step + 1f, base - bh, M + (i + 1) * step - 1f, base, Paint().apply { this.color = color })
            }
            y = base + 14
            c.drawText(caption, M, y, small); y += 24
        }
        bars("Recupero giorno per giorno", r.recoveryByDay, 100.0, ACCENT, "Ogni barra è un giorno del mese, altezza = recupero (0–100 %)")
        bars("Ore di sonno", r.sleepHoursByDay, 10.0, SLEEP, "Ogni barra è una notte, altezza fino a 10 ore")

        c.drawText("Allenamenti", M, y, paint(13f, INK, true)); y += 18
        c.drawText("${r.workouts} allenamenti · ${r.workoutMinutes / 60} h ${"%02d".format(r.workoutMinutes % 60)} min in totale", M, y, lab); y += 16
        if (r.topSports.isNotEmpty()) c.drawText(r.topSports.joinToString(" · ") { "${it.first} ×${it.second}" }, M, y, small)

        doc.finishPage(page)

        r.hevy?.let { h ->
            val p2 = newPage(); page = p2.first; c = p2.second; y = M + 8
            c.drawText("Pesi · Hevy", M, y, paint(12f, DIM)); y += 30
            c.drawText(monthName(r), M, y, paint(26f, INK, true)); y += 34
            c.drawText("${h.sessions} allenamenti · ${h.sets} serie · volume ${volume(h.volumeKg)}", M, y, lab); y += 18
            if (h.prevVolumeKg > 0) {
                val d = h.volumeKg - h.prevVolumeKg
                c.drawText((if (d >= 0) "+" else "−") + volume(Math.abs(d)) + " rispetto al mese prima", M, y, paint(11f, if (d >= 0) GOOD else DIM)); y += 18
            }
            y += 12
            if (h.records.isNotEmpty()) {
                c.drawText("Nuovi record personali", M, y, paint(13f, INK, true)); y += 18
                h.records.forEach { c.drawText("• $it", M, y, lab); y += 16 }
                y += 12
            }
            c.drawText("Esercizi con più volume", M, y, paint(13f, INK, true)); y += 20
            val max = h.topExercises.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
            h.topExercises.forEach { (name, v) ->
                c.drawText(name, M, y, lab); c.drawText(volume(v), W - M - 70f, y, num); y += 8
                c.drawRect(M, y, M + (W - 2 * M - 90f) * (v / max).toFloat(), y + 6f, Paint().apply { color = ACCENT }); y += 26
            }
            doc.finishPage(page)
        }

        val dir = File(context.cacheDir, "reports").also { it.mkdirs(); it.listFiles()?.forEach { f -> f.delete() } }
        val file = File(dir, "pulse-report-${r.month}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun volume(kg: Double) = if (kg >= 10_000) "%.1f t".format(kg / 1000) else "%,.0f kg".format(kg)
}
