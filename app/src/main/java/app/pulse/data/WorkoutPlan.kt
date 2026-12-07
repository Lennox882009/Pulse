package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Come Pulse scrive un tipo di allenamento nel calendario: nome, parole che lo richiamano in chat, durata, promemoria, colore. */
data class WorkoutFormat(
    val name: String,
    val words: List<String>,
    val minutes: Int,
    /** Minuti prima dell'inizio per il promemoria del calendario; 0 = nessuno. */
    val reminderMin: Int,
    /** Colore dell'evento (ARGB) oppure null per quello del calendario. */
    val color: Int?,
)

/** Un allenamento da mettere nel calendario. */
data class PlannedEvent(val start: LocalDateTime, val minutes: Int, val title: String, val format: WorkoutFormat?)

object WorkoutFormats {
    /** I formati in uso, tenuti aggiornati dall'app: servono alle card, che non hanno accesso alle impostazioni. */
    @Volatile var live: List<WorkoutFormat> = emptyList()

    val default = listOf(WorkoutFormat("Allenamento", listOf("allenamento", "workout"), 60, 30, null))

    /** Colori tra cui scegliere (nome, ARGB). */
    val palette: List<Pair<String, Int>> = listOf(
        "rosso" to 0xFFE53935.toInt(), "arancione" to 0xFFFB8C00.toInt(), "giallo" to 0xFFFDD835.toInt(),
        "verde" to 0xFF43A047.toInt(), "azzurro" to 0xFF29B6F6.toInt(), "blu" to 0xFF3949AB.toInt(),
        "viola" to 0xFF8E24AA.toInt(), "rosa" to 0xFFEC407A.toInt(), "grigio" to 0xFF757575.toInt(),
    )

    fun colorByName(name: String?): Int? {
        val n = name?.trim()?.lowercase().orEmpty()
        if (n.isEmpty() || n == "nessuno" || n == "calendario") return null
        return palette.firstOrNull { it.first == n }?.second
    }

    fun colorName(color: Int?): String = palette.firstOrNull { it.second == color }?.first ?: "colore del calendario"

    fun toJson(list: List<WorkoutFormat>): String = JSONArray().also { arr ->
        list.forEach {
            arr.put(
                JSONObject().put("name", it.name).put("words", JSONArray(it.words)).put("minutes", it.minutes)
                    .put("reminder", it.reminderMin).also { o -> if (it.color != null) o.put("color", it.color) },
            )
        }
    }.toString()

    fun fromJson(json: String?): List<WorkoutFormat> {
        if (json.isNullOrBlank()) return default
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val words = o.optJSONArray("words")
                WorkoutFormat(
                    o.getString("name"),
                    if (words == null) emptyList() else (0 until words.length()).map { words.getString(it) },
                    o.optInt("minutes", 60),
                    o.optInt("reminder", 0),
                    if (o.has("color")) o.getInt("color") else null,
                )
            }
        }.getOrDefault(default)
    }

    /** Il formato richiamato da un testo: per nome o per una delle sue parole (parola intera, senza badare alle maiuscole). */
    fun match(formats: List<WorkoutFormat>, text: String): WorkoutFormat? {
        val t = text.lowercase()
        val tokens = t.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        return formats.firstOrNull { f ->
            f.name.lowercase() == t.trim() || (f.words + f.name).any { w -> w.trim().lowercase().let { it.isNotEmpty() && (it in tokens || it == t.trim()) } }
        }
    }

    fun promptBlock(formats: List<WorkoutFormat>): String = formats.joinToString("\n") { f ->
        "- ${f.name}: parole ${f.words.joinToString(", ").ifBlank { "-" }}; ${f.minutes} min; " +
            (if (f.reminderMin > 0) "promemoria ${f.reminderMin} min prima" else "senza promemoria") + "; ${colorName(f.color)}"
    }
}

/** Il piano della settimana come lo scrive il Coach: righe "AAAA-MM-GG HH:MM [durata] formato o titolo" separate da "|". */
object WeekPlan {
    private val dayFmt = DateTimeFormatter.ofPattern("EEE dd/MM HH:mm", Locale.ITALIAN)

    fun parse(text: String, formats: List<WorkoutFormat>): List<PlannedEvent> =
        text.split('|', ';', '\n').mapNotNull { raw ->
            val parts = raw.trim().split(Regex("\\s+"), limit = 4)
            if (parts.size < 3) return@mapNotNull null
            val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val time = runCatching { LocalTime.parse(parts[1]) }.getOrNull() ?: return@mapNotNull null
            var rest = parts.drop(2).joinToString(" ")
            var minutes: Int? = null
            Regex("^(\\d{1,3})\\s*(?:min|m)?\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)?.let {
                minutes = it.groupValues[1].toInt()
                rest = it.groupValues[2]
            }
            val label = rest.trim()
            if (label.isEmpty()) return@mapNotNull null
            val f = WorkoutFormats.match(formats, label)
            val title = if (f != null && label.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).size <= 2) f.name else label
            PlannedEvent(LocalDateTime.of(date, time), (minutes ?: f?.minutes ?: 60).coerceIn(5, 600), title, f)
        }.sortedBy { it.start }

    fun summary(plan: List<PlannedEvent>): String = plan.joinToString("\n") {
        "${dayFmt.format(it.start)} · ${it.title} · ${it.minutes} min"
    }
}
