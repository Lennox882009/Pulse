package app.pulse.data

import androidx.health.connect.client.records.SleepSessionRecord
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Una sessione di sonno letta da Health Connect, ridotta a ciò che serve ai calcoli. */
data class SleepRec(
    val id: String,
    val start: Instant,
    val end: Instant,
    val stages: List<SleepStageItem> = emptyList(),
)

/** Notti e minuti di pisolino, per giorno di fine sessione. I due conti non si sommano mai qui dentro. */
data class SleepDays(val nights: Map<LocalDate, SleepSummary>, val napMin: Map<LocalDate, Int>) {
    /** Giorni con soli pisolini: per i calcoli notturni valgono come giorni senza notte. */
    val napOnly: Set<LocalDate> get() = napMin.keys - nights.keys
}

/**
 * Distingue i pisolini dalle notti. Soglie **[scelte]**, euristiche e non criteri clinici: è un pisolino la sessione che
 * inizia tra le 10:00 (incluse) e le 20:00 (escluse), ora locale, con al massimo [NAP_MAX_MIN] minuti dormiti.
 */
object SleepSessions {
    const val NAP_FROM_HOUR = 10
    const val NAP_UNTIL_HOUR = 20
    const val NAP_MAX_MIN = 180

    /** Le sessioni non classificate come pisolino contano per la notte solo da questa durata in su. */
    const val MIN_NIGHT_SESSION_MIN = 60

    private val asleepStages = setOf(
        SleepSessionRecord.STAGE_TYPE_DEEP,
        SleepSessionRecord.STAGE_TYPE_REM,
        SleepSessionRecord.STAGE_TYPE_LIGHT,
        SleepSessionRecord.STAGE_TYPE_SLEEPING,
    )

    private fun minutes(start: Instant, end: Instant): Long = Duration.between(start, end).toMinutes()

    /** Minuti dormiti: le fasi di sonno; senza fasi (o senza nessuna fase di sonno) l'intera sessione. */
    fun asleepMin(r: SleepRec): Int {
        val fromStages = r.stages.filter { it.stage in asleepStages }.sumOf { minutes(it.start, it.end) }
        return (if (fromStages > 0) fromStages else minutes(r.start, r.end)).toInt()
    }

    fun isNap(r: SleepRec, zone: ZoneId): Boolean =
        r.start.atZone(zone).hour in NAP_FROM_HOUR until NAP_UNTIL_HOUR && asleepMin(r) in 1..NAP_MAX_MIN

    fun byDay(recs: List<SleepRec>, targetMin: Int, zone: ZoneId): SleepDays {
        val (naps, others) = recs.partition { isNap(it, zone) }
        val night = others.filter { minutes(it.start, it.end) >= MIN_NIGHT_SESSION_MIN }
        val nights = night.groupBy { it.end.atZone(zone).toLocalDate() }.mapValues { summarize(it.value, targetMin) }
        // Due app che registrano lo stesso pisolino non lo contano due volte; il tempo già dentro una notte non si ripete.
        val nightSpans = union(night.map { it.start to it.end })
        val napMin = naps.groupBy { it.end.atZone(zone).toLocalDate() }
            .mapValues { (_, day) ->
                val spans = union(day.flatMap { asleepSpans(it) })
                val seconds = spans.sumOf { (s, e) ->
                    val inNight = nightSpans.sumOf { (ns, ne) ->
                        Duration.between(maxOf(s, ns), minOf(e, ne)).seconds.coerceAtLeast(0)
                    }
                    Duration.between(s, e).seconds - inNight
                }
                (seconds / 60).toInt()
            }
            .filterValues { it > 0 }
        return SleepDays(nights, napMin)
    }

    private fun asleepSpans(r: SleepRec): List<Pair<Instant, Instant>> =
        r.stages.filter { it.stage in asleepStages && it.end.isAfter(it.start) }.map { it.start to it.end }
            .ifEmpty { listOf(r.start to r.end) }

    private fun union(spans: List<Pair<Instant, Instant>>): List<Pair<Instant, Instant>> {
        val out = mutableListOf<Pair<Instant, Instant>>()
        for ((s, e) in spans.sortedBy { it.first }) {
            val last = out.lastOrNull()
            if (last != null && !s.isAfter(last.second)) out[out.lastIndex] = last.first to maxOf(last.second, e)
            else out += s to e
        }
        return out
    }

    /** Riepilogo di una notte (una o più sessioni che finiscono lo stesso giorno). */
    fun summarize(recs: List<SleepRec>, targetMin: Int): SleepSummary {
        var deep = 0L
        var rem = 0L
        var light = 0L
        var awake = 0L
        var asleep = 0L
        var inBed = 0L
        var staged = false
        val stageItems = mutableListOf<SleepStageItem>()
        for (r in recs) {
            val total = minutes(r.start, r.end)
            inBed += total
            if (r.stages.isEmpty()) {
                asleep += total
            } else {
                staged = true
                for (s in r.stages) {
                    val m = minutes(s.start, s.end)
                    stageItems += s
                    when (s.stage) {
                        SleepSessionRecord.STAGE_TYPE_DEEP -> {
                            deep += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_REM -> {
                            rem += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_LIGHT,
                        SleepSessionRecord.STAGE_TYPE_SLEEPING -> {
                            light += m
                            asleep += m
                        }
                        SleepSessionRecord.STAGE_TYPE_AWAKE,
                        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> {
                            awake += m
                        }
                        else -> {}
                    }
                }
            }
        }
        if (asleep == 0L) {
            asleep = inBed
            staged = false
        }
        val score = Scores.sleepScore(
            asleepMin = asleep.toInt(),
            inBedMin = inBed.toInt(),
            deepMin = deep.toInt(),
            remMin = rem.toInt(),
            hasStages = staged,
            targetMin = targetMin,
        )
        return SleepSummary(
            start = recs.minOf { it.start },
            end = recs.maxOf { it.end },
            asleepMin = asleep.toInt(),
            inBedMin = inBed.toInt(),
            deepMin = deep.toInt(),
            remMin = rem.toInt(),
            lightMin = light.toInt(),
            awakeMin = awake.toInt(),
            hasStages = staged,
            score = score,
            stages = stageItems,
        )
    }
}
