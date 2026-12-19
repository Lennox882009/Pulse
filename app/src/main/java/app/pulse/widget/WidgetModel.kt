package app.pulse.widget

import android.content.Context
import app.pulse.data.CalendarEvent
import app.pulse.data.CalendarRepository
import app.pulse.data.FoodEntry
import app.pulse.data.HealthHistoryStore
import app.pulse.data.PulseDatabaseProviderAccess
import app.pulse.data.Prefs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** Allenamento del giorno, già pronto da scrivere nel widget. */
data class WidgetWorkout(val title: String, val minutes: Int, val strain: Double)

/** Impegno del calendario con l'etichetta già formattata ("Oggi 18:30"). */
data class WidgetEvent(val whenLabel: String, val title: String, val color: Int)

/** Calorie e macro del giorno con i relativi obiettivi. */
data class WidgetFood(
    val kcal: Int, val kcalGoal: Int,
    val protein: Int, val proteinGoal: Int,
    val carbs: Int, val carbsGoal: Int,
    val fat: Int, val fatGoal: Int,
) {
    val kcalFraction: Float get() = WidgetMath.fraction(kcal, kcalGoal)
}

/** Tutto ciò che i widget mostrano, letto una volta sola per ogni aggiornamento. */
data class WidgetSnapshot(
    val hasHealth: Boolean,
    val recovery: Int?,
    val strain: Double?,
    val sleep: Int?,
    val sleepMinutes: Int?,
    val food: WidgetFood,
    val workouts: List<WidgetWorkout>,
    val events: List<WidgetEvent>,
    /** Calendario non scelto o senza permesso: il widget lo dice invece di restare vuoto. */
    val calendarState: CalendarState,
)

enum class CalendarState { READY, NO_PERMISSION, NONE_CHOSEN }

/** Funzioni pure del widget, tutte provate nei test. */
object WidgetMath {
    /** Frazione 0..1 di [value] su [goal]; senza obiettivo è 0. */
    fun fraction(value: Int, goal: Int): Float = if (goal <= 0) 0f else (value.toFloat() / goal).coerceIn(0f, 1f)

    /** "Oggi 18:30", "Domani 09:00", "Mer 12:30"; per gli eventi di tutto il giorno solo il giorno. */
    fun whenLabel(startMillis: Long, allDay: Boolean, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): String {
        val start = if (allDay) Instant.ofEpochMilli(startMillis).atZone(java.time.ZoneOffset.UTC).toLocalDateTime()
        else Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDateTime()
        val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), start.toLocalDate())
        val day = when {
            days == 0L -> "Oggi"
            days == 1L -> "Domani"
            else -> start.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ITALIAN)
                .replaceFirstChar { it.uppercase() } + " " + start.dayOfMonth
        }
        return if (allDay) "$day, tutto il giorno" else "$day %02d:%02d".format(start.hour, start.minute)
    }

    /** Eventi non ancora finiti, i primi [max]; quelli di tutto il giorno restano per tutto il giorno. */
    fun upcoming(events: List<CalendarEvent>, nowMillis: Long, max: Int): List<CalendarEvent> =
        events.filter { it.allDay || it.endMillis > nowMillis }.sortedBy { it.startMillis }.take(max)

    fun foodTotals(entries: List<FoodEntry>, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<FoodEntry> =
        entries.filter { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() == day }

    /** "7 h 20 min", "45 min". */
    fun durationText(min: Int): String = if (min < 60) "$min min" else if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min"

    /** Parola breve per il recupero, con le stesse fasce dei colori (67 e 34). */
    fun recoveryWord(v: Int?): String? = when {
        v == null -> null
        v >= 67 -> "Alto"
        v >= 34 -> "Medio"
        else -> "Basso"
    }

    /** Quante righe alte [rowDp] entrano in [heightDp], almeno una. */
    fun rowsThatFit(heightDp: Float, rowDp: Float): Int = (heightDp / rowDp).toInt().coerceAtLeast(1)

    /** Fattore di ingrandimento dal rapporto fra la misura reale e quella di progetto, tra [min] e [max]. */
    fun scale(widthDp: Float, heightDp: Float, baseW: Float, baseH: Float, min: Float = 1f, max: Float = 2.4f): Float =
        minOf(widthDp / baseW, heightDp / baseH).coerceIn(min, max)

    /** Altezza di etichetta e dettaglio sotto un cerchio, con un po' di margine: serve a non tagliare mai i testi. */
    fun ringTextHeight(s: Float, withSub: Boolean): Float = s * (2f + 12f * 1.5f + (if (withSub) 11f * 1.5f else 0f))

    /** Diametro del cerchio che, con i testi sotto ([textDp]) e il resto ([extraDp]), sta nello spazio [slotDp] e nella larghezza [widthLimitDp]. */
    fun ringFit(slotDp: Float, textDp: Float, extraDp: Float, widthLimitDp: Float, min: Float = 36f, max: Float = 170f): Float =
        minOf(widthLimitDp, slotDp - textDp - extraDp).coerceIn(min, max)

    /** Sforzo e recupero con una cifra decimale, come nell'app; "--" se manca il dato. */
    fun strainText(v: Double?): String = if (v == null || v <= 0.0) "--" else "%.1f".format(Locale.ITALIAN, v)
}

object WidgetData {
    const val EVENT_DAYS = 7
    const val MAX_EVENTS = 8

    /** Solo per i test sul dispositivo: dati fissi al posto di quelli reali, per fotografare i widget. */
    @androidx.annotation.VisibleForTesting
    @Volatile
    var testSnapshot: WidgetSnapshot? = null

    suspend fun load(context: Context, now: LocalDateTime = LocalDateTime.now()): WidgetSnapshot {
        testSnapshot?.let { return it }
        val prefs = Prefs(context)
        val today = now.toLocalDate()
        val zone = ZoneId.systemDefault()
        val day = runCatching { HealthHistoryStore(context).loadDay(today, emptyList()) }.getOrNull()
        val foods = WidgetMath.foodTotals(runCatching { PulseDatabaseProviderAccess.foods(context) }.getOrDefault(emptyList()), today, zone)
        val food = WidgetFood(
            kcal = foods.sumOf { it.kcal }, kcalGoal = prefs.kcalGoal,
            protein = foods.sumOf { it.protein }, proteinGoal = prefs.proteinGoal,
            carbs = foods.sumOf { it.carbs }, carbsGoal = prefs.carbsGoal,
            fat = foods.sumOf { it.fat }, fatGoal = prefs.fatGoal,
        )
        val workouts = day?.workouts.orEmpty()
            .filter { it.start.atZone(zone).toLocalDate() == today }
            .map { WidgetWorkout(it.title, java.time.Duration.between(it.start, it.end).toMinutes().toInt().coerceAtLeast(1), it.strain) }

        val repo = CalendarRepository(context)
        val chosen = prefs.widgetCalendarIds
        val (events, state) = when {
            !repo.hasReadPermission() -> emptyList<WidgetEvent>() to CalendarState.NO_PERMISSION
            chosen.isNullOrEmpty() -> emptyList<WidgetEvent>() to CalendarState.NONE_CHOSEN
            else -> {
                val nowMs = System.currentTimeMillis()
                val raw = runCatching { repo.events(nowMs - 12 * 3_600_000L, nowMs + EVENT_DAYS * 86_400_000L, chosen, 60) }.getOrDefault(emptyList())
                val colors = runCatching { repo.calendars() }.getOrDefault(emptyList()).associate { it.name to it.color }
                WidgetMath.upcoming(raw, nowMs, MAX_EVENTS).map {
                    WidgetEvent(WidgetMath.whenLabel(it.startMillis, it.allDay, now, zone), it.title, colors[it.calendarName] ?: 0xFF3B82F6.toInt())
                } to CalendarState.READY
            }
        }
        return WidgetSnapshot(
            hasHealth = day != null,
            recovery = day?.recovery,
            strain = day?.strain,
            sleep = day?.sleep?.score,
            sleepMinutes = day?.sleep?.asleepMin,
            food = food,
            workouts = workouts,
            events = events,
            calendarState = state,
        )
    }
}
