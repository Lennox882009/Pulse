package app.pulse.data

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

class GoogleHealthException(message: String) : Exception(message)

/**
 * Lettura del sonno e, se l'utente lo attiva, dell'ossigeno nel sangue da Google Health API. L'accesso è gestito da Google Play services (client OAuth Android
 * riconosciuto da nome del pacchetto e firma): nessun segreto nell'app e nessun token salvato.
 */
object GoogleHealth {
    const val SCOPE = "https://www.googleapis.com/auth/googlehealth.sleep.readonly"
    /** Permesso separato: Google lo chiama «parametri di salute», Pulse ci legge solo l'ossigeno nel sangue. */
    const val SCOPE_SPO2 = "https://www.googleapis.com/auth/googlehealth.health_metrics_and_measurements.readonly"
    private const val URL_SPO2 = "https://health.googleapis.com/v4/users/me/dataTypes/oxygen-saturation/dataPoints:reconcile"
    private const val MAX_SPO2_PAGES = 60
    private const val URL_SLEEP = "https://health.googleapis.com/v4/users/me/dataTypes/sleep/dataPoints:reconcile"
    private const val MAX_PAGES = 4

    suspend fun authorize(context: Context, scope: String = SCOPE): AuthorizationResult = suspendCancellableCoroutine { c ->
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(scope))).build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { c.resume(it) }
            .addOnFailureListener { c.resumeWithException(it) }
    }

    fun resultFromIntent(context: Context, data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    fun errorText(e: Throwable): String = when {
        e is GoogleHealthException -> e.message.orEmpty()
        e is ApiException && e.statusCode == 10 ->
            "Google non riconosce l'app (errore 10): controlla nome del pacchetto e SHA-1 del client Android nella console."
        e is ApiException && e.statusCode == 16 -> "Accesso annullato (codice 16)."
        e is ApiException -> "Accesso non riuscito (codice ${e.statusCode}): ${e.message.orEmpty()}"
        else -> "Errore: ${e.message ?: e.javaClass.simpleName}"
    }

    data class Result(val nights: List<GoogleSleep>, val fields: String)

    /** Le sessioni di sonno finite tra [from] e [to], dalla più recente. */
    suspend fun sleep(token: String, from: Instant, to: Instant): Result = withContext(Dispatchers.IO) {
        val filter = "sleep.interval.end_time >= \"$from\" AND sleep.interval.end_time < \"$to\""
        val nights = mutableListOf<GoogleSleep>()
        var fields = ""
        var page: String? = null
        var pages = 0
        do {
            val url = "$URL_SLEEP?pageSize=25&filter=" + URLEncoder.encode(filter, "UTF-8") +
                (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val body = get(url, token)
            nights += GoogleSleep.parse(body)
            if (fields.isEmpty()) fields = GoogleSleep.fieldNames(body)
            page = body.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
        } while (page != null && pages < MAX_PAGES)
        Result(nights.sortedByDescending { it.end }, fields)
    }

    data class Spo2Result(val points: List<NightPoint>, val fields: String)

    /** Le misure di ossigeno nel sangue fatte tra [from] e [to]. */
    suspend fun spo2(token: String, from: Instant, to: Instant): Spo2Result = withContext(Dispatchers.IO) {
        val filter = "oxygen_saturation.sample_time.physical_time >= \"$from\" AND oxygen_saturation.sample_time.physical_time < \"$to\""
        val points = mutableListOf<NightPoint>()
        var fields = ""
        var page: String? = null
        var pages = 0
        do {
            val url = "$URL_SPO2?pageSize=1000&filter=" + URLEncoder.encode(filter, "UTF-8") +
                (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val body = get(url, token)
            points += GoogleSpo2.parse(body)
            if (fields.isEmpty()) fields = GoogleSpo2.fieldNames(body)
            page = body.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
        } while (page != null && pages < MAX_SPO2_PAGES)
        Spo2Result(points, fields)
    }

    private fun get(url: String, token: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            val code = try { conn.responseCode } catch (e: Exception) { throw GoogleHealthException("Rete assente") }
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code in 200..299) return runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text)
            throw GoogleHealthException("Google Health ha risposto con un errore ($code): $message")
        } finally {
            conn.disconnect()
        }
    }
}
