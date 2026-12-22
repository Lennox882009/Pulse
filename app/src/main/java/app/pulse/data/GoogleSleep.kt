package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant

/**
 * I dati di una notte che Google Health ha e Health Connect non passa: brevi risvegli e tempo per addormentarsi.
 * L'API non dà il punteggio del sonno di Google. Per ora questi valori si mostrano e basta.
 */
data class GoogleSleep(
    val start: Instant,
    val end: Instant,
    /** Nullo se la risposta non ha l'elenco: non si sa, che è diverso da zero. */
    val shortAwakenings: Int?,
    val shortAwakeningSec: Int,
    val minutesToFallAsleep: Int?,
    val minutesAfterWakeUp: Int?,
) {
    val shortAwakeningMin: Int get() = (shortAwakeningSec + 30) / 60

    fun toJson(): JSONObject = JSONObject().put("s", start.toEpochMilli()).put("e", end.toEpochMilli())
        .putOpt("n", shortAwakenings).put("sec", shortAwakeningSec).putOpt("fall", minutesToFallAsleep).putOpt("after", minutesAfterWakeUp)

    companion object {
        private fun JSONObject.intOrNull(key: String): Int? = if (has(key) && !isNull(key)) optString(key).toIntOrNull() else null

        private fun instant(o: JSONObject?, key: String): Instant? =
            o?.optString(key)?.takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it) }.getOrNull() }

        /** Una pagina di `dataPoints:reconcile` (o `list`): le voci senza intervallo valido si ignorano. */
        fun parse(page: JSONObject): List<GoogleSleep> {
            val points = page.optJSONArray("dataPoints") ?: return emptyList()
            return (0 until points.length()).mapNotNull { i ->
                val sleep = points.optJSONObject(i)?.optJSONObject("sleep") ?: return@mapNotNull null
                val interval = sleep.optJSONObject("interval")
                val start = instant(interval, "startTime") ?: return@mapNotNull null
                val end = instant(interval, "endTime") ?: return@mapNotNull null
                val brief = sleep.optJSONArray("shortAwakenings")
                val seconds = (0 until (brief?.length() ?: 0)).sumOf { k ->
                    val a = brief?.optJSONObject(k)
                    val from = instant(a, "startTime")
                    val to = instant(a, "endTime")
                    if (from != null && to != null) Duration.between(from, to).seconds.coerceAtLeast(0) else 0L
                }
                val summary = sleep.optJSONObject("summary")
                GoogleSleep(
                    start, end, brief?.length(), seconds.toInt(),
                    summary?.intOrNull("minutesToFallAsleep"), summary?.intOrNull("minutesAfterWakeUp"),
                )
            }
        }

        /** Solo i nomi dei campi della voce più recente: serve alla diagnostica, senza dati personali. */
        fun fieldNames(page: JSONObject): String {
            val sleep = page.optJSONArray("dataPoints")?.optJSONObject(0)?.optJSONObject("sleep") ?: return ""
            val summary = sleep.optJSONObject("summary")?.keys()?.asSequence()?.toList().orEmpty()
            return (sleep.keys().asSequence().toList() + summary.map { "summary.$it" }).sorted().joinToString(", ")
        }

        fun encode(list: List<GoogleSleep>): String = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()

        fun decode(s: String): List<GoogleSleep> = runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                GoogleSleep(
                    Instant.ofEpochMilli(o.getLong("s")), Instant.ofEpochMilli(o.getLong("e")),
                    o.intOrNull("n"), o.optInt("sec"), o.intOrNull("fall"), o.intOrNull("after"),
                )
            }
        }.getOrDefault(emptyList())

        /** La voce che si sovrappone di più alla notte [start]-[end]. */
        fun forNight(list: List<GoogleSleep>, start: Instant, end: Instant): GoogleSleep? =
            list.map { it to Duration.between(maxOf(it.start, start), minOf(it.end, end)).seconds }
                .filter { it.second > 0 }
                .maxByOrNull { it.second }?.first
    }
}
