package app.pulse.notif

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.pulse.MainActivity
import app.pulse.R
import app.pulse.data.CalendarRepository
import app.pulse.data.CalendarWorkouts
import app.pulse.data.HcKind
import app.pulse.data.HealthWriter
import app.pulse.data.Prefs
import app.pulse.data.WorkoutItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Registra da solo gli allenamenti del calendario quando finiscono e avvisa, con la possibilità di annullare. */
object CalendarAuto {
    private const val PREFS = "pulse_calauto"
    private const val ID_BASE = 7100

    suspend fun run(context: Context, workouts: List<WorkoutItem>): Int {
        val prefs = Prefs(context)
        if (!prefs.calendarAuto || !prefs.calendarEnabled) return 0
        val cal = CalendarRepository(context)
        if (!cal.hasReadPermission()) return 0
        val writer = HealthWriter(context)
        if (!writer.hasPermission(HcKind.WORKOUT)) return 0
        val now = Instant.now()
        val events = cal.events(now.minus(Duration.ofHours(CalendarWorkouts.MAX_AGE_HOURS + 1)).toEpochMilli(), now.toEpochMilli(), prefs.calendarReadIds, 60)
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val done = (sp.getStringSet("done", null) ?: emptySet()).toMutableSet()
        val todo = CalendarWorkouts.toRegister(events, CalendarWorkouts.parseKeywords(prefs.calendarKeywords), now, done, workouts, exclude = CalendarWorkouts.parseExclude(prefs.calendarExclude))
        var n = 0
        for (c in todo) {
            val clientId = try {
                writer.writeWorkout(c.title, HealthWriter.typeFor(c.sport.takeIf { it != "allenamento" && it != "workout" } ?: c.title), c.start, c.end, "Registrato da Pulse dal calendario")
            } catch (_: Exception) { continue }
            done += c.key
            sp.edit().putStringSet("done", done.toList().takeLast(200).toSet()).apply()
            n++
            notifyDone(context, prefs, c.title, Duration.between(c.start, c.end).toMinutes().toInt(), clientId, ID_BASE + (c.key.hashCode() and 0xff))
        }
        return n
    }

    private fun notifyDone(context: Context, prefs: Prefs, title: String, minutes: Int, clientId: String, id: Int) {
        if (!Notifier.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        Notifier.ensureChannel(context)
        val undo = PendingIntent.getBroadcast(
            context, id,
            Intent(context, CalendarUndoReceiver::class.java).setAction("app.pulse.CAL_UNDO.$clientId")
                .putExtra("clientId", clientId).putExtra("notif", id).putExtra("title", title),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, Notifier.CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Ho registrato $title")
            .setContentText("${CalendarWorkouts.durationText(minutes)} · dal tuo calendario")
            .addAction(0, "Annulla", undo)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, n) }
    }
}

/** Tocco su "Annulla": toglie l'allenamento registrato dal calendario. */
class CalendarUndoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val clientId = intent.getStringExtra("clientId") ?: return
        val notif = intent.getIntExtra("notif", 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { HealthWriter(context.applicationContext).deleteWorkoutByClientId(clientId) }
            } finally {
                context.getSystemService(NotificationManager::class.java).cancel(notif)
                pending.finish()
            }
        }
    }
}
