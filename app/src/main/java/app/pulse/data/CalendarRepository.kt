package app.pulse.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CalendarEvent(
    val title: String,
    val startMillis: Long,
    val allDay: Boolean,
)

/** Reads the next 24 hours from the device calendar. It never writes or uploads events. */
class CalendarRepository(context: Context) {
    private val appContext = context.applicationContext

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun upcomingEvents(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) throw SecurityException("Concedi a Pulse il permesso di leggere il calendario.")
        val start = System.currentTimeMillis()
        val end = start + 24L * 60 * 60 * 1000
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.toString())
            .appendPath(end.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
        )
        val events = mutableListOf<CalendarEvent>()
        appContext.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val beginIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            while (cursor.moveToNext() && events.size < 10) {
                events += CalendarEvent(
                    title = cursor.getString(titleIndex)?.takeIf(String::isNotBlank) ?: "Evento",
                    startMillis = cursor.getLong(beginIndex),
                    allDay = cursor.getInt(allDayIndex) != 0,
                )
            }
        }
        events
    }
}
