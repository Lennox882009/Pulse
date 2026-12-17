package app.pulse.data

import java.time.Duration
import java.time.Instant

/** Cinque livelli, dal migliore al peggiore. La barra si riempie di [fill]. */
enum class SleepLevel(val word: String, val fill: Float) {
    EXCELLENT("Ottimo", 1.0f),
    GOOD("Adeguato", 0.8f),
    FAIR("Sufficiente", 0.6f),
    POOR("Mediocre", 0.4f),
    BAD("Scarso", 0.2f),
}

enum class SleepAspect(val label: String) {
    DURATION("Durata del sonno"),
    HEART_DIP("Riduzione della frequenza cardiaca"),
    REM("Sonno REM"),
    DEEP("Sonno profondo"),
    EFFICIENCY("Efficienza"),
    CONTINUITY("Continuità"),
}

data class SleepJudgment(
    val aspect: SleepAspect,
    /** Livello, o null se il dato manca. */
    val level: SleepLevel?,
    /** Il valore misurato, già formattato («7 h 6 min», «12 %»), o il motivo per cui manca. */
    val detail: String,
)

/**
 * Sei giudizi sul sonno di una notte. Sono una vista: non cambiano il punteggio del sonno né il Recupero.
 * Le soglie sono dichiarate in docs/formule.md (alcune da studi, molte scelte a mano).
 */
object SleepJudgments {
    /** Quante ore prima dell'addormentamento si leggono i battiti da sveglio. */
    const val WAKING_HOURS = 16L
    const val MIN_SLEEP_SAMPLES = 10
    const val MIN_WAKING_SAMPLES = 30

    private fun level(v: Double, bounds: List<Double>, higherBetter: Boolean): SleepLevel {
        // bounds: 4 soglie dal livello migliore al peggiore
        val ok = bounds.map { if (higherBetter) v >= it else v <= it }
        return when {
            ok[0] -> SleepLevel.EXCELLENT
            ok[1] -> SleepLevel.GOOD
            ok[2] -> SleepLevel.FAIR
            ok[3] -> SleepLevel.POOR
            else -> SleepLevel.BAD
        }
    }

    fun duration(asleepMin: Int, targetMin: Int): SleepLevel =
        level(asleepMin * 100.0 / targetMin.coerceAtLeast(1), listOf(100.0, 90.0, 80.0, 65.0), true)

    fun efficiency(asleepMin: Int, inBedMin: Int): SleepLevel? =
        if (inBedMin <= 0) null else level(asleepMin * 100.0 / inBedMin, listOf(90.0, 85.0, 80.0, 70.0), true)

    /** Minuti svegli durante la notte. */
    fun continuity(awakeMin: Int): SleepLevel = level(awakeMin.toDouble(), listOf(20.0, 30.0, 45.0, 60.0), false)

    fun deep(deepPct: Double): SleepLevel = level(deepPct, listOf(13.0, 10.0, 8.0, 5.0), true)

    /** REM: la fascia migliore è 20-25 %; si peggiora allontanandosi dalla fascia, da una parte o dall'altra. */
    fun rem(remPct: Double): SleepLevel {
        val d = when {
            remPct < 20.0 -> 20.0 - remPct
            remPct > 25.0 -> remPct - 25.0
            else -> 0.0
        }
        return level(d, listOf(0.0, 3.0, 6.0, 10.0), false)
    }

    fun heartDip(dipPct: Double): SleepLevel = level(dipPct, listOf(15.0, 10.0, 7.0, 3.0), true)

    private fun med(v: List<Int>): Double {
        val s = v.sorted(); val n = s.size
        return if (n % 2 == 1) s[n / 2].toDouble() else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }

    /**
     * Quanto la FC mediana nel sonno scende rispetto alla mediana da sveglio delle [WAKING_HOURS] ore prima, in percentuale.
     * Null se mancano battiti (meno di [MIN_SLEEP_SAMPLES] nel sonno o [MIN_WAKING_SAMPLES] da sveglio) o se la FC da sveglio è nulla.
     * Gli allenamenti rialzano la FC da sveglio: la mediana li attenua ma non li toglie, e il giudizio lo dichiara.
     */
    fun heartDipPct(samples: List<Pair<Instant, Int>>, sleepStart: Instant, sleepEnd: Instant): Double? {
        val asleep = samples.filter { !it.first.isBefore(sleepStart) && !it.first.isAfter(sleepEnd) }.map { it.second }
        val from = sleepStart.minus(Duration.ofHours(WAKING_HOURS))
        val awake = samples.filter { !it.first.isBefore(from) && it.first.isBefore(sleepStart) }.map { it.second }
        if (asleep.size < MIN_SLEEP_SAMPLES || awake.size < MIN_WAKING_SAMPLES) return null
        val w = med(awake)
        if (w <= 0.0) return null
        return (1.0 - med(asleep) / w) * 100.0
    }

    /** I sei giudizi di una notte, nell'ordine di visualizzazione. */
    fun of(sleep: SleepSummary, targetMin: Int, dipPct: Double?): List<SleepJudgment> {
        val asleep = sleep.asleepMin
        fun pct(x: Int) = if (asleep > 0) x * 100.0 / asleep else 0.0
        val noStages = "senza le fasi del sonno"
        return listOf(
            SleepJudgment(SleepAspect.DURATION, if (asleep > 0) duration(asleep, targetMin) else null, "${asleep / 60} h ${asleep % 60} min"),
            SleepJudgment(
                SleepAspect.HEART_DIP, dipPct?.let { heartDip(it) },
                dipPct?.let { "%.0f %%".format(it) } ?: "battiti non sufficienti",
            ),
            SleepJudgment(SleepAspect.REM, if (sleep.hasStages) rem(pct(sleep.remMin)) else null, if (sleep.hasStages) "%.0f %%".format(pct(sleep.remMin)) else noStages),
            SleepJudgment(SleepAspect.DEEP, if (sleep.hasStages) deep(pct(sleep.deepMin)) else null, if (sleep.hasStages) "%.0f %%".format(pct(sleep.deepMin)) else noStages),
            SleepJudgment(
                SleepAspect.EFFICIENCY, efficiency(asleep, sleep.inBedMin),
                if (sleep.inBedMin > 0) "%.0f %%".format(asleep * 100.0 / sleep.inBedMin) else "tempo a letto non noto",
            ),
            SleepJudgment(SleepAspect.CONTINUITY, if (sleep.hasStages) continuity(sleep.awakeMin) else null, if (sleep.hasStages) "${sleep.awakeMin} min svegli" else noStages),
        )
    }
}
