package app.pulse.notif

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/** Imposta (o toglie) il timer dell'app Orologio del telefono, così suona anche fuori da Pulse. */
object PhoneTimer {
    fun set(context: Context, seconds: Int, label: String): Boolean {
        if (seconds <= 0) return false
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtMost(86_399))
            .putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(i) }.isSuccess
    }

    /** Meglio fatto: non tutte le app Orologio supportano la rimozione. */
    fun dismiss(context: Context): Boolean {
        val i = Intent(AlarmClock.ACTION_DISMISS_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(i) }.isSuccess
    }
}
