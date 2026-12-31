package app.pulse.data

import java.time.Instant
import java.time.LocalDate

/**
 * HRV notturna. Il Fitbit Air produce una sola misura di HRV (RMSSD) per notte, sul sonno più lungo di almeno 3 ore:
 * senza quel sonno il valore del giorno **non esiste**. Non si stima, non si ripete quello del giorno prima e non si
 * ripiega su misure fatte di giorno; il giorno senza HRV non entra nella baseline.
 */
object HrvNights {
    const val MIN_SLEEP_MIN = 180
    const val RETRO_SYNC_DAYS = 7L

    /**
     * Media delle misure dentro il sonno (istante del risveglio compreso), solo se il sonno è di almeno 3 ore. Se nel
     * sonno non ce n'è nessuna valgono quelle scritte al risveglio, come per la respirazione ([NightWindow.nightOrWake]).
     */
    fun night(records: List<Pair<Instant, Double>>, sleep: SleepSummary?): Double? {
        if (sleep == null || sleep.asleepMin < MIN_SLEEP_MIN) return null
        val v = NightWindow.nightOrWake(records.filter { it.second > 0 }, { it.first }, sleep.start, sleep.end).map { it.second }
        return if (v.isEmpty()) null else v.average()
    }

    /** HRV per giorno di risveglio: solo i giorni con un sonno valido. */
    fun byDay(records: List<Pair<Instant, Double>>, sleepByDay: Map<LocalDate, SleepSummary>): Map<LocalDate, Double> =
        sleepByDay.mapNotNull { (d, s) -> night(records, s)?.let { d to it } }.toMap()

    const val MISSING_TEXT = "HRV: dati non ancora sufficienti (serve un sonno di almeno 3 ore con HRV). Il Recupero usa solo frequenza a riposo e sonno."
}
