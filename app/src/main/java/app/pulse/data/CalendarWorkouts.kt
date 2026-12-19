package app.pulse.data

import java.time.Instant

/** Una voce del calendario riconosciuta come allenamento. */
data class CalendarWorkout(val key: String, val title: String, val sport: String, val start: Instant, val end: Instant)

/** Riconosce gli allenamenti nel calendario dal titolo e decide quali registrare. Logica pura, senza Android. */
object CalendarWorkouts {
    val defaultKeywords = listOf(
        "palestra", "pesi", "allenamento", "workout", "basket", "pallacanestro", "corsa", "running", "nuoto", "piscina",
        "calcio", "calcetto", "tennis", "padel", "yoga", "pilates", "bici", "ciclismo", "camminata", "trekking",
        "hiit", "crossfit", "boxe", "sci", "arrampicata",
    )
    /** Parole scelte dall'utente: un evento che le contiene nel titolo non si registra mai (maiuscole e minuscole non contano). */
    fun parseExclude(csv: String): List<String> =
        csv.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()

    fun isExcluded(title: String, exclude: List<String>): Boolean {
        val t = title.lowercase()
        return exclude.any { t.contains(it) }
    }

    const val MIN_AFTER_END_MIN = 10L
    const val MAX_AGE_HOURS = 12L

    fun parseKeywords(csv: String): List<String> {
        val l = csv.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        return l.ifEmpty { defaultKeywords }
    }

    /** La parola chiave contenuta nel titolo, oppure null se non sembra un allenamento. */
    fun match(title: String, keywords: List<String>): String? {
        val t = title.lowercase()
        return keywords.firstOrNull { it.isNotEmpty() && t.contains(it) }
    }

    fun key(e: CalendarEvent) = "${e.id}@${e.startMillis}"

    /** Eventi finiti da poco, riconosciuti come allenamenti, non ancora registrati né sovrapposti a sessioni già presenti. */
    fun toRegister(
        events: List<CalendarEvent>,
        keywords: List<String>,
        now: Instant,
        done: Set<String>,
        existing: List<WorkoutItem>,
        exclude: List<String> = emptyList(),
    ): List<CalendarWorkout> {
        val out = mutableListOf<CalendarWorkout>()
        for (e in events) {
            if (e.allDay) continue
            val k = key(e)
            if (k in done) continue
            val start = Instant.ofEpochMilli(e.startMillis)
            val end = Instant.ofEpochMilli(e.endMillis)
            val minutes = java.time.Duration.between(start, end).toMinutes()
            if (minutes < 10 || minutes > 360) continue
            if (end.isAfter(now.minusSeconds(MIN_AFTER_END_MIN * 60))) continue
            if (end.isBefore(now.minusSeconds(MAX_AGE_HOURS * 3600))) continue
            val sport = match(e.title, keywords) ?: continue
            if (isExcluded(e.title, exclude)) continue
            if (existing.any { overlapMinutes(start, end, it.start, it.end) * 2 >= minutes }) continue
            out += CalendarWorkout(k, e.title.trim(), sport, start, end)
        }
        return out
    }

    fun overlapMinutes(s1: Instant, e1: Instant, s2: Instant, e2: Instant): Long {
        val s = maxOf(s1, s2); val e = minOf(e1, e2)
        return if (e.isAfter(s)) java.time.Duration.between(s, e).toMinutes() else 0
    }

    /** "1 h 30 min", "45 min". */
    fun durationText(minutes: Int): String =
        if (minutes < 60) "$minutes min" else if (minutes % 60 == 0) "${minutes / 60} h" else "${minutes / 60} h ${minutes % 60} min"
}
