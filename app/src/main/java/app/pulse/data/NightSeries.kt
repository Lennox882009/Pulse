package app.pulse.data

import java.time.Instant

enum class NightSignal(val label: String, val unit: String, val min: Double, val max: Double) {
    HR("FC", "bpm", 30.0, 220.0),
    HRV("HRV", "ms", 5.0, 300.0),
    RESP("FR", "giri/min", 6.0, 40.0),
    SPO2("SpO2", "%", 70.0, 100.0),
}

data class NightPoint(val time: Instant, val value: Double)

/** Le misure di una notte, per segnale, in ordine di tempo; un segnale senza misure ha lista vuota. */
data class NightSeries(val points: Map<NightSignal, List<NightPoint>>) {
    fun of(s: NightSignal): List<NightPoint> = points[s].orEmpty()

    companion object {
        val EMPTY = NightSeries(emptyMap())

        /** Tiene solo le misure dentro la notte e nell'intervallo plausibile del segnale, in ordine di tempo. */
        fun clean(signal: NightSignal, raw: List<NightPoint>, start: Instant, end: Instant): List<NightPoint> =
            raw.filter { !it.time.isBefore(start) && !it.time.isAfter(end) && it.value in signal.min..signal.max }.sortedBy { it.time }

        /** Al massimo [max] punti, scegliendone uno ogni tanti; primo e ultimo restano. */
        fun downsample(points: List<NightPoint>, max: Int = 240): List<NightPoint> {
            if (points.size <= max || max < 2) return points
            val step = (points.size - 1).toDouble() / (max - 1)
            return (0 until max).map { points[Math.round(it * step).toInt()] }.distinct()
        }

        fun mean(points: List<NightPoint>): Double? = if (points.isEmpty()) null else points.sumOf { it.value } / points.size
    }
}
