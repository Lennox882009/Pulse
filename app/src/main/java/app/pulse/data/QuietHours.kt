package app.pulse.data

/** Orari in minuti dalla mezzanotte; la fascia di silenzio può attraversare la mezzanotte (es. 23:00–07:00). */
object QuietHours {
    fun isQuiet(now: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> now in start until end
        else -> now >= start || now < end
    }

    /** "HH:MM" -> minuti, oppure null se non valido. */
    fun parse(text: String?): Int? {
        val m = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*$""").matchEntire(text ?: return null) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        return if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    fun format(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
}
