package app.pulse.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

data class ImportProgress(val doneDays: Int, val totalDays: Int) {
    val fraction: Float get() = if (totalDays == 0) 1f else doneDays.toFloat() / totalDays
}

/**
 * Importa lo storico di Health Connect a blocchi, dal giorno più recente al più vecchio.
 * Dopo ogni blocco salva e memorizza dove è arrivato, quindi si può interrompere e riprendere.
 */
class HistoryImporter(
    context: Context,
    private val repo: HealthRepository,
    private val prefs: Prefs,
) {
    private val history = HealthHistoryStore(context)
    private val sleepHistory = SleepHistoryStore(context)

    suspend fun run(onProgress: (ImportProgress) -> Unit) {
        val days = prefs.historyImportDays
        val newest = LocalDate.now(ZoneId.systemDefault()).minusDays(1)
        val oldest = newest.minusDays((days - 1).toLong())
        var cursor = prefs.historyOldestDone?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.takeIf { !it.isAfter(newest) }
            ?.minusDays(1) ?: newest
        onProgress(ImportProgress(plan(newest, cursor), days))
        while (!cursor.isBefore(oldest)) {
            val blockFirst = maxOf(oldest, cursor.minusDays((BLOCK_DAYS - 1).toLong()))
            for ((date, metrics) in repo.loadBlock(prefs, blockFirst, cursor)) {
                history.saveSnapshot(date, metrics, pruneWorkouts = false)
                metrics.sleep?.let { sleepHistory.save(listOf(date to it.asleepMin)) }
            }
            prefs.historyOldestDone = blockFirst.toString()
            cursor = blockFirst.minusDays(1)
            onProgress(ImportProgress(plan(newest, cursor), days))
        }
    }

    private fun plan(newest: LocalDate, cursor: LocalDate): Int =
        (java.time.temporal.ChronoUnit.DAYS.between(cursor, newest)).toInt().coerceAtLeast(0)

    companion object {
        const val BLOCK_DAYS = 7
    }
}
