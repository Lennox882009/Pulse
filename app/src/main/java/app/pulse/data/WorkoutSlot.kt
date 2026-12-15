package app.pulse.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Una fascia oraria in cui l'utente dice di essersi allenato. */
data class SlotRequest(val start: LocalDateTime, val end: LocalDateTime, val cleaned: String)

/** Dati di salute letti in una fascia oraria. */
data class SlotStats(
    val avgHr: Int?, val maxHr: Int?, val samples: Int, val kcal: Int?,
    val zones: IntArray?, val strain: Double?,
    /** Quota della fascia coperta da battito (intervalli di al massimo 5 minuti). */
    val coverage: Double = 0.0,
)

/**
 * Il Coach scrive [[LEGGI_FASCIA {"data":"2026-12-05","da":"18:30","a":"20:00"}]]: l'app legge battito e calorie di quella
 * fascia e glieli restituisce, così può raccontare l'allenamento e proporre di registrarlo (stessa scheda di conferma).
 */
object WorkoutSlot {
    const val MAX_HOURS = 8L
    private val tag = Regex("""\[\[LEGGI_FASCIA\s*(\{[^\]]*\})?\s*\]\]""")

    fun parse(data: String?, from: String?, to: String?, today: LocalDate): Pair<LocalDateTime, LocalDateTime>? {
        val day = data?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        val a = from?.trim()?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        val b = to?.trim()?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        val start = day.atTime(a)
        var end = day.atTime(b)
        if (!end.isAfter(start)) end = end.plusDays(1) // a cavallo della mezzanotte
        if (end.isAfter(start.plusHours(MAX_HOURS))) return null
        return start to end
    }

    fun findRequest(text: String, today: LocalDate): SlotRequest? {
        val m = tag.find(text) ?: return null
        val obj = runCatching { org.json.JSONObject(m.groupValues[1]) }.getOrNull() ?: return null
        val (s, e) = parse(obj.optString("data"), obj.optString("da"), obj.optString("a"), today) ?: return null
        return SlotRequest(s, e, text.replace(tag, "").trim())
    }

    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    /** Testo che l'app restituisce al Coach. [overlaps] = allenamenti già presenti che si sovrappongono alla fascia. */
    fun format(req: SlotRequest, st: SlotStats?, overlaps: List<String>): String = buildString {
        appendLine("Fascia ${req.start.toLocalDate()} ${req.start.format(hm)}-${req.end.format(hm)}.")
        if (overlaps.isNotEmpty()) appendLine("Attenzione: in questa fascia c'è già ${overlaps.joinToString("; ")}. Probabilmente è lo stesso allenamento: non proporre di registrarlo di nuovo, descrivi quello.")
        if (st == null || st.samples == 0) {
            appendLine("Nessuna misura del battito in questa fascia (il Fitbit potrebbe non aver sincronizzato o non l'ha indossato): dillo all'utente e proponi di registrarlo comunque con orari e durata, senza battito.")
        } else {
            appendLine("Battito: media ${st.avgHr} bpm, massimo ${st.maxHr} bpm (${st.samples} misure).")
            st.kcal?.let { appendLine("Calorie attive: $it kcal.") }
            st.zones?.let { z -> appendLine("Minuti nelle zone cardio 1-5: ${z.joinToString(", ")}.") }
            st.strain?.let { appendLine("Sforzo (scala 0-21): ${"%.1f".format(it)}.") }
        }
    }.trim()
}
