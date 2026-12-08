package app.pulse.data

import androidx.health.connect.client.records.ExerciseSessionRecord as E

/** Nome italiano del tipo di esercizio di Health Connect; "Allenamento" se non lo conosciamo. */
object SportNames {
    private val names: Map<Int, String> = mapOf(
        E.EXERCISE_TYPE_RUNNING to "Corsa",
        E.EXERCISE_TYPE_RUNNING_TREADMILL to "Corsa sul tapis roulant",
        E.EXERCISE_TYPE_WALKING to "Camminata",
        E.EXERCISE_TYPE_BIKING to "Ciclismo",
        E.EXERCISE_TYPE_BIKING_STATIONARY to "Cyclette",
        E.EXERCISE_TYPE_SWIMMING_POOL to "Nuoto",
        E.EXERCISE_TYPE_SWIMMING_OPEN_WATER to "Nuoto in acque libere",
        E.EXERCISE_TYPE_WEIGHTLIFTING to "Pesi",
        E.EXERCISE_TYPE_YOGA to "Yoga",
        E.EXERCISE_TYPE_PILATES to "Pilates",
        E.EXERCISE_TYPE_STRETCHING to "Stretching",
        E.EXERCISE_TYPE_CALISTHENICS to "Calisthenics",
        E.EXERCISE_TYPE_HIKING to "Escursione",
        E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to "HIIT",
        E.EXERCISE_TYPE_BASKETBALL to "Basket",
        E.EXERCISE_TYPE_SOCCER to "Calcio",
        E.EXERCISE_TYPE_TENNIS to "Tennis",
        E.EXERCISE_TYPE_TABLE_TENNIS to "Ping pong",
        E.EXERCISE_TYPE_BADMINTON to "Badminton",
        E.EXERCISE_TYPE_SQUASH to "Squash",
        E.EXERCISE_TYPE_VOLLEYBALL to "Pallavolo",
        E.EXERCISE_TYPE_HANDBALL to "Pallamano",
        E.EXERCISE_TYPE_GOLF to "Golf",
        E.EXERCISE_TYPE_MARTIAL_ARTS to "Arti marziali",
        E.EXERCISE_TYPE_BOXING to "Boxe",
        E.EXERCISE_TYPE_DANCING to "Danza",
        E.EXERCISE_TYPE_ELLIPTICAL to "Ellittica",
        E.EXERCISE_TYPE_ROWING to "Canottaggio",
        E.EXERCISE_TYPE_ROWING_MACHINE to "Vogatore",
        E.EXERCISE_TYPE_STAIR_CLIMBING to "Scale",
        E.EXERCISE_TYPE_ROCK_CLIMBING to "Arrampicata",
        E.EXERCISE_TYPE_SKIING to "Sci",
        E.EXERCISE_TYPE_SNOWBOARDING to "Snowboard",
    )

    fun name(type: Int): String = names[type] ?: "Allenamento"

    /** Sport in cui ha senso mostrare distanza e passo. */
    fun hasPace(type: Int): Boolean = type == E.EXERCISE_TYPE_RUNNING || type == E.EXERCISE_TYPE_WALKING || type == E.EXERCISE_TYPE_HIKING
}
