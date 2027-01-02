package app.pulse.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Una domanda di feedback in coda. Le risposte ai voti restano in [RatingStore], qui c'è il registro delle domande. */
@Entity(
    tableName = "feedback_items",
    indices = [Index(value = ["status", "expiresAt"]), Index(value = ["dedupeKey"], unique = true)],
)
data class FeedbackItemEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val category: String,
    val sourceId: String?,
    val createdAt: Long,
    val dueAt: Long,
    val expiresAt: Long,
    val status: String,
    val priority: Int,
    val estimatedSeconds: Int,
    val dedupeKey: String,
    val formulaVersion: Int,
    val calibrationVersion: Int,
    val contextJson: String,
    val answeredAt: Long?,
    val answerJson: String?,
    val skipReason: String?,
    val coachProposalId: String?,
    val snoozedUntil: Long,
)

/** Quante domande e quanti secondi stimati l'utente ha già dedicato al feedback in un giorno locale (AAAA-MM-GG). */
@Entity(tableName = "feedback_daily_budget")
data class FeedbackDailyBudgetEntity(
    @PrimaryKey val localDate: String,
    val answeredCount: Int,
    val reservedCount: Int,
    val estimatedSeconds: Int,
    val updatedAt: Long,
)

@Dao
interface FeedbackDao {
    @Query("SELECT * FROM feedback_items WHERE status = 'OPEN' ORDER BY expiresAt ASC")
    fun observeOpen(): Flow<List<FeedbackItemEntity>>

    @Query("SELECT * FROM feedback_items WHERE status != 'OPEN' ORDER BY createdAt DESC LIMIT :n")
    suspend fun recentClosed(n: Int): List<FeedbackItemEntity>

    @Query("SELECT * FROM feedback_items WHERE kind = :kind AND status = 'ANSWERED'")
    suspend fun answeredOfKind(kind: String): List<FeedbackItemEntity>

    @Query("SELECT * FROM feedback_items WHERE status = 'OPEN'")
    suspend fun open(): List<FeedbackItemEntity>

    @Query("SELECT * FROM feedback_items WHERE id = :id")
    suspend fun get(id: String): FeedbackItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FeedbackItemEntity): Long

    @Query("UPDATE feedback_items SET status = 'EXPIRED' WHERE status = 'OPEN' AND expiresAt <= :now")
    suspend fun expire(now: Long): Int

    @Query("UPDATE feedback_items SET status = :status, answeredAt = :at, answerJson = :answer, skipReason = :reason WHERE id = :id AND status = 'OPEN'")
    suspend fun close(id: String, status: String, at: Long, answer: String?, reason: String?): Int

    @Query("UPDATE feedback_items SET snoozedUntil = :until WHERE id = :id AND status = 'OPEN'")
    suspend fun snooze(id: String, until: Long): Int

    /** Una domanda ancora aperta che ora riguarda anche un allenamento in più. */
    @Query("UPDATE feedback_items SET contextJson = :context, sourceId = :source WHERE id = :id AND status = 'OPEN'")
    suspend fun updateContext(id: String, context: String, source: String?)

    /** Toglie una domanda ancora aperta: se serve ancora, la prossima sincronizzazione la ricrea. */
    @Query("DELETE FROM feedback_items WHERE id = :id AND status = 'OPEN'")
    suspend fun deleteOpen(id: String)

    @Query("SELECT * FROM feedback_daily_budget WHERE localDate = :date")
    suspend fun budget(date: String): FeedbackDailyBudgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBudget(b: FeedbackDailyBudgetEntity)

    @Query("DELETE FROM feedback_items")
    suspend fun clearItems()

    @Query("DELETE FROM feedback_daily_budget")
    suspend fun clearBudget()
}

/**
 * SQL delle tabelle del feedback, scritto nello stesso formato che Room si aspetta. Un test (FeedbackSchemaTest)
 * lo confronta con lo schema che Room genera, così un errore di migrazione si vede in CI e non sul telefono.
 */
internal object FeedbackSql {
    const val ITEMS = "CREATE TABLE IF NOT EXISTS `feedback_items` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `category` TEXT NOT NULL, " +
        "`sourceId` TEXT, `createdAt` INTEGER NOT NULL, `dueAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
        "`priority` INTEGER NOT NULL, `estimatedSeconds` INTEGER NOT NULL, `dedupeKey` TEXT NOT NULL, `formulaVersion` INTEGER NOT NULL, " +
        "`calibrationVersion` INTEGER NOT NULL, `contextJson` TEXT NOT NULL, `answeredAt` INTEGER, `answerJson` TEXT, `skipReason` TEXT, " +
        "`coachProposalId` TEXT, `snoozedUntil` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    const val ITEMS_INDEX_STATUS = "CREATE INDEX IF NOT EXISTS `index_feedback_items_status_expiresAt` ON `feedback_items` (`status`, `expiresAt`)"
    const val ITEMS_INDEX_DEDUPE = "CREATE UNIQUE INDEX IF NOT EXISTS `index_feedback_items_dedupeKey` ON `feedback_items` (`dedupeKey`)"
    const val BUDGET = "CREATE TABLE IF NOT EXISTS `feedback_daily_budget` (`localDate` TEXT NOT NULL, `answeredCount` INTEGER NOT NULL, " +
        "`reservedCount` INTEGER NOT NULL, `estimatedSeconds` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`localDate`))"

    fun migrate(db: SupportSQLiteDatabase) {
        listOf(ITEMS, ITEMS_INDEX_STATUS, ITEMS_INDEX_DEDUPE, BUDGET).forEach { db.execSQL(it) }
    }
}

/** Coda del feedback: crea le domande, le chiude, tiene il conto del tempo dedicato ogni giorno. */
class FeedbackRepository(context: Context) {
    private val db = PulseDatabaseProvider.get(context)
    private val dao = db.feedbackDao()

    fun observeOpen(): Flow<List<FeedbackItemEntity>> = dao.observeOpen()

    suspend fun budgetToday(zone: ZoneId = ZoneId.systemDefault()): FeedbackDailyBudgetEntity? =
        dao.budget(LocalDate.now(zone).toString())

    /**
     * Aggiorna la coda: scade le domande vecchie, chiude quelle a cui l'utente ha già risposto altrove
     * (notifica, scheda in app, Coach) e aggiunge le nuove. Non crea mai due volte la stessa domanda.
     */
    suspend fun sync(
        workouts: List<WorkoutItem>, ratedWorkoutIds: Set<String>, morningRatedDates: Set<String>,
        nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(),
        sleepEnd: Instant? = null, sleepAsleepMin: Int? = null, sleepScore: Int? = null,
        domsLoads: List<MuscleLoad> = emptyList(), blockedMuscles: Set<String> = emptySet(),
        morningMin: Int = 8 * 60, eveningMin: Int = 20 * 60,
    ) = db.withTransaction {
        dao.expire(nowMs)
        for (item in dao.open()) {
            val doneElsewhere = when (item.kind) {
                FeedbackKind.WORKOUT -> item.sourceId in ratedWorkoutIds
                FeedbackKind.MORNING -> item.sourceId in morningRatedDates
                // Domande sul dolore create con le vecchie regole (una per allenamento): le sostituisce quella unica per muscolo.
                FeedbackKind.DOMS -> "\"sports\"" !in item.contextJson
                else -> false
            }
            if (doneElsewhere) dao.close(item.id, FeedbackStatus.DONE_ELSEWHERE, nowMs, null, null)
        }
        val today = LocalDate.now(zone)
        val sick = removeSickItems(today, zone)
        val morningAndSleep = if (today in sick) emptyList() else listOfNotNull(
            FeedbackQueue.planMorning(today, today.toString() in morningRatedDates, nowMs, zone),
            FeedbackQueue.planSleep(today, sleepEnd, sleepAsleepMin, sleepScore, nowMs, zone),
        )
        val planned = morningAndSleep +
            FeedbackQueue.planWorkouts(workouts.filter { !sick.contains(it.end.toEpochMilli(), zone) }, ratedWorkoutIds, nowMs) +
            planDoms(sick, today, domsLoads, blockedMuscles, nowMs, morningMin, eveningMin, zone)
        planned.forEach { insert(it) }
    }

    private suspend fun insert(item: FeedbackItemEntity) {
        if (dao.insert(item) == -1L && item.kind == FeedbackKind.DOMS) dao.updateContext(item.id, item.contextJson, item.sourceId)
    }

    /** Per il controllo in background: crea le domande sul dolore di questa fascia e restituisce quelle da fare adesso. */
    suspend fun syncDoms(
        loads: List<MuscleLoad>, blockedMuscles: Set<String>, morningMin: Int, eveningMin: Int,
        nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(),
    ): List<FeedbackItemEntity> = db.withTransaction {
        dao.expire(nowMs)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val sick = removeSickItems(today, zone)
        planDoms(sick, today, loads, blockedMuscles, nowMs, morningMin, eveningMin, zone).forEach { insert(it) }
        dao.open().filter { it.kind == FeedbackKind.DOMS && "\"sports\"" in it.contextJson && it.dueAt <= nowMs && it.snoozedUntil <= nowMs }
    }

    /** Toglie le domande aperte che riguardano giorni di malessere e restituisce quei giorni. */
    private suspend fun removeSickItems(today: LocalDate, zone: ZoneId): SickDays {
        val sick = SickDays(db.healthIssueDao().all())
        dao.open().filter { FeedbackQueue.skippedWhenSick(it, sick, today, zone) }.forEach { dao.deleteOpen(it.id) }
        return sick
    }

    private suspend fun planDoms(
        sick: SickDays, today: LocalDate, loads: List<MuscleLoad>, blockedMuscles: Set<String>,
        nowMs: Long, morningMin: Int, eveningMin: Int, zone: ZoneId,
    ): List<FeedbackItemEntity> = if (today in sick) emptyList() else FeedbackQueue.planDoms(
        loads.filter { !sick.contains(it.endMs, zone) }, blockedMuscles, domsAnswers(), nowMs, morningMin, eveningMin, zone,
    )

    /** Le risposte sul dolore muscolare (0-5) date finora. */
    suspend fun domsAnswers(): List<DomsAnswer> = dao.answeredOfKind(FeedbackKind.DOMS).mapNotNull { i ->
        runCatching {
            val ctx = org.json.JSONObject(i.contextJson)
            DomsAnswer(
                ctx.getString("muscle"), ctx.getString("workoutId"), org.json.JSONObject(i.answerJson ?: return@mapNotNull null).getInt("rating"), i.answeredAt ?: i.createdAt,
                if (ctx.has("endMs")) ctx.getLong("endMs") else null, if (ctx.has("needH")) ctx.getDouble("needH") else null,
                ctx.optJSONObject("sports")?.let { o -> o.keys().asSequence().associateWith { o.getDouble(it) } }.orEmpty(),
            )
        }.getOrNull()
    }

    /** Le risposte 1-5 a «Com'è stato il sonno?», per data di risveglio. */
    suspend fun sleepVotes(): Map<LocalDate, Int> = dao.answeredOfKind(FeedbackKind.SLEEP).mapNotNull { i ->
        runCatching {
            LocalDate.parse(i.sourceId) to org.json.JSONObject(i.answerJson ?: return@mapNotNull null).getInt("rating")
        }.getOrNull()
    }.toMap()

    /** Le note scritte sotto il voto al sonno, per data di risveglio. */
    suspend fun sleepNotes(): Map<LocalDate, String> = dao.answeredOfKind(FeedbackKind.SLEEP).mapNotNull { i ->
        runCatching { LocalDate.parse(i.sourceId) to (FeedbackQueue.noteOf(i.answerJson) ?: return@mapNotNull null) }.getOrNull()
    }.toMap()

    /** Segna la domanda come risposta e conta il tempo dedicato. Restituisce false se non era più aperta. */
    suspend fun answered(id: String, answerJson: String, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
        db.withTransaction {
            val item = dao.get(id) ?: return@withTransaction false
            if (dao.close(id, FeedbackStatus.ANSWERED, nowMs, answerJson, null) == 0) return@withTransaction false
            val date = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toString()
            val old = dao.budget(date)
            dao.putBudget(
                FeedbackDailyBudgetEntity(
                    date, (old?.answeredCount ?: 0) + 1, old?.reservedCount ?: 0,
                    (old?.estimatedSeconds ?: 0) + item.estimatedSeconds, nowMs,
                ),
            )
            true
        }

    /** «Salta» e «Non ricordo» non contano come voto e non entrano nel budget. */
    suspend fun skipped(id: String, reason: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        dao.close(id, FeedbackStatus.SKIPPED, nowMs, null, reason) > 0

    suspend fun snooze(id: String, untilMs: Long) = dao.snooze(id, untilMs)

    suspend fun get(id: String): FeedbackItemEntity? = dao.get(id)

    suspend fun clear() = db.withTransaction { dao.clearItems(); dao.clearBudget() }
}
