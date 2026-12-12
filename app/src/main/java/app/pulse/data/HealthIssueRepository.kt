package app.pulse.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** Accesso ai malanni e al diario del dolore (tabelle di Room). */
class HealthIssueRepository(context: Context) {
    private val db = PulseDatabaseProvider.get(context.applicationContext)
    private val issues get() = db.healthIssueDao()
    private val logs get() = db.painLogDao()

    fun observeAll(): Flow<List<HealthIssue>> = issues.observeAll()
    fun observeLogs(issueId: Long): Flow<List<PainLog>> = logs.observeFor(issueId)

    suspend fun all(): List<HealthIssue> = issues.all()
    suspend fun byId(id: Long): HealthIssue? = issues.byId(id)
    suspend fun save(issue: HealthIssue) = issues.upsert(issue)
    suspend fun delete(id: Long) { issues.deleteLogsOf(id); issues.delete(id) }

    suspend fun logsOf(issueId: Long): List<PainLog> = logs.forIssue(issueId)
    suspend fun saveLog(log: PainLog) = logs.upsert(log)
    suspend fun deleteLog(id: Long) = logs.delete(id)

    private val sessions get() = db.recoverySessionDao()

    fun observeSessions(): Flow<List<RecoverySession>> = sessions.observeAll()
    suspend fun allSessions(): List<RecoverySession> = sessions.all()
    suspend fun saveSession(s: RecoverySession) = sessions.upsert(s)
    suspend fun saveSessions(list: List<RecoverySession>) = sessions.upsertAll(list)
    suspend fun deleteSession(id: Long) = sessions.delete(id)

    private var lastId = 0L

    /** Identificatore nuovo: il momento in millisecondi, sempre crescente. */
    @Synchronized fun newId(): Long {
        val t = System.currentTimeMillis()
        lastId = if (t > lastId) t else lastId + 1
        return lastId
    }
}
