package app.pulse.notif

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.pulse.MainActivity
import app.pulse.R
import app.pulse.data.CoachStyle
import app.pulse.data.Prefs
import app.pulse.data.QuietHours
import app.pulse.data.RatingStore
import app.pulse.data.WorkoutItem
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Notifiche con i cinque tasti di voto: dopo un allenamento e la domanda del mattino. */
object Notifier {
    const val CHANNEL = "pulse-ratings"
    const val MORNING_ID = 7001
    private const val MIN_AFTER_END_MIN = 10L
    private const val MAX_AGE_HOURS = 12L
    private const val MORNING_LATEST_HOUR = 14

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Voti e calibrazione", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Ti chiede com'è andato un allenamento e come ti senti al mattino"
                },
            )
        }
    }

    private fun nowMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    private fun quiet(prefs: Prefs) = QuietHours.isQuiet(nowMinute(), prefs.quietStartMinute, prefs.quietEndMinute)

    /** Apre la pagina Feedback. L'azione tiene questo PendingIntent distinto dagli altri con lo stesso numero. */
    private fun openFeedback(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).setAction("app.pulse.OPEN_FEEDBACK")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN_FEEDBACK, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Lo stato dei muscoli calcolato in background, con gli stessi dati dell'app. */
    private suspend fun muscleReport(
        context: Context, prefs: Prefs, hevy: app.pulse.data.HevyRepository, workouts: List<WorkoutItem>,
        blocked: Map<String, List<String>>, sessions: List<app.pulse.data.RecoverySession> = emptyList(),
    ): app.pulse.data.BodyReport? = runCatching {
        val now = System.currentTimeMillis()
        val votes = RatingStore(context).observeWorkout().first().associate { it.workoutId to it.rating }
        val personal = if (prefs.calibrationV2Active) {
            app.pulse.data.DomsInfo.factors(sickDays(context).healthyDoms(app.pulse.data.FeedbackRepository(context).domsAnswers()), now)
        } else emptyMap()
        app.pulse.data.MuscleRecovery.build(
            hevy.workouts(), hevy.templates(), workouts, app.pulse.data.MuscleRecovery.overridesFromJson(prefs.muscleOverrides),
            prefs.hiddenWorkouts, now, blocked, sessions, votes, personal,
        ).first
    }.getOrNull()

    private suspend fun sickDays(context: Context) = app.pulse.data.SickDays(
        runCatching { app.pulse.data.HealthIssueRepository(context).all() }.getOrDefault(emptyList()),
    )

    private const val DOMS_ID = 7013

    /** Dolore muscolare: una notifica per fascia (mattina, sera) che apre la pagina Feedback. */
    suspend fun checkDoms(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.notifyDoms || !canNotify(context) || quiet(prefs)) return
        val now = System.currentTimeMillis()
        val hevy = app.pulse.data.HevyRepository(context, prefs, app.pulse.data.HealthRepository(context))
        val archive = runCatching { app.pulse.data.HealthHistoryStore(context).allWorkoutItems() }.getOrDefault(emptyList())
        val votes = RatingStore(context).observeWorkout().first().associate { it.workoutId to it.rating }
        val loads = app.pulse.data.MuscleRecovery.loadsFor(
            hevy.workouts(), hevy.templates(), archive, app.pulse.data.MuscleRecovery.overridesFromJson(prefs.muscleOverrides),
            prefs.hiddenWorkouts, now, votes,
        ).first
        val blocked = app.pulse.data.MuscleRecovery.blockedFrom(app.pulse.data.HealthIssueRepository(context).all(), LocalDate.now()).keys
        val items = app.pulse.data.FeedbackRepository(context).syncDoms(loads, blocked, prefs.morningMinute, prefs.diaryMinute, now)
        if (items.isEmpty()) return
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val slot = app.pulse.data.FeedbackQueue.domsSlot(now, prefs.morningMinute, prefs.diaryMinute, java.time.ZoneId.systemDefault()).startMs
        if (sp.getLong("domsSlot", 0L) == slot) return
        sp.edit().putLong("domsSlot", slot).apply()
        ensureChannel(context)
        val names = items.map { app.pulse.data.Hevy.muscleName(it.category.removePrefix("MUSCOLO:")).lowercase() }.distinct().joinToString(", ")
        val text = "$names: tocca per segnare il dolore da 0 a 5."
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Muscoli indolenziti?")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openFeedback(context, DOMS_ID))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(DOMS_ID, n) }
    }

    private fun build(
        context: Context,
        id: Int,
        title: String,
        text: String,
        kind: String,
        refId: String,
        refTitle: String,
        strain: Double,
    ) {
        ensureChannel(context)
        val views = RemoteViews(context.packageName, R.layout.notif_rating).apply {
            setTextViewText(R.id.n_title, title)
            setTextViewText(R.id.n_text, text)
            val ids = intArrayOf(R.id.b1, R.id.b2, R.id.b3, R.id.b4, R.id.b5)
            ids.forEachIndexed { i, viewId ->
                val intent = Intent(context, RatingReceiver::class.java)
                    .setAction("app.pulse.RATE.$kind.$refId.${i + 1}")
                    .putExtra(RatingReceiver.EXTRA_KIND, kind)
                    .putExtra(RatingReceiver.EXTRA_ID, refId)
                    .putExtra(RatingReceiver.EXTRA_TITLE, refTitle)
                    .putExtra(RatingReceiver.EXTRA_STRAIN, strain)
                    .putExtra(RatingReceiver.EXTRA_RATING, i + 1)
                    .putExtra(RatingReceiver.EXTRA_NOTIF, id)
                    .putExtra(RatingReceiver.EXTRA_NTITLE, title)
                    .putExtra(RatingReceiver.EXTRA_NTEXT, text)
                setOnClickPendingIntent(
                    viewId,
                    PendingIntent.getBroadcast(context, id * 10 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
            }
        }
        val open = openFeedback(context, id)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    /** La notifica dopo il tocco: il numero scelto diventa bianco, gli altri neri, i tasti non rispondono più. */
    fun showConfirmed(context: Context, id: Int, title: String, text: String, selected: Int) {
        val views = RemoteViews(context.packageName, R.layout.notif_rating).apply {
            setTextViewText(R.id.n_title, title)
            setTextViewText(R.id.n_text, "Voto registrato: $selected")
            intArrayOf(R.id.b1, R.id.b2, R.id.b3, R.id.b4, R.id.b5).forEachIndexed { i, viewId ->
                val on = i + 1 == selected
                setInt(viewId, "setBackgroundResource", if (on) R.drawable.notif_btn_sel else R.drawable.notif_btn_off)
                setTextColor(viewId, if (on) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
                setOnClickPendingIntent(viewId, null)
            }
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("Voto registrato: $selected")
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    /** Allenamenti finiti da almeno 10 minuti (e da meno di 12 ore), non ancora votati né notificati. */
    suspend fun checkWorkouts(context: Context, workouts: List<WorkoutItem>) {
        val prefs = Prefs(context)
        if (!prefs.notifyWorkout || !canNotify(context) || quiet(prefs)) return
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val done = (sp.getStringSet("workouts", null) ?: emptySet()).toMutableSet()
        val rated = RatingStore(context).observeWorkout().first().map { it.workoutId }.toSet()
        val now = Instant.now()
        val sick = sickDays(context)
        var changed = false
        for (w in workouts) {
            if (w.id in done || w.id in rated || w.standardStrain < 1.0) continue
            if (sick.contains(w.end.toEpochMilli(), ZoneId.systemDefault())) continue
            if (w.end.isAfter(now.minusSeconds(MIN_AFTER_END_MIN * 60))) continue
            if (w.end.isBefore(now.minusSeconds(MAX_AGE_HOURS * 3600))) continue
            build(
                context, w.id.hashCode(), "Com'è andato ${w.title.lowercase()}?",
                "Sforzo ${"%.1f".format(w.standardStrain)} · da 1 (molto facile) a 5 (massimo sforzo)",
                RatingReceiver.KIND_WORKOUT, w.id, w.title, w.standardStrain,
            )
            done += w.id
            changed = true
        }
        if (changed) sp.edit().putStringSet("workouts", done.toList().takeLast(60).toSet()).apply()
    }

    /**
     * Sessioni finite da poco di cui non capisco il tipo: una notifica semplice ("Che allenamento era?").
     * La scelta si fa nell'app, nello Sport. Una sola notifica per sessione.
     */
    fun checkKinds(context: Context, workouts: List<WorkoutItem>) {
        val prefs = Prefs(context)
        val kinds = prefs.workoutKinds
        if (!prefs.notifyKinds || kinds.isEmpty() || !canNotify(context) || quiet(prefs)) return
        val rules = prefs.kindRules
        val assigned = prefs.kindAssign
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val asked = (sp.getStringSet("kindAsked", null) ?: emptySet()).toMutableSet()
        val now = Instant.now()
        val w = workouts.firstOrNull {
            it.id !in asked && it.id !in assigned && it.standardStrain >= 1.0 &&
                !it.end.isAfter(now.minusSeconds(MIN_AFTER_END_MIN * 60)) && !it.end.isBefore(now.minusSeconds(MAX_AGE_HOURS * 3600)) &&
                app.pulse.data.WorkoutKinds.infer(it, kinds, rules, assigned) == null
        } ?: return
        ensureChannel(context)
        val open = openFeedback(context, 7003)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Che allenamento era?")
            .setContentText("${w.title}: tocca per scegliere il tipo")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(7003, n) }
        asked += w.id
        sp.edit().putStringSet("kindAsked", asked.toList().takeLast(100).toSet()).apply()
    }

    private const val VERIFY_ID = 7004
    private const val DIARY_ID = 7005

    /**
     * Salute: a fine periodo un malanno passa "in verifica" e una notifica semplice (senza pulsanti) apre la sezione Malanni;
     * se l'utente non risponde si ripete ogni [Prefs.verifyHours] ore. Il malanno non si chiude mai da solo.
     * In più, una volta al giorno, il promemoria del diario del dolore. Nelle ore di silenzio non arriva nulla.
     */
    suspend fun checkHealth(context: Context) {
        val prefs = Prefs(context)
        val repo = app.pulse.data.HealthIssueRepository(context)
        val today = java.time.LocalDate.now()
        val now = System.currentTimeMillis()
        // Lo stato cambia anche se non si può notificare.
        var issues = repo.all()
        app.pulse.data.HealthRules.toVerify(issues, today).forEach { repo.save(it.copy(status = app.pulse.data.IssueStatus.PENDING, updatedAt = now)) }
        issues = repo.all()
        if (issues.none { it.status != app.pulse.data.IssueStatus.CLOSED } || !canNotify(context) || quiet(prefs)) return
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val open = PendingIntent.getActivity(
            context, 7004, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN_HEALTH, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val nm = context.getSystemService(NotificationManager::class.java)

        val pending = issues.filter { it.status == app.pulse.data.IssueStatus.PENDING }
        if (prefs.notifyHealthVerify && app.pulse.data.HealthRules.shouldRemindVerify(pending, sp.getLong("verifyLast", 0L), now, prefs.verifyHours)) {
            ensureChannel(context)
            val names = pending.joinToString(", ") { it.title }
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(if (pending.size == 1) "Come va ${pending[0].title}?" else "Come vanno i tuoi malanni?")
                .setContentText("Il periodo previsto è finito ($names): apri Pulse per dire se sei guarito o servono altri giorni.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Il periodo previsto è finito ($names): apri Pulse per dire se sei guarito o servono altri giorni."))
                .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
            runCatching { nm.notify(VERIFY_ID, n) }
            sp.edit().putLong("verifyLast", now).apply()
        }

        if (prefs.notifyHealthDiary) {
            val logged = mutableSetOf<Long>()
            for (i in issues) if (repo.logsOf(i.id).any { it.date == today.toString() }) logged += i.id
            val targets = app.pulse.data.HealthRules.diaryTargets(issues, logged, nowMinute(), prefs.diaryMinute, sp.getString("diaryLast", null), today)
            if (targets.isNotEmpty()) {
                ensureChannel(context)
                val names = targets.joinToString(", ") { it.title }
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Com'è oggi il dolore?")
                    .setContentText("$names: segna come va nel diario.")
                    .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
                runCatching { nm.notify(DIARY_ID, n) }
                sp.edit().putString("diaryLast", today.toString()).apply()
            }
        }
    }

    private const val RECOVERY_AFTER_ID = 7006
    private const val RECOVERY_EVENING_ID = 7007

    /**
     * Consigli di recupero tra i preferiti: subito dopo un allenamento (entro 90 minuti dalla fine, controllo ogni ~15 minuti)
     * e la sera all'ora scelta. Solo con almeno un preferito; nelle ore di silenzio non arriva nulla.
     */
    suspend fun checkRecovery(context: Context, workouts: List<WorkoutItem>, recovery: Int?) {
        val prefs = Prefs(context)
        if ((!prefs.notifyRecoveryAfter && !prefs.notifyRecoveryEvening) || !canNotify(context) || quiet(prefs)) return
        // Con la febbre in corso niente proposte di stretching o sessioni di recupero.
        if (sickDays(context).phase(LocalDate.now()) == app.pulse.data.SickPhase.ILL) return
        val favourites = app.pulse.data.RecoveryRules.cleanFavourites(prefs.recoveryFavourites, app.pulse.data.RecoveryRules.allTypes(prefs.recoveryCustomTypes))
        if (favourites.isEmpty()) return
        val repo = app.pulse.data.HealthIssueRepository(context)
        val sessions = repo.allSessions()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val nowMs = System.currentTimeMillis()
        val dueAfter = if (prefs.notifyRecoveryAfter)
            app.pulse.data.RecoveryNudges.afterWorkoutDue(workouts, nowMs, sp.getStringSet("recoveryAfter", null) ?: emptySet(), sessions)
        else emptyList()
        val eveningDue = prefs.notifyRecoveryEvening &&
            app.pulse.data.RecoveryNudges.eveningDue(
                nowMinute(), prefs.recoveryEveningMinute, sp.getString("recoveryEvening", null), today,
                sessions.any { java.time.Instant.ofEpochMilli(it.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today },
            )
        if (dueAfter.isEmpty() && !eveningDue) return

        val health = app.pulse.data.HealthRepository(context)
        val hevy = app.pulse.data.HevyRepository(context, prefs, health)
        val archive = runCatching { app.pulse.data.HealthHistoryStore(context).allWorkoutItems() }.getOrDefault(emptyList())
        val all = (workouts + archive.filter { a -> workouts.none { it.id == a.id } })
        val report = muscleReport(context, prefs, hevy, all, app.pulse.data.MuscleRecovery.blockedFrom(repo.all(), today), sessions)
        val open = PendingIntent.getActivity(
            context, RECOVERY_AFTER_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN_RECOVERY, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val nm = context.getSystemService(NotificationManager::class.java)
        ensureChannel(context)

        if (dueAfter.isNotEmpty()) {
            val w = dueAfter.last()
            app.pulse.data.RecoveryNudges.afterTip(favourites, report, w.id, today.dayOfYear)?.let { tip ->
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Recupero dopo ${w.title.lowercase()}")
                    .setContentText(tip.text).setStyle(NotificationCompat.BigTextStyle().bigText(tip.text))
                    .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
                runCatching { nm.notify(RECOVERY_AFTER_ID, n) }
            }
            val done = (sp.getStringSet("recoveryAfter", null) ?: emptySet()) + dueAfter.map { it.id }
            sp.edit().putStringSet("recoveryAfter", done.toList().takeLast(60).toSet()).apply()
        }
        if (eveningDue) {
            app.pulse.data.RecoveryNudges.eveningTip(favourites, report, today.dayOfYear)?.let { tip ->
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Un po' di recupero prima di dormire?")
                    .setContentText(tip.text).setStyle(NotificationCompat.BigTextStyle().bigText(tip.text))
                    .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
                runCatching { nm.notify(RECOVERY_EVENING_ID, n) }
            }
            sp.edit().putString("recoveryEvening", today.toString()).apply()
        }
    }

    private const val NUDGE_ID = 7002
    private const val NUDGE_CHANNEL = "pulse-nudge"
    private const val NUDGE_FIRST_MIN = 17 * 60 + 30
    private const val NUDGE_SECOND_MIN = 20 * 60
    private const val NUDGE_LAST_MIN = 21 * 60

    /**
     * Con il Coach "Duro" o "Spietato": se oggi non c'è ancora un allenamento, una spinta nel tardo pomeriggio
     * (due se è Spietato). Mai con Recupero basso: lì il Coach non ti spinge.
     */
    suspend fun checkNudge(context: Context, workouts: List<WorkoutItem>, recovery: Int?) {
        val prefs = Prefs(context)
        val level = prefs.coachIntensity
        if (!prefs.notifyNudge || level < CoachStyle.NUDGE_FROM || !canNotify(context) || quiet(prefs)) return
        if (app.pulse.data.PulseThresholds.isLow(recovery) || LocalDate.now() in sickDays(context)) return
        val zone = java.time.ZoneId.systemDefault()
        val today = LocalDate.now()
        if (workouts.any { it.standardStrain >= 1.0 && it.start.atZone(zone).toLocalDate() == today }) return
        val minute = nowMinute()
        if (minute < NUDGE_FIRST_MIN || minute >= NUDGE_LAST_MIN) return
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        val sent = if (sp.getString("nudgeDay", null) == today.toString()) sp.getInt("nudgeCount", 0) else 0
        val allowed = if (level >= CoachStyle.NUDGE_TWICE_FROM) 2 else 1
        if (sent >= allowed || (sent == 1 && minute < NUDGE_SECOND_MIN)) return
        sp.edit().putString("nudgeDay", today.toString()).putInt("nudgeCount", sent + 1).apply()
        val (title, text) = CoachStyle.nudgeText(level, second = sent == 1)
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(NUDGE_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(NUDGE_CHANNEL, "Spinta ad allenarti", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Il Coach ti ricorda di allenarti se oggi non l'hai ancora fatto"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, NUDGE_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, NUDGE_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NUDGE_ID, n) }
    }

    private const val BEDTIME_ID = 7012
    private const val BEDTIME_CHANNEL = "pulse-bedtime"

    /** Un'ora prima dell'ora consigliata per andare a letto (una volta a sera, fuori dalle ore di silenzio). */
    suspend fun checkBedtime(context: Context, lastWake: Instant?) {
        val prefs = Prefs(context)
        if (!prefs.notifyBedtime || !canNotify(context) || quiet(prefs)) return
        val today = LocalDate.now()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("bedtime", null) == today.toString()) return
        val minute = nowMinute()
        if (minute < 17 * 60) return
        val zone = java.time.ZoneId.systemDefault()
        val points = runCatching { app.pulse.data.HealthHistoryStore(context).observeDaily(14).first() }.getOrDefault(emptyList())
        val minutes = points.mapNotNull { p -> p.asleepMin?.takeIf { it > 0 }?.let { p.date to it } }.toMap()
        val target = (prefs.sleepTargetH * 60).toInt()
        val (debt, nights) = app.pulse.data.SleepPlanner.debt(minutes, today, target)
        if (nights == 0) return
        val first = runCatching {
            val cal = app.pulse.data.CalendarRepository(context)
            if (!prefs.calendarEnabled || !cal.hasReadPermission()) null
            else {
                val from = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                app.pulse.data.SleepPlanner.firstEventMinute(cal.events(from, from + 14L * 3_600_000, prefs.calendarReadIds, 20), zone)
            }
        }.getOrNull()
        val wake = lastWake?.atZone(zone)?.toLocalTime()?.let { it.hour * 60 + it.minute }
        val set = prefs.wakeSchedule.wakeFor(today.plusDays(1))
        val reason = if (prefs.wakeSchedule.isOverridden(today.plusDays(1))) "solo domani" else "programmata"
        val plan = app.pulse.data.SleepPlanner.plan(debt, nights, target, wake, first, set, reason)
        // Si avvisa un'ora prima, ma mai prima delle 17 e al più tardi alle 23 (con la sveglia tardi il letto passa la mezzanotte).
        val bed = if (plan.bedtimeMin < 12 * 60) plan.bedtimeMin + 1440 else plan.bedtimeMin
        val at = (bed - 60).coerceIn(17 * 60, 23 * 60)
        if (minute < at || minute >= minOf(at + 120, 1439)) return
        sp.edit().putString("bedtime", today.toString()).apply()
        val title = "A letto entro le ${app.pulse.data.SleepPlanner.fmt(plan.bedtimeMin)}"
        val text = "Sveglia alle ${app.pulse.data.SleepPlanner.fmt(plan.wakeMin)} (${plan.wakeReason}), dormi ${app.pulse.data.SleepPlanner.debtText(plan.needMin)}" +
            (if (plan.debtMin > 0) ". Debito di sonno: ${app.pulse.data.SleepPlanner.debtText(plan.debtMin)}." else ".")
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(BEDTIME_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(BEDTIME_CHANNEL, "Ora di andare a letto", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "La sera, a che ora andare a letto per dormire quanto ti serve"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, BEDTIME_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, BEDTIME_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(BEDTIME_ID, n) }
    }

    private const val ADVICE_ID = 7011
    private const val ADVICE_CHANNEL = "pulse-advice"

    /** Consiglio per oggi: una volta al giorno dopo l'ora del mattino, se oggi non ti sei ancora allenato. */
    suspend fun checkAdvice(context: Context, workouts: List<WorkoutItem>, recovery: Int?, sleepMin: Int?) {
        val prefs = Prefs(context)
        if (!prefs.notifyAdvice || !canNotify(context) || quiet(prefs)) return
        val phase = sickDays(context).phase(LocalDate.now())
        if (recovery == null && phase == null) return
        val minute = nowMinute()
        if (minute < prefs.morningMinute || minute >= MORNING_LATEST_HOUR * 60) return
        val today = LocalDate.now().toString()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("advice", null) == today) return
        val zone = java.time.ZoneId.systemDefault()
        val health = app.pulse.data.HealthRepository(context)
        val hevy = app.pulse.data.HevyRepository(context, prefs, health)
        val now = System.currentTimeMillis()
        val archive = runCatching { app.pulse.data.HealthHistoryStore(context).allWorkoutItems() }.getOrDefault(emptyList())
        val all = (workouts + archive.filter { a -> workouts.none { it.id == a.id } })
        val blocked = app.pulse.data.MuscleRecovery.blockedFrom(app.pulse.data.HealthIssueRepository(context).all(), java.time.LocalDate.now())
        val report = muscleReport(context, prefs, hevy, all, blocked)
        val trained = all.any { it.standardStrain >= 1.0 && it.start.atZone(zone).toLocalDate() == LocalDate.now() }
        val favourites = app.pulse.data.RecoveryRules.cleanFavourites(prefs.recoveryFavourites, app.pulse.data.RecoveryRules.allTypes(prefs.recoveryCustomTypes))
        val advice = app.pulse.data.TodayAdvice.compute(recovery, sleepMin, report, trained, favourites, LocalDate.now().dayOfYear, phase)
        sp.edit().putString("advice", today).apply()
        if (advice == null) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(ADVICE_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ADVICE_CHANNEL, "Consiglio per oggi", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Al mattino, cosa conviene fare in base a recupero, sonno e muscoli"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, ADVICE_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, ADVICE_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(advice.title)
            .setContentText(advice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(advice.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(ADVICE_ID, n) }
    }

    private const val ILLNESS_ID = 7008
    private const val ILLNESS_CHANNEL = "pulse-illness"
    private const val ILLNESS_FIRST_MIN = 7 * 60

    /** Una notifica al giorno, dopo le 7 e fuori dalle ore di silenzio, se più segnali sono fuori dalla tua norma. */
    suspend fun checkIllness(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.notifyIllness || !canNotify(context) || quiet(prefs) || nowMinute() < ILLNESS_FIRST_MIN) return
        val today = LocalDate.now()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("illness", null) == today.toString()) return
        val history = app.pulse.data.HealthHistoryStore(context).observeDaily(120).first()
        val series = app.pulse.data.Insights.baselineSeries(
            history,
            mapOf(
                app.pulse.data.BaselineSignal.RESP to history.mapNotNull { p -> p.respiratoryRate?.let { p.date to it } }.toMap(),
                app.pulse.data.BaselineSignal.SKIN_TEMP to history.mapNotNull { p -> p.skinTempDelta?.let { p.date to it } }.toMap(),
                app.pulse.data.BaselineSignal.SPO2 to history.mapNotNull { p -> p.spo2?.let { p.date to it } }.toMap(),
            ),
        )
        val issues = runCatching { app.pulse.data.HealthIssueRepository(context).all() }.getOrDefault(emptyList())
        val limit = app.pulse.data.IllnessAlert.zLimit(
            app.pulse.data.IllnessAlert.parseDates(prefs.illnessAlertDates), app.pulse.data.IllnessAlert.parseDates(prefs.illnessNoDates), issues,
        )
        val sick = app.pulse.data.SickDays(issues)
        // Con un malessere già registrato non chiedo se ne stai covando uno.
        if (today in sick) return
        val r = app.pulse.data.IllnessAlert.evaluate(series, today, limit, sick)
        if (!r.active) return
        val known = app.pulse.data.IllnessAlert.parseDates(prefs.illnessAlertDates)
        prefs.illnessAlertDates = app.pulse.data.IllnessAlert.formatDates(known + today)
        sp.edit().putString("illness", today.toString()).apply()
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(ILLNESS_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ILLNESS_CHANNEL, "Segnali fuori norma", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Al mattino, se più segnali escono dalla tua norma"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, ILLNESS_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN_INSIGHTS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = app.pulse.data.IllnessAlert.text(r)
        val n = NotificationCompat.Builder(context, ILLNESS_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Possibile malattia in arrivo?")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + " Apri Pulse per dirmi se stai male."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(ILLNESS_ID, n) }
    }

    private const val WEEKLY_ID = 7010
    private const val WEEKLY_CHANNEL = "pulse-weekly"

    /** Riepilogo settimanale: la domenica dopo le 19, una volta a settimana, fuori dalle ore di silenzio. */
    suspend fun checkWeekly(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.notifyWeekly || !canNotify(context) || quiet(prefs)) return
        val today = LocalDate.now()
        if (today.dayOfWeek != java.time.DayOfWeek.SUNDAY || nowMinute() < prefs.weeklyMinute) return
        val key = today.toString()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("weekly", null) == key) return
        sp.edit().putString("weekly", key).apply()
        val history = app.pulse.data.HealthHistoryStore(context)
        val body = app.pulse.data.BodyStore(context)
        val zone = java.time.ZoneId.systemDefault()
        val caffeine = body.observeIntakeFrom(System.currentTimeMillis() - 120L * 24 * 3600 * 1000).first().filter { it.kind == "caffeina" }
            .groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.sumOf { it.amount } }
        val hevyRepo = app.pulse.data.HevyRepository(context, prefs, app.pulse.data.HealthRepository(context))
        val hevyWorkouts = runCatching { hevyRepo.workouts() }.getOrDefault(emptyList())
        val hevyTemplates = runCatching { hevyRepo.templates() }.getOrDefault(emptyMap())
        val input = app.pulse.data.InsightInput(
                today = today, points = history.observeDaily(120).first(), workouts = history.allWorkoutDays(),
                weights = body.observeWeights().first().mapNotNull { runCatching { LocalDate.parse(it.date) to it.kg }.getOrNull() },
                caffeineMg = caffeine, sleepTargetH = prefs.sleepTargetH.toDouble(),
                weightGoalKg = prefs.weightGoalKg.toDouble().takeIf { it > 0 }, caffeineLimitMg = prefs.caffeineLimitMg, loadWarnPct = prefs.loadWarnPct,
                hevy = hevyWorkouts, templates = hevyTemplates, sick = sickDays(context),
            )
        val headline = app.pulse.data.Insights.headline(input)
        // Commento breve del modello più veloce; se non risponde resta il riepilogo semplice.
        val comment = runCatching {
            val digest = app.pulse.data.Insights.digest(app.pulse.data.Insights.compute(input))
            val system = "Sei il Coach di Pulse. Commenta in italiano, in 2 frasi brevi, gli insight della settimana: cosa conta di più e un consiglio pratico. " +
                "Solo i dati dati, niente elenchi, niente marcatori tra parentesi quadre.\n" + CoachStyle.nowBlock(java.time.LocalDateTime.now()) + CoachStyle.promptBlock(prefs.coachIntensity)
            val out = app.pulse.data.CoachEngine(prefs, app.pulse.data.UsageStore(context)).ask(system, listOf(app.pulse.data.ChatMessage("user", digest)), 0)
            (out as? app.pulse.data.CoachOutcome.Success)?.let { app.pulse.data.Insights.cleanComment(it.text) }?.takeIf { it.isNotBlank() }
        }.getOrNull()
        val text = if (comment != null) "$headline\n$comment" else headline
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(WEEKLY_CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(WEEKLY_CHANNEL, "Riepilogo settimanale", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "La domenica sera, com'è andata la settimana"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, WEEKLY_ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN_INSIGHTS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, WEEKLY_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("La tua settimana")
            .setContentText(headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(WEEKLY_ID, n) }
    }

    /** Una volta al giorno, dopo l'ora scelta, se non hai già votato e non sei nelle ore di silenzio. */
    private const val SLEEP_DOUBT_ID = 7009

    /** Al mattino, se una pausa nel sonno di oggi è dubbia, si chiede una volta sola: la risposta si dà nell'app. */
    fun checkSleepDoubt(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.notifyMorning || !canNotify(context) || quiet(prefs)) return
        val minute = nowMinute()
        if (minute < prefs.morningMinute || minute >= MORNING_LATEST_HOUR * 60) return
        val zone = java.time.ZoneId.systemDefault()
        val doubt = prefs.sleepDoubts.lastOrNull { it.date(zone) == LocalDate.now() } ?: return
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("sleepDoubt", null) == doubt.key) return
        sp.edit().putString("sleepDoubt", doubt.key).apply()
        ensureChannel(context)
        val open = openFeedback(context, SLEEP_DOUBT_ID)
        val text = "Pausa di ${doubt.gapMin} minuti: era una veglia o due riposi separati? Tocca per rispondere."
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Come è andato il sonno?")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(SLEEP_DOUBT_ID, n) }
    }

    suspend fun checkMorning(context: Context) {
        val prefs = Prefs(context)
        if (!prefs.notifyMorning || !canNotify(context) || quiet(prefs)) return
        val minute = nowMinute()
        if (minute < prefs.morningMinute || minute >= MORNING_LATEST_HOUR * 60) return
        val today = LocalDate.now().toString()
        val sp = context.getSharedPreferences("pulse_notif", Context.MODE_PRIVATE)
        if (sp.getString("morning", null) == today) return
        // Durante un malessere il voto non servirebbe: non si chiede.
        if (LocalDate.now() in sickDays(context)) return
        sp.edit().putString("morning", today).apply()
        if (RatingStore(context).observeMorning().first().any { it.date == today }) return
        build(
            context, MORNING_ID, "Come ti senti stamattina?",
            "Da 1 (distrutto) a 5 (al top): aiuta Pulse a tarare il recupero su di te",
            RatingReceiver.KIND_MORNING, today, "", 0.0,
        )
    }
}
