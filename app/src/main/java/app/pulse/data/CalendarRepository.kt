package app.pulse.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CalendarEvent(
    val title: String,
    val startMillis: Long,
    val allDay: Boolean,
    val endMillis: Long = startMillis,
    val calendarName: String = "",
)

/** Un calendario presente sul telefono (di un account Google o altro). */
data class DeviceCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val color: Int,
    /** Si può creare eventi al suo interno (non è di sola lettura). */
    val writable: Boolean,
)

/** Legge il calendario del telefono, solo dai calendari scelti dall'utente. */
class CalendarRepository(context: Context) {
    private val appContext = context.applicationContext

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Tutti i calendari sincronizzati sul telefono, raggruppabili per account. */
    suspend fun calendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        val out = mutableListOf<DeviceCalendar>()
        appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.CALENDAR_COLOR, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL),
            "${CalendarContract.Calendars.SYNC_EVENTS} = 1",
            null,
            "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { cur ->
            while (cur.moveToNext()) {
                out += DeviceCalendar(
                    id = cur.getLong(0),
                    account = cur.getString(1).orEmpty(),
                    name = cur.getString(2)?.takeIf { it.isNotBlank() } ?: "Calendario",
                    color = cur.getInt(3),
                    writable = cur.getInt(4) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                )
            }
        }
        out
    }

    /** Eventi tra [from] e [to]; [ids] null = tutti i calendari, insieme vuoto = nessuno. */
    suspend fun events(from: Long, to: Long, ids: Set<Long>?, limit: Int): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) throw SecurityException("Concedi a Pulse il permesso di leggere il calendario.")
        if (ids != null && ids.isEmpty()) return@withContext emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(from.toString())
            .appendPath(to.toString())
            .build()
        val selection = ids?.joinToString(",", prefix = "${CalendarContract.Instances.CALENDAR_ID} IN (", postfix = ")")
        val events = mutableListOf<CalendarEvent>()
        appContext.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_DISPLAY_NAME),
            selection,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cur ->
            while (cur.moveToNext() && events.size < limit) {
                events += CalendarEvent(
                    title = cur.getString(0)?.takeIf(String::isNotBlank) ?: "Evento",
                    startMillis = cur.getLong(1),
                    endMillis = cur.getLong(2),
                    allDay = cur.getInt(3) != 0,
                    calendarName = cur.getString(4).orEmpty(),
                )
            }
        }
        events
    }

    suspend fun upcomingEvents(ids: Set<Long>?): List<CalendarEvent> {
        val start = System.currentTimeMillis()
        return events(start, start + 24L * 60 * 60 * 1000, ids, 10)
    }
}

/** Una richiesta del Coach di leggere un periodo del calendario. */
data class CalendarRequest(val from: LocalDate, val to: LocalDate, val cleaned: String)

/** Testi per il Coach: l'agenda in righe e la richiesta di leggere altri giorni. */
object CalendarAgenda {
    const val MAX_DAYS = 120
    private val tag = Regex("""\[\[LEGGI_CALENDARIO\s*(\{[^\]]*\})?\s*\]\]""")
    private val dayFmt = DateTimeFormatter.ofPattern("EEE dd/MM", Locale.ITALIAN)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)

    /** Una riga per giorno, per esempio "ven 11/12: 18:00-19:30 Basket (Personale); tutto il giorno Ferie". */
    fun format(events: List<CalendarEvent>, zone: ZoneId = ZoneId.systemDefault()): String {
        if (events.isEmpty()) return ""
        return events.sortedBy { it.startMillis }
            .groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }
            .entries.sortedBy { it.key }
            .joinToString("\n") { (day, list) ->
                "- ${dayFmt.format(day)}: " + list.joinToString("; ") { e ->
                    val when_ = if (e.allDay) "tutto il giorno" else {
                        val s = Instant.ofEpochMilli(e.startMillis).atZone(zone)
                        val end = Instant.ofEpochMilli(e.endMillis).atZone(zone)
                        timeFmt.format(s) + (if (e.endMillis > e.startMillis) "-" + timeFmt.format(end) else "")
                    }
                    "$when_ ${e.title}" + (if (e.calendarName.isNotBlank()) " (${e.calendarName})" else "")
                }
            }
    }

    /** Date richieste; mancanti → da oggi per 7 giorni; invertite → rimesse in ordine; limitate a [MAX_DAYS]. */
    fun range(da: String?, a: String?, today: LocalDate): Pair<LocalDate, LocalDate> {
        val from = da?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        val to = a?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: from.plusDays(7)
        val (lo, hi) = if (to.isBefore(from)) to to from else from to to
        return lo to (if (hi.isAfter(lo.plusDays(MAX_DAYS.toLong()))) lo.plusDays(MAX_DAYS.toLong()) else hi)
    }

    /** Cerca nel messaggio del Coach la richiesta [[LEGGI_CALENDARIO {...}]] e restituisce il testo senza di essa. */
    fun findRequest(text: String, today: LocalDate): CalendarRequest? {
        val m = tag.find(text) ?: return null
        val json = m.groupValues[1]
        val obj = runCatching { org.json.JSONObject(json) }.getOrNull()
        val (from, to) = range(obj?.optString("da"), obj?.optString("a"), today)
        return CalendarRequest(from, to, text.replace(tag, "").trim())
    }
}
