package app.pulse.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/** [open] = "tutto lo storico": non si sa quanti giorni sono, quindi niente percentuale. */
data class ImportProgress(val doneDays: Int, val totalDays: Int, val open: Boolean = false) {
    val fraction: Float get() = if (open) 0f else if (totalDays == 0) 1f else doneDays.toFloat() / totalDays
}

/**
 * Importa lo storico di Health Connect a blocchi, dal giorno più recente al più vecchio.
 * Dopo ogni blocco salva e memorizza dove è arrivato, quindi si può interrompere e riprendere.
 * Una volta arrivata in fondo non riparte da sola: altrimenti, con «tutto lo storico», ogni ripresa risalirebbe
 * di altri mesi vuoti.
 */
class HistoryImporter(
    context: Context,
    private val repo: HealthRepository,
    private val prefs: Prefs,
) {
    private val history = HealthHistoryStore(context)
    private val sleepHistory = SleepHistoryStore(context)

    suspend fun run(onProgress: (ImportProgress) -> Unit) {
        if (prefs.historyImportDone) return
        val days = prefs.historyImportDays
        val all = days == HistoryImport.ALL
        val newest = LocalDate.now(ZoneId.systemDefault()).minusDays(1)
        val oldest = if (all) null else newest.minusDays((days - 1).toLong())
        var cursor = prefs.historyOldestDone?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.takeIf { !it.isAfter(newest) }
            ?.minusDays(1) ?: newest
        onProgress(ImportProgress(plan(newest, cursor), days, open = all))
        var emptyStreak = 0
        while (oldest == null || !cursor.isBefore(oldest)) {
            val blockFirst = if (oldest == null) cursor.minusDays((BLOCK_DAYS - 1).toLong()) else maxOf(oldest, cursor.minusDays((BLOCK_DAYS - 1).toLong()))
            val block = repo.loadBlock(prefs, blockFirst, cursor)
            for ((date, metrics) in block) {
                history.saveSnapshot(date, metrics, pruneWorkouts = false)
                sleepHistory.save(
                    listOfNotNull(metrics.sleep?.let { date to it.asleepMin }),
                    setOfNotNull(date.takeIf { metrics.sleep == null && metrics.napMin > 0 }),
                )
            }
            prefs.historyOldestDone = blockFirst.toString()
            cursor = blockFirst.minusDays(1)
            onProgress(ImportProgress(plan(newest, cursor), days, open = all))
            if (all) {
                // Dal più recente al più vecchio: i giorni vuoti di fila dicono che sono finiti i dati.
                for ((_, m) in block.sortedByDescending { it.first }) {
                    emptyStreak = if (HistoryImport.isEmptyDay(m)) emptyStreak + 1 else 0
                }
                if (emptyStreak >= HistoryImport.EMPTY_STREAK_STOP) break
            }
        }
        val first = history.deleteLeadingEmptyDays()
        prefs.historyImportDone = true
        if (all) {
            val found = first?.let { java.time.temporal.ChronoUnit.DAYS.between(it, newest).toInt() + 1 } ?: 0
            onProgress(ImportProgress(found.coerceAtLeast(0), days, open = true))
        }
    }

    private fun plan(newest: LocalDate, cursor: LocalDate): Int =
        (java.time.temporal.ChronoUnit.DAYS.between(cursor, newest)).toInt().coerceAtLeast(0)

    companion object {
        const val BLOCK_DAYS = 7
    }
}
