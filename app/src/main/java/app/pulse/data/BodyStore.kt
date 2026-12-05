package app.pulse.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** Registro locale di acqua, caffeina e peso (Room). */
class BodyStore(context: Context) {
    private val db = PulseDatabaseProvider.get(context.applicationContext)
    private val intake = db.intakeDao()
    private val weight = db.weightDao()

    fun observeIntakeFrom(fromMs: Long): Flow<List<IntakeEntry>> = intake.observeFrom(fromMs)
    fun observeWeights(): Flow<List<WeightEntry>> = weight.observeAll()

    suspend fun addIntake(entry: IntakeEntry) = intake.insert(entry)
    suspend fun removeIntake(id: Long) = intake.delete(id)
    suspend fun setWeight(entry: WeightEntry) = weight.upsert(entry)
    suspend fun removeWeight(date: String) = weight.delete(date)
}
