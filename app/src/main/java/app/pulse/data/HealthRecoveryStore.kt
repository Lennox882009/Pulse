package app.pulse.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Tipo di malanno registrato dall'utente o dal coach. */
object IssueType {
    const val INJURY = "infortunio"
    const val ILLNESS = "malessere"
    const val OTHER = "altro"
    val all = listOf(INJURY, ILLNESS, OTHER)
}

/** Stato del malanno: si chiude solo con la conferma dell'utente. */
object IssueStatus {
    const val ACTIVE = "attivo"
    /** Periodo finito: si attende la conferma dell'utente tramite la verifica. */
    const val PENDING = "in_verifica"
    const val CLOSED = "concluso"
    val all = listOf(ACTIVE, PENDING, CLOSED)
}

/** Chi ha scelto la durata prevista. */
object DurationSource {
    const val USER = "utente"
    const val COACH = "coach"
}

/** Lato del corpo: bilaterale salvo infortuni. */
object BodySide {
    const val BOTH = "bilaterale"
    const val LEFT = "sinistro"
    const val RIGHT = "destro"
    val all = listOf(BOTH, LEFT, RIGHT)
}

/** Origine di una sessione di recupero. */
object RecoverySource {
    const val MANUAL = "manuale"
    const val HEALTH_CONNECT = "health_connect"
    const val GUIDED = "guidata"
    const val COACH = "coach"
}

/**
 * Un infortunio o malessere. [zones] contiene gli id delle zone della sagoma separati da virgola.
 * [severity] va da 1 a 5. [plannedDays] e' la durata scelta; [coachEstimateDays] esiste solo se richiesta.
 */
@Entity(tableName = "health_issues", indices = [Index(value = ["status"]), Index(value = ["startDate"])])
data class HealthIssue(
    @PrimaryKey val id: Long,
    val type: String,
    val title: String,
    val zones: String = "",
    val side: String = BodySide.BOTH,
    val severity: Int,
    val startDate: String,
    val plannedDays: Int,
    val durationSource: String = DurationSource.USER,
    val coachEstimateDays: Int? = null,
    val status: String = IssueStatus.ACTIVE,
    val notes: String = "",
    val closedDate: String? = null,
    val reopenedCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
) {
    /** Ultimo giorno previsto di recupero (ISO yyyy-MM-dd). */
    fun expectedEnd(): String = java.time.LocalDate.parse(startDate).plusDays(plannedDays.toLong()).toString()

    fun zoneList(): List<String> = zones.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

/** Una voce del diario del dolore, da 1 a 5, legata a un malanno. */
@Entity(
    tableName = "pain_logs",
    indices = [Index(value = ["issueId", "date"])],
)
data class PainLog(
    @PrimaryKey val id: Long,
    val issueId: Long,
    val date: String,
    val pain: Int,
    val note: String = "",
    val time: Long,
)

/**
 * Una sessione di recupero svolta. [externalId] serve a evitare doppioni con Health Connect.
 * [zones] come in [HealthIssue].
 */
@Entity(
    tableName = "recovery_sessions",
    indices = [Index(value = ["startMs"]), Index(value = ["externalId"], unique = false)],
)
data class RecoverySession(
    @PrimaryKey val id: Long,
    val type: String,
    val startMs: Long,
    val durationMin: Int,
    val zones: String = "",
    val notes: String = "",
    val source: String = RecoverySource.MANUAL,
    val externalId: String? = null,
)

@Dao
interface HealthIssueDao {
    @Query("SELECT * FROM health_issues ORDER BY startDate DESC, id DESC")
    fun observeAll(): Flow<List<HealthIssue>>

    @Query("SELECT * FROM health_issues ORDER BY startDate DESC, id DESC")
    suspend fun all(): List<HealthIssue>

    @Query("SELECT * FROM health_issues WHERE status != 'concluso' ORDER BY startDate DESC, id DESC")
    fun observeOpen(): Flow<List<HealthIssue>>

    @Query("SELECT * FROM health_issues WHERE status != 'concluso' ORDER BY startDate DESC, id DESC")
    suspend fun open(): List<HealthIssue>

    @Query("SELECT * FROM health_issues WHERE id = :id")
    suspend fun byId(id: Long): HealthIssue?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(issue: HealthIssue)

    @Query("DELETE FROM health_issues WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM pain_logs WHERE issueId = :issueId")
    suspend fun deleteLogsOf(issueId: Long)

    @Query("DELETE FROM health_issues")
    suspend fun clear()
}

@Dao
interface PainLogDao {
    @Query("SELECT * FROM pain_logs WHERE issueId = :issueId ORDER BY date DESC, time DESC")
    fun observeFor(issueId: Long): Flow<List<PainLog>>

    @Query("SELECT * FROM pain_logs WHERE issueId = :issueId ORDER BY date DESC, time DESC")
    suspend fun forIssue(issueId: Long): List<PainLog>

    @Query("SELECT * FROM pain_logs ORDER BY date DESC, time DESC")
    suspend fun all(): List<PainLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: PainLog)

    @Query("DELETE FROM pain_logs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM pain_logs")
    suspend fun clear()
}

@Dao
interface RecoverySessionDao {
    @Query("SELECT * FROM recovery_sessions ORDER BY startMs DESC")
    fun observeAll(): Flow<List<RecoverySession>>

    @Query("SELECT * FROM recovery_sessions ORDER BY startMs DESC")
    suspend fun all(): List<RecoverySession>

    @Query("SELECT * FROM recovery_sessions WHERE startMs >= :fromMs ORDER BY startMs DESC")
    suspend fun from(fromMs: Long): List<RecoverySession>

    @Query("SELECT * FROM recovery_sessions WHERE externalId = :externalId LIMIT 1")
    suspend fun byExternalId(externalId: String): RecoverySession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: RecoverySession)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<RecoverySession>)

    @Query("DELETE FROM recovery_sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM recovery_sessions")
    suspend fun clear()
}

/** Regole pure sui malanni, senza accesso al database (testabili senza Android). */
object HealthRules {
    const val MIN_SEVERITY = 1
    const val MAX_SEVERITY = 5

    /** Un malanno non può iniziare nel futuro: si registra quando è già avvenuto. */
    fun startAllowed(start: java.time.LocalDate, today: java.time.LocalDate): Boolean = !start.isAfter(today)

    fun clampScale(v: Int): Int = v.coerceIn(MIN_SEVERITY, MAX_SEVERITY)

    /** Il periodo previsto e' finito: serve chiedere conferma all'utente. */
    fun isDue(issue: HealthIssue, today: java.time.LocalDate): Boolean =
        issue.status == IssueStatus.ACTIVE && !today.isBefore(java.time.LocalDate.parse(issue.expectedEnd()))

    /** Giorno di recupero corrente (1 il primo giorno), mai oltre la durata prevista. */
    fun dayNumber(issue: HealthIssue, today: java.time.LocalDate): Int {
        val d = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(issue.startDate), today).toInt() + 1
        return d.coerceIn(1, issue.plannedDays.coerceAtLeast(1))
    }

    /** Un malanno e' attivo in un giorno se iniziato e non concluso prima di quel giorno. */
    fun isActiveOn(issue: HealthIssue, day: java.time.LocalDate): Boolean {
        val start = java.time.LocalDate.parse(issue.startDate)
        if (day.isBefore(start)) return false
        val closed = issue.closedDate?.let(java.time.LocalDate::parse)
        return closed == null || day.isBefore(closed)
    }

    /** Il lato conta solo per gli infortuni: negli altri casi e' sempre bilaterale. */
    fun normalizedSide(type: String, side: String): String =
        if (type == IssueType.INJURY && side in BodySide.all) side else BodySide.BOTH

    /** Giorni che mancano alla fine prevista (0 se già passata). */
    fun daysLeft(issue: HealthIssue, today: java.time.LocalDate): Int =
        java.time.temporal.ChronoUnit.DAYS.between(today, java.time.LocalDate.parse(issue.expectedEnd())).toInt().coerceAtLeast(0)

    /** Allunga il periodo di [days] giorni; un malanno "in verifica" torna attivo. */
    fun extend(issue: HealthIssue, days: Int, now: Long): HealthIssue =
        issue.copy(plannedDays = (issue.plannedDays + days.coerceAtLeast(1)).coerceAtMost(365), status = IssueStatus.ACTIVE, updatedAt = now)

    /** La guarigione si può segnare anche in un giorno passato: mai prima dell'inizio né nel futuro. */
    fun healedAllowed(issue: HealthIssue, day: java.time.LocalDate, today: java.time.LocalDate): Boolean =
        !day.isAfter(today) && !day.isBefore(java.time.LocalDate.parse(issue.startDate))

    /**
     * Chiude il malanno nel giorno [healedOn]: solo l'utente (o una card da lui confermata) lo fa.
     * Su un malanno già concluso corregge la data di guarigione.
     */
    fun close(issue: HealthIssue, today: java.time.LocalDate, now: Long, healedOn: java.time.LocalDate = today): HealthIssue =
        issue.copy(status = IssueStatus.CLOSED, closedDate = healedOn.toString(), updatedAt = now)

    /** Ricaduta: torna attivo, con [extraDays] giorni da oggi. */
    fun reopen(issue: HealthIssue, extraDays: Int, today: java.time.LocalDate, now: Long): HealthIssue {
        val elapsed = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(issue.startDate), today).toInt().coerceAtLeast(0)
        return issue.copy(
            status = IssueStatus.ACTIVE, closedDate = null, reopenedCount = issue.reopenedCount + 1,
            plannedDays = (elapsed + extraDays.coerceAtLeast(1)).coerceAtMost(365), updatedAt = now,
        )
    }

    /**
     * Zone da un testo ("quadricipiti, polpacci" o gli id): accetta il nome italiano, l'id, o una parte del nome.
     * Restituisce solo id validi, senza doppioni.
     */
    fun parseZones(text: String?, ids: Collection<String>, nameOf: (String) -> String): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        for (raw in text.split(',', ';')) {
            val t = raw.trim().lowercase()
            if (t.isEmpty()) continue
            val hit = ids.firstOrNull { it.lowercase() == t || nameOf(it).lowercase() == t }
                ?: ids.firstOrNull { nameOf(it).lowercase().startsWith(t) || (t.length >= 4 && nameOf(it).lowercase().contains(t)) }
            if (hit != null) out += hit
        }
        return out.toList()
    }

    /** Malanni attivi il cui periodo previsto è finito: passano "in verifica" (restano aperti finché l'utente non conferma). */
    fun toVerify(issues: List<HealthIssue>, today: java.time.LocalDate): List<HealthIssue> =
        issues.filter { it.status == IssueStatus.ACTIVE && isDue(it, today) }

    /** Serve di nuovo la notifica di verifica? Sì se c'è un malanno in verifica e sono passate [intervalHours] ore dall'ultima. */
    fun shouldRemindVerify(pending: List<HealthIssue>, lastMs: Long, nowMs: Long, intervalHours: Int): Boolean =
        pending.isNotEmpty() && nowMs - lastMs >= intervalHours.coerceIn(1, 12) * 3_600_000L

    /**
     * Promemoria del diario: una volta al giorno, dall'ora scelta, per i malanni aperti che oggi non hanno ancora una voce.
     * Restituisce i malanni di cui chiedere.
     */
    fun diaryTargets(
        open: List<HealthIssue>, loggedToday: Set<Long>, nowMinute: Int, diaryMinute: Int, lastSentDate: String?, today: java.time.LocalDate,
    ): List<HealthIssue> {
        if (nowMinute < diaryMinute || lastSentDate == today.toString()) return emptyList()
        return open.filter { it.status != IssueStatus.CLOSED && it.startDate <= today.toString() && it.id !in loggedToday }
    }

    /** Salva la stima del coach accanto alla durata dell'utente: non cambia nulla finché l'utente non sceglie. */
    fun withEstimate(issue: HealthIssue, days: Int, now: Long): HealthIssue =
        issue.copy(coachEstimateDays = days.coerceIn(1, 365), updatedAt = now)

    /** L'utente sceglie la stima del coach come durata. */
    fun useEstimate(issue: HealthIssue, now: Long): HealthIssue {
        val e = issue.coachEstimateDays ?: return issue
        return issue.copy(plannedDays = e, durationSource = DurationSource.COACH, updatedAt = now)
    }

    /** L'utente tiene la propria durata e scarta la stima. */
    fun discardEstimate(issue: HealthIssue, now: Long): HealthIssue =
        issue.copy(coachEstimateDays = null, durationSource = DurationSource.USER, updatedAt = now)

    /** Gli infortuni in corso il giorno di un allenamento (per l'etichetta "durante"). */
    fun injuriesOn(issues: List<HealthIssue>, day: java.time.LocalDate): List<HealthIssue> =
        issues.filter { it.type == IssueType.INJURY && isActiveOn(it, day) }

    /** I malesseri chiusi da non più di 14 giorni: il Coach li tiene presenti anche dopo la guarigione. */
    fun recentIllness(issues: List<HealthIssue>, today: java.time.LocalDate): List<HealthIssue> {
        val from = today.minusDays(14).toString()
        return issues.filter { i -> i.type == IssueType.ILLNESS && i.status == IssueStatus.CLOSED && i.closedDate?.let { it >= from } == true }
    }

    /** Testo per l'annotazione sul punteggio Recupero: i malanni aperti oggi che possono influenzarlo. */
    fun recoveryNote(issues: List<HealthIssue>, today: java.time.LocalDate): String? {
        val open = issues.filter { it.status != IssueStatus.CLOSED && isActiveOn(it, today) }
        if (open.isEmpty()) return null
        return open.joinToString(", ") { (if (it.type == IssueType.ILLNESS) "malessere" else it.type) + " (" + it.title + ")" }
    }
}
