package app.pulse.data

import java.time.LocalDate

/** Esito dell'avviso: quali segnali sono fuori dalla norma personale e da quante notti. */
data class IllnessAlertResult(
    val active: Boolean,
    /** Segnali fuori norma (negli ultimi tre giorni). */
    val out: List<BaselineSignal>,
    /** Segnali che hanno abbastanza storico per essere confrontati. */
    val available: List<BaselineSignal>,
    /** Notti consecutive, fino a oggi o a ieri, con almeno un segnale fuori norma (massimo 3). */
    val nights: Int,
    /** Primo giorno del periodo fuori norma, per proporre l'inizio del malessere. */
    val since: LocalDate?,
    val preliminary: Boolean,
    val missing: List<BaselineSignal>,
)

/**
 * Avviso prudente di possibile malattia in arrivo: conta quanti segnali (HRV, frequenza a riposo, sonno, respirazione,
 * temperatura, SpO2) escono dalla propria norma di 28 giorni. Nessuna probabilità: solo conteggio e durata.
 * La sensibilità si tara sul riscontro dell'utente: più falsi allarmi → soglia più alta; malattie senza avviso → più bassa.
 */
object IllnessAlert {
    const val Z_DEFAULT = 3.0
    const val Z_LESS_SENSITIVE = 3.5
    const val Z_MORE_SENSITIVE = 2.5
    /** Risposte minime per tarare la soglia. */
    const val MIN_ANSWERS = 5
    /** Quota di falsi allarmi dalla quale la soglia sale. */
    const val FALSE_SHARE = 0.6
    /** Malattie senza avviso prima, dalle quali la soglia scende. */
    const val MIN_MISSED = 2
    /** Una malattia che inizia entro questi giorni dopo un avviso lo conferma. */
    const val CONFIRM_DAYS = 3L
    /** Un avviso nei giorni prima dell'inizio conta come «avvisata». */
    const val LOOKBACK_DAYS = 5L

    fun evaluate(series: Map<BaselineSignal, Map<LocalDate, Double>>, today: LocalDate, zLimit: Double = Z_DEFAULT, sick: SickDays = SickDays()): IllnessAlertResult {
        val r = BaselineAnomaly.detect(series, today, zLimit, sick)
        val flaggedDays = r.flagged.values.flatten().toSet()
        var nights = 0
        var since: LocalDate? = null
        val start = if (today in flaggedDays) today else if (today.minusDays(1) in flaggedDays) today.minusDays(1) else null
        if (start != null) {
            var d: LocalDate = start
            while (d in flaggedDays && nights < 3) { nights++; since = d; d = d.minusDays(1) }
        }
        return IllnessAlertResult(r.alert, r.flagged.keys.toList(), r.available, nights, since, r.preliminary, r.missing)
    }

    /** «3 segnali su 4 fuori dalla tua norma da 2 notti: HRV, frequenza a riposo, durata del sonno.» */
    fun text(r: IllnessAlertResult): String {
        val n = r.out.size
        val m = r.available.size.coerceAtLeast(n)
        val notti = if (r.nights <= 1) "da stanotte" else "da ${r.nights} notti"
        return "${if (n == 1) "1 segnale" else "$n segnali"} su $m fuori dalla tua norma $notti: ${r.out.joinToString(", ") { it.label }}. " +
            "Non è una diagnosi: può essere stanchezza, stress o un malessere in arrivo."
    }

    /** I giorni di malessere dei malanni di tipo «malessere»: dal giorno di inizio alla chiusura o alla fine prevista, mai oltre oggi. */
    fun illDays(issues: List<HealthIssue>, today: LocalDate): Set<LocalDate> {
        val out = HashSet<LocalDate>()
        issues.filter { it.type == IssueType.ILLNESS }.forEach { i ->
            val start = runCatching { LocalDate.parse(i.startDate) }.getOrNull() ?: return@forEach
            val end = i.closedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: runCatching { LocalDate.parse(i.expectedEnd()) }.getOrNull() ?: start
            var d = start
            val last = if (end.isAfter(today)) today else end
            while (!d.isAfter(last)) { out += d; d = d.plusDays(1) }
        }
        return out
    }

    /** Soglia z calibrata sul riscontro. [alertDates] giorni con avviso, [noDates] avvisi che l'utente ha detto falsi, [issues] i malanni. */
    fun zLimit(alertDates: Set<LocalDate>, noDates: Set<LocalDate>, issues: List<HealthIssue>): Double {
        val starts = issues.filter { it.type == IssueType.ILLNESS }.mapNotNull { runCatching { LocalDate.parse(it.startDate) }.getOrNull() }
        val confirmed = alertDates.count { a -> a !in noDates && starts.any { !it.isBefore(a.minusDays(1)) && !it.isAfter(a.plusDays(CONFIRM_DAYS)) } }
        val falseAlarms = alertDates.count { it in noDates }
        val answered = confirmed + falseAlarms
        val missed = starts.count { s -> alertDates.none { a -> !a.isAfter(s) && !a.isBefore(s.minusDays(LOOKBACK_DAYS)) } }
        return when {
            answered >= MIN_ANSWERS && falseAlarms.toDouble() / answered >= FALSE_SHARE -> Z_LESS_SENSITIVE
            missed >= MIN_MISSED -> Z_MORE_SENSITIVE
            else -> Z_DEFAULT
        }
    }

    fun parseDates(s: String): Set<LocalDate> = s.split(',').mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }.toSet()
    fun formatDates(d: Set<LocalDate>): String = d.sorted().joinToString(",")
}

/** Finestra della notte per leggere respirazione, temperatura e SpO2: solo dentro la sessione di sonno, mai la media del giorno. */
object NightWindow {
    /** La frequenza respiratoria arriva come un solo valore per notte, segnato al risveglio: può cadere sulla fine o poco dopo. */
    const val AFTER_WAKE_H = 3L

    fun afterWake(end: java.time.Instant): java.time.Instant = end.plus(java.time.Duration.ofHours(AFTER_WAKE_H))

    /** Le misure dentro la notte; solo se non ce n'è nessuna, quelle scritte al risveglio (fino a [AFTER_WAKE_H] ore dopo). */
    fun <T> nightOrWake(items: List<T>, time: (T) -> java.time.Instant, start: java.time.Instant, end: java.time.Instant): List<T> =
        items.filter { time(it) >= start && time(it) <= end }
            .ifEmpty { items.filter { time(it) > end && time(it) <= afterWake(end) } }

    fun of(sleep: SleepSummary?): Pair<java.time.Instant, java.time.Instant>? =
        sleep?.takeIf { it.end.isAfter(it.start) }?.let { it.start to it.end }
}
