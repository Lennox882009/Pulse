package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Tipi di recupero e regole pure sulle sessioni (testabili senza Android). */
object RecoveryRules {
    const val STRETCHING = "Stretching"
    const val YOGA = "Yoga / Mobilità"
    const val FOAM = "Foam roller / Massaggio"

    /** Tipi sempre presenti; l'utente può aggiungerne altri. */
    val defaultTypes = listOf(STRETCHING, YOGA, FOAM)

    /** Tipo di recupero per un esercizio di Health Connect, null se è un allenamento vero. */
    fun typeForExercise(exerciseType: Int): String? = when (exerciseType) {
        E.EXERCISE_TYPE_STRETCHING -> STRETCHING
        E.EXERCISE_TYPE_YOGA, E.EXERCISE_TYPE_PILATES -> YOGA
        else -> null
    }

    fun isRecoveryExercise(exerciseType: Int): Boolean = typeForExercise(exerciseType) != null

    /** Elenco completo: predefiniti più personalizzati, senza doppioni (maiuscole ignorate) e senza voci vuote. */
    fun allTypes(custom: List<String>): List<String> {
        val out = ArrayList<String>(defaultTypes)
        custom.map { it.trim() }.filter { it.isNotEmpty() }.forEach { c -> if (out.none { it.equals(c, true) }) out.add(c) }
        return out
    }

    /** Il nome come scritto nell'elenco, se esiste (maiuscole ignorate). */
    fun resolveType(name: String?, all: List<String>): String? {
        val n = name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return all.firstOrNull { it.lowercase() == n } ?: all.firstOrNull { it.lowercase().contains(n) || n.contains(it.lowercase().substringBefore(" /")) }
    }

    /** Solo i preferiti che esistono ancora nell'elenco. */
    fun cleanFavourites(fav: List<String>, all: List<String>): List<String> =
        fav.mapNotNull { f -> all.firstOrNull { it.equals(f.trim(), true) } }.distinct()

    fun endMs(s: RecoverySession): Long = s.startMs + s.durationMin * 60_000L

    /** Minuti in comune tra due sessioni. */
    fun overlapMin(a: RecoverySession, b: RecoverySession): Long =
        maxOf(0L, minOf(endMs(a), endMs(b)) - maxOf(a.startMs, b.startMs)) / 60_000L

    /** Stessa sessione: stesso id esterno, oppure si sovrappongono per almeno metà della più corta. */
    fun isDuplicate(a: RecoverySession, b: RecoverySession): Boolean {
        if (a.id == b.id) return false
        if (a.externalId != null && a.externalId == b.externalId) return true
        val shorter = minOf(a.durationMin, b.durationMin).coerceAtLeast(1)
        return overlapMin(a, b) * 2 >= shorter
    }

    /** Sessione da un allenamento di Health Connect; null se non è di recupero. */
    fun fromWorkout(w: WorkoutItem, id: Long): RecoverySession? {
        val type = typeForExercise(w.type) ?: return null
        val min = ((w.end.toEpochMilli() - w.start.toEpochMilli()) / 60_000L).toInt().coerceAtLeast(1)
        return RecoverySession(id, type, w.start.toEpochMilli(), min, source = RecoverySource.HEALTH_CONNECT, externalId = w.id)
    }

    /** Sessioni da importare: non già presenti (stesso id esterno) e senza doppioni con quelle esistenti o tra loro. */
    fun toImport(workouts: List<WorkoutItem>, existing: List<RecoverySession>, newId: () -> Long): List<RecoverySession> {
        val known = existing.toMutableList()
        val out = ArrayList<RecoverySession>()
        workouts.sortedBy { it.start }.forEach { w ->
            val s = fromWorkout(w, 0L) ?: return@forEach
            if (known.none { isDuplicate(s.copy(id = -1), it) || (it.externalId != null && it.externalId == s.externalId) }) {
                val withId = s.copy(id = newId())
                known.add(withId); out.add(withId)
            }
        }
        return out
    }

    /** Controllo prima di salvare a mano: c'è già una sessione in quell'orario? */
    fun conflictWith(candidate: RecoverySession, existing: List<RecoverySession>): RecoverySession? =
        existing.firstOrNull { it.id != candidate.id && isDuplicate(candidate, it) }

    fun validDuration(min: Int): Boolean = min in 1..600

    /** Minuti e numero di sessioni degli ultimi [days] giorni, oggi compreso; i giorni senza sessioni valgono zero. */
    fun recentDays(sessions: List<RecoverySession>, today: LocalDate, zone: ZoneId, days: Int = 7): RecentRecovery {
        val from = today.minusDays(days - 1L)
        val inWindow = sessions.mapNotNull { s ->
            val d = Instant.ofEpochMilli(s.startMs).atZone(zone).toLocalDate()
            if (d.isBefore(from) || d.isAfter(today)) null else d to s.durationMin
        }
        val byDay = (0 until days).map { i ->
            val d = from.plusDays(i.toLong())
            d to inWindow.filter { it.first == d }.sumOf { it.second }
        }
        return RecentRecovery(byDay, inWindow.sumOf { it.second }, inWindow.size)
    }
}

class RecentRecovery(val days: List<Pair<LocalDate, Int>>, val totalMin: Int, val sessions: Int)
