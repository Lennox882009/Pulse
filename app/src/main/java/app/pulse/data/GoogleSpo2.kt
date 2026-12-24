package app.pulse.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.Instant

/**
 * L'ossigeno nel sangue letto da Google Health, per le notti in cui Health Connect non ha misure.
 * Si tiene solo l'ultima lettura (14 giorni) in un file privato escluso dai backup di Android.
 */
object GoogleSpo2 {
    private const val FILE = "google_spo2.txt"

    /** Una pagina di `dataPoints:reconcile`: le voci senza ora o con valori impossibili si ignorano. */
    fun parse(page: JSONObject): List<NightPoint> {
        val points = page.optJSONArray("dataPoints") ?: return emptyList()
        return (0 until points.length()).mapNotNull { i ->
            val o = points.optJSONObject(i)?.optJSONObject("oxygenSaturation") ?: return@mapNotNull null
            val time = o.optJSONObject("sampleTime")?.optString("physicalTime")?.takeIf { it.isNotBlank() }
                ?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
            val value = o.optDouble("percentage")
            if (value.isNaN() || value <= 0.0 || value > 100.0) null else NightPoint(time, value)
        }
    }

    /** Solo i nomi dei campi della prima voce: serve alla diagnostica, senza dati personali. */
    fun fieldNames(page: JSONObject): String {
        val point = page.optJSONArray("dataPoints")?.optJSONObject(0) ?: return ""
        val o = point.optJSONObject("oxygenSaturation") ?: return point.keys().asSequence().sorted().joinToString(", ")
        val time = o.optJSONObject("sampleTime")?.keys()?.asSequence()?.toList().orEmpty()
        return (o.keys().asSequence().toList() + time.map { "sampleTime.$it" }).sorted().joinToString(", ")
    }

    fun encode(points: List<NightPoint>): String =
        points.sortedBy { it.time }.joinToString("\n") { "${it.time.epochSecond};${it.value}" }

    fun decode(text: String): List<NightPoint> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(';')
        val time = parts.getOrNull(0)?.toLongOrNull()
        val value = parts.getOrNull(1)?.toDoubleOrNull()
        if (time == null || value == null) null else NightPoint(Instant.ofEpochSecond(time), value)
    }.toList()

    fun between(points: List<NightPoint>, start: Instant, end: Instant): List<NightPoint> =
        points.filter { !it.time.isBefore(start) && !it.time.isAfter(end) }

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE)

    private fun all(context: Context): List<NightPoint> =
        runCatching { decode(file(context).readText()) }.getOrDefault(emptyList())

    fun load(context: Context, start: Instant, end: Instant): List<NightPoint> = between(all(context), start, end)

    /** Sostituisce l'ultima lettura; true se è arrivata una misura più recente di quelle che c'erano. */
    fun save(context: Context, points: List<NightPoint>): Boolean {
        val before = all(context).maxOfOrNull { it.time }
        file(context).writeText(encode(points))
        return points.maxOfOrNull { it.time } != before
    }

    fun clear(context: Context) {
        file(context).delete()
    }
}
