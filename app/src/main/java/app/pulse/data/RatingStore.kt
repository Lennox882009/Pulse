package app.pulse.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** Voti dell'utente su allenamenti e mattine, usati per calibrare la scala di sforzo e recupero. */
class RatingStore(context: Context) {
    private val dao = PulseDatabaseProvider.get(context.applicationContext).ratingDao()

    fun observeWorkout(): Flow<List<WorkoutRating>> = dao.observeWorkout()
    fun observeMorning(): Flow<List<MorningRating>> = dao.observeMorning()

    suspend fun rateWorkout(r: WorkoutRating) = dao.upsertWorkout(r)
    suspend fun rateMorning(r: MorningRating) = dao.upsertMorning(r)
    suspend fun removeWorkout(id: String) = dao.deleteWorkout(id)

    suspend fun clearAll() {
        dao.clearWorkout()
        dao.clearMorning()
    }
}
