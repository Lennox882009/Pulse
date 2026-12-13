package app.pulse.data

import java.time.Duration
import java.time.Instant

/** Calcoli sui dati di un allenamento, senza dipendenze da Health Connect. */
object WorkoutStats {
    /**
     * Minuti passati in ognuna delle 5 zone (50-60, 60-70, 70-80, 80-90, oltre il 90 % della FC massima, come nello sforzo).
     * Sotto il 50 % non conta. Campioni distanti più di 5 minuti contano al massimo 5.
     */
    fun zoneMinutes(samples: List<Pair<Instant, Int>>, maxHr: Int): IntArray {
        val sec = DoubleArray(5)
        val s = HeartRateZones.dedupe(samples)
        for (i in s.indices) {
            val dt = if (i < s.lastIndex) Duration.between(s[i].first, s[i + 1].first).seconds.coerceIn(0L, 300L).toDouble() else 60.0
            val z = HeartRateZones.index(s[i].second, maxHr)
            if (z >= 1) sec[z - 1] += dt
        }
        return IntArray(5) { Math.round(sec[it] / 60.0).toInt() }
    }

    /** Passo medio in secondi al chilometro; null se manca la distanza. */
    fun paceSecPerKm(durationSec: Long, distanceM: Double?): Int? {
        if (distanceM == null || distanceM < 50.0 || durationSec <= 0) return null
        return Math.round(durationSec / (distanceM / 1000.0)).toInt()
    }

    fun paceText(secPerKm: Int): String = "%d:%02d /km".format(secPerKm / 60, secPerKm % 60)

    fun distanceText(m: Double): String = if (m >= 1000) "%.2f km".format(m / 1000.0) else "%.0f m".format(m)

    /** Riduce un percorso a non più di [max] punti, tenendo sempre il primo e l'ultimo. */
    fun <T> downsample(points: List<T>, max: Int): List<T> {
        if (points.size <= max || max < 2) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return (0 until max).map { points[Math.round(it * step).toInt()] }
    }

    /** Percorso come testo "lat,lon;lat,lon" (6 decimali) per salvarlo nel database. */
    fun encodeRoute(points: List<Pair<Double, Double>>): String =
        points.joinToString(";") { "%.6f,%.6f".format(java.util.Locale.US, it.first, it.second) }

    fun decodeRoute(text: String?): List<Pair<Double, Double>> =
        if (text.isNullOrBlank()) emptyList() else text.split(';').mapNotNull { p ->
            val v = p.split(',')
            val la = v.getOrNull(0)?.toDoubleOrNull()
            val lo = v.getOrNull(1)?.toDoubleOrNull()
            if (la != null && lo != null) la to lo else null
        }

    fun encodeZones(z: IntArray?): String = z?.joinToString(",") ?: ""
    fun decodeZones(t: String?): IntArray? = t?.takeIf { it.isNotBlank() }?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 5 }?.toIntArray()
}
