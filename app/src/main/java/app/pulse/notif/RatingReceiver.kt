package app.pulse.notif

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.pulse.data.MorningRating
import app.pulse.data.RatingStore
import app.pulse.data.WorkoutRating
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Riceve il tocco su uno dei cinque tasti della notifica e salva il voto. */
class RatingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val rating = intent.getIntExtra(EXTRA_RATING, 0)
        if (rating !in 1..5) return
        val kind = intent.getStringExtra(EXTRA_KIND) ?: return
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val notif = intent.getIntExtra(EXTRA_NOTIF, 0)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val strain = intent.getDoubleExtra(EXTRA_STRAIN, 0.0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = RatingStore(context.applicationContext)
                if (kind == KIND_WORKOUT) {
                    store.rateWorkout(WorkoutRating(id, rating, "", strain, title, System.currentTimeMillis()))
                } else {
                    store.rateMorning(MorningRating(id, rating, "", null))
                }
                // Conferma visibile: il voto si illumina di bianco, poi la notifica sparisce.
                Notifier.showConfirmed(context.applicationContext, notif, intent.getStringExtra(EXTRA_NTITLE).orEmpty(), intent.getStringExtra(EXTRA_NTEXT).orEmpty(), rating)
                delay(1200)
                context.getSystemService(NotificationManager::class.java).cancel(notif)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val KIND_WORKOUT = "workout"
        const val KIND_MORNING = "morning"
        const val EXTRA_KIND = "kind"
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_STRAIN = "strain"
        const val EXTRA_RATING = "rating"
        const val EXTRA_NOTIF = "notif"
        const val EXTRA_NTITLE = "ntitle"
        const val EXTRA_NTEXT = "ntext"
    }
}
