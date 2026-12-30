package app.pulse.data

import java.time.LocalDate

/** Stanotte: debito di sonno, ora della sveglia e ora a cui andare a letto. */
data class SleepPlan(
    val debtMin: Int,
    val nights: Int,
    val wakeMin: Int,
    val wakeReason: String,
    val needMin: Int,
    val bedtimeMin: Int,
    val extraMin: Int = 0,
    /** L'orario di sveglia l'ha scelto l'utente (non è stato ricavato da Pulse). */
    val wakeSet: Boolean = false,
) {
    /** Nessuna notte registrata negli ultimi giorni: l'orario è quello standard, senza compensazione del debito. */
    val standardOnly: Boolean get() = nights == 0
}

object SleepPlanner {
    const val PREP_MIN = 90
    const val FALL_ASLEEP_MIN = 15
    const val MAX_EXTRA_MIN = 45
    private const val DEFAULT_WAKE = 7 * 60

    /** Debito netto negli ultimi [days] giorni (le notti più lunghe dell'obiettivo compensano quelle corte) e notti con dati. */
    fun debt(minutes: Map<LocalDate, Int>, today: LocalDate, targetMin: Int, days: Int = 7): Pair<Int, Int> {
        var total = 0; var n = 0
        for (i in 0 until days) {
            val m = minutes[today.minusDays(i.toLong())] ?: continue
            if (m <= 0) continue
            total += targetMin - m; n++
        }
        return total.coerceAtLeast(0) to n
    }

    fun fmt(min: Int): String { val m = ((min % 1440) + 1440) % 1440; return "%02d:%02d".format(m / 60, m % 60) }

    /**
     * [usualWakeMin] = quando di solito ti svegli (ad esempio l'ultima sveglia); [firstEventMin] = primo evento di domani
     * (minuti dalla mezzanotte): la sveglia anticipa se serve [PREP_MIN] minuti per prepararti.
     * Se l'utente ha scelto l'orario ([setWakeMin]) vale quello, qualunque cosa dica il calendario.
     */
    fun plan(
        debtMin: Int, nights: Int, targetMin: Int, usualWakeMin: Int?, firstEventMin: Int?,
        setWakeMin: Int? = null, setReason: String = "programmata",
    ): SleepPlan {
        val usual = (usualWakeMin ?: DEFAULT_WAKE).coerceIn(5 * 60, 10 * 60)
        var wake = setWakeMin ?: usual
        var reason = if (setWakeMin != null) setReason else if (usualWakeMin != null) "come ieri" else "orario standard"
        if (setWakeMin == null && firstEventMin != null && firstEventMin - PREP_MIN < usual) {
            wake = (firstEventMin - PREP_MIN).coerceAtLeast(4 * 60 + 30)
            reason = "evento alle ${fmt(firstEventMin)}"
        }
        val extra = (debtMin / 4 / 5 * 5).coerceIn(0, MAX_EXTRA_MIN)
        val need = targetMin + extra
        return SleepPlan(debtMin, nights, wake, reason, need, ((wake - need - FALL_ASLEEP_MIN) % 1440 + 1440) % 1440, extra, wakeSet = setWakeMin != null)
    }

    /** Minuto del giorno del primo evento con orario (non "tutto il giorno"), nel fuso del telefono. */
    fun firstEventMinute(events: List<CalendarEvent>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Int? =
        events.filter { !it.allDay }.minOfOrNull { it.startMillis }?.let {
            val t = java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalTime(); t.hour * 60 + t.minute
        }

    const val PLAN_NOTE = "Stima basata su obiettivo, sonno registrato e primo evento; la compensazione è indicativa."
    const val SET_NOTE = "Stima basata su obiettivo, sonno registrato e orario di sveglia che hai scelto; la compensazione è indicativa."
    const val STANDARD_NOTE = "Nessuna notte registrata negli ultimi 7 giorni: orario standard, senza compensazione."

    fun debtText(min: Int): String = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)} min" else "$min min"
}
