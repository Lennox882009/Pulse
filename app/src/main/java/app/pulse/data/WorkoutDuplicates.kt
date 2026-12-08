package app.pulse.data

import java.time.Duration

/** Riconosce allenamenti che sembrano la stessa uscita registrata da due fonti. */
object WorkoutDuplicates {
    const val MIN_OVERLAP = 0.7

    /** Quota della sessione più corta che si sovrappone all'altra, da 0 a 1. */
    fun overlap(a: WorkoutItem, b: WorkoutItem): Double {
        val start = maxOf(a.start, b.start)
        val end = minOf(a.end, b.end)
        if (!end.isAfter(start)) return 0.0
        val shortest = minOf(Duration.between(a.start, a.end).seconds, Duration.between(b.start, b.end).seconds)
        if (shortest <= 0) return 0.0
        return Duration.between(start, end).seconds.toDouble() / shortest
    }

    /** Chiave stabile di una coppia, qualunque sia l'ordine. */
    fun pairKey(a: String, b: String): String = listOf(a, b).sorted().joinToString("|")

    /** Più dati ha una sessione, meglio è tenerla (percorso, distanza, battito, calorie). */
    fun richness(w: WorkoutItem): Int =
        (if (w.route.isNotEmpty() || w.routeNeedsConsent) 3 else 0) + (if (w.distanceM != null) 2 else 0) +
            (if (w.avgHr != null) 2 else 0) + (if (w.kcal != null) 1 else 0) + (if (w.zones != null) 1 else 0)

    /** Coppie sospette tra quelle date, escluse quelle già decise ([decided] contiene le chiavi di [pairKey]). */
    fun find(workouts: List<WorkoutItem>, decided: Set<String> = emptySet()): List<Pair<WorkoutItem, WorkoutItem>> {
        val sorted = workouts.distinctBy { it.id }.sortedBy { it.start }
        val out = mutableListOf<Pair<WorkoutItem, WorkoutItem>>()
        for (i in sorted.indices) for (j in i + 1 until sorted.size) {
            if (sorted[j].start.isAfter(sorted[i].end)) break
            if (pairKey(sorted[i].id, sorted[j].id) in decided) continue
            if (overlap(sorted[i], sorted[j]) >= MIN_OVERLAP) out += sorted[i] to sorted[j]
        }
        return out
    }

    /** Nome leggibile dell'app che ha registrato la sessione. */
    fun sourceName(pkg: String): String = when {
        pkg.isBlank() -> "fonte sconosciuta"
        pkg.startsWith("com.fitbit") -> "Fitbit"
        pkg == "com.google.android.apps.fitness" -> "Google Fit"
        pkg.startsWith("com.google.android.apps.healthdata") || pkg == "com.google.android.apps.health" -> "Google Health"
        pkg == "app.pulse" || pkg.startsWith("app.pulse.") -> "Pulse"
        pkg.startsWith("com.samsung") -> "Samsung Health"
        pkg.startsWith("com.garmin") -> "Garmin"
        pkg.startsWith("com.strava") -> "Strava"
        else -> pkg.substringAfterLast('.')
    }
}
