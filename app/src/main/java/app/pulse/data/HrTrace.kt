package app.pulse.data

import java.time.Instant

/** Riduce i battiti di un allenamento a pochi punti da disegnare, senza inventare dove mancano dati. */
object HrTrace {
    /** Posizione nell'allenamento (0..1) e battito medio di quel tratto. */
    data class Point(val x: Float, val bpm: Float)

    fun points(samples: List<Pair<Instant, Int>>, start: Instant, end: Instant, buckets: Int = 60): List<Point> {
        val length = end.toEpochMilli() - start.toEpochMilli()
        if (length <= 0 || buckets <= 0) return emptyList()
        return samples
            .filter { !it.first.isBefore(start) && !it.first.isAfter(end) }
            .groupBy { ((it.first.toEpochMilli() - start.toEpochMilli()) * buckets / length).toInt().coerceAtMost(buckets - 1) }
            .toSortedMap()
            .map { (_, group) ->
                val t = group.map { it.first.toEpochMilli() - start.toEpochMilli() }.average()
                Point((t / length).toFloat(), group.map { it.second }.average().toFloat())
            }
    }
}
