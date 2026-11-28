package app.pulse.data

import java.time.Instant
import java.time.LocalDate

/** Sample values for preview only; never mixed with Health Connect records. */
object DemoData {
    fun metrics(): DayMetrics {
        val now = Instant.now()
        val sleepEnd = now.minusSeconds(30 * 60)
        val sleepStart = sleepEnd.minusSeconds(8 * 60 * 60)
        val workoutStart = now.minusSeconds(2 * 60 * 60)

        return DayMetrics(
            sleep = SleepSummary(
                start = sleepStart,
                end = sleepEnd,
                asleepMin = 430,
                inBedMin = 470,
                deepMin = 90,
                remMin = 100,
                lightMin = 240,
                awakeMin = 40,
                hasStages = true,
                score = 86,
            ),
            sleepHistory = (6 downTo 0).map { daysAgo ->
                LocalDate.now().minusDays(daysAgo.toLong()) to (360 + ((6 - daysAgo) % 4) * 25)
            },
            hrv = 62.0,
            hrvBase = 56.0,
            rhr = 54.0,
            rhrBase = 58.0,
            steps = 7342,
            activeKcal = 482,
            strain = 8.6,
            recovery = 76,
            workouts = listOf(
                WorkoutItem(
                    title = "Camminata (demo)",
                    start = workoutStart,
                    end = workoutStart.plusSeconds(48 * 60),
                    avgHr = 124,
                    maxHr = 151,
                    strain = 3.4,
                    kcal = 230,
                ),
            ),
        )
    }
}
