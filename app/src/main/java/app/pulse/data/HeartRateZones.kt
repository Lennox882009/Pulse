package app.pulse.data

import java.time.Instant

/**
 * Zone cardio, una sola definizione per sforzo (TRIMP) e dettaglio allenamento.
 * Indice 0 = sotto il 50 % della FC massima (non conta); 1..5 = 50-60, 60-70, 70-80, 80-90, 90 % e oltre.
 * Il peso di Edwards di ogni zona è il suo indice.
 */
object HeartRateZones {
    /** Campioni di battito dentro [start, end] (estremi compresi): per i pesi l'intervallo è quello della seduta di Hevy. */
    fun clip(samples: List<Pair<java.time.Instant, Int>>, start: java.time.Instant, end: java.time.Instant): List<Pair<java.time.Instant, Int>> =
        samples.filter { !it.first.isBefore(start) && !it.first.isAfter(end) }

    fun index(bpm: Int, maxHr: Int): Int {
        val pct = bpm.toDouble() / maxHr.coerceAtLeast(1)
        return when {
            pct < 0.5 -> 0
            pct < 0.6 -> 1
            pct < 0.7 -> 2
            pct < 0.8 -> 3
            pct < 0.9 -> 4
            else -> 5
        }
    }

    fun weight(index: Int): Double = index.toDouble()

    /** Ordina per tempo e scarta i campioni con lo stesso istante (due fonti che registrano lo stesso battito). */
    fun dedupe(samples: List<Pair<Instant, Int>>): List<Pair<Instant, Int>> =
        samples.sortedBy { it.first }.distinctBy { it.first }
}
