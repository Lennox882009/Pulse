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

/** Due pezzi di sonno con una pausa dubbia: era una veglia o due riposi separati? [answer] è null finché l'utente non risponde. */
data class SleepDoubt(
    val firstStart: Instant,
    val firstEnd: Instant,
    val secondStart: Instant,
    val secondEnd: Instant,
    val answer: String? = null,
) {
    val key: String get() = "${firstEnd.toEpochMilli()}-${secondStart.toEpochMilli()}"

    fun date(zone: ZoneId): LocalDate = secondEnd.atZone(zone).toLocalDate()

    val gapMin: Int get() = Duration.between(firstEnd, secondStart).toMinutes().toInt()

    fun encode(): String = listOf(firstStart, firstEnd, secondStart, secondEnd).joinToString("|") { it.toEpochMilli().toString() }

    companion object {
        const val AWAKE = "awake"
        const val SEPARATE = "separate"

        fun decode(s: String): SleepDoubt? {
            val t = s.split("|").mapNotNull { it.toLongOrNull()?.let(Instant::ofEpochMilli) }
            return if (t.size == 4) SleepDoubt(t[0], t[1], t[2], t[3]) else null
        }
    }
}

/**
 * Notti e minuti di riposo a parte (pisolini e sessioni separate dalla notte), per giorno di fine.
 * I due conti non si sommano mai qui dentro.
 */
data class SleepDays(
    val nights: Map<LocalDate, SleepSummary>,
    val napMin: Map<LocalDate, Int>,
    val doubts: List<SleepDoubt> = emptyList(),
) {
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

    /** Pausa fino a qui: è una veglia nella stessa notte, senza chiedere. **[scelto]** */
    const val WAKE_GAP_MAX_MIN = 30

    /** Pausa oltre [WAKE_GAP_MAX_MIN] e fino a qui: si chiede. Oltre sono due riposi separati. **[scelto]** */
    const val DOUBT_GAP_MAX_MIN = 120

    /** Un blocco non classificato come pisolino può essere la notte solo da questa durata in su. */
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

    /** Unisce in blocchi le sessioni che fanno parte dello stesso sonno; nel dubbio le unisce e lo segnala. */
    private fun blocks(recs: List<SleepRec>, zone: ZoneId, answers: Map<String, String>): Pair<List<List<SleepRec>>, List<SleepDoubt>> {
        val blocks = mutableListOf<MutableList<SleepRec>>()
        val doubts = mutableListOf<SleepDoubt>()
        var current: MutableList<SleepRec>? = null
        for (r in recs.sortedBy { it.start }) {
            val block = current
            var join = false
            if (block != null) {
                val end = block.maxOf { it.end }
                val gap = minutes(end, r.start)
                // Due pisolini restano due pisolini; un pisolino registrato dentro la notte non la allunga.
                val linkable = !(isNap(r, zone) && (r.start.isBefore(end) || block.all { isNap(it, zone) }))
                if (linkable && gap <= WAKE_GAP_MAX_MIN) {
                    join = true
                } else if (linkable && gap <= DOUBT_GAP_MAX_MIN) {
                    val doubt = SleepDoubt(block.minOf { it.start }, end, r.start, r.end)
                    val answer = answers[doubt.key]
                    doubts += doubt.copy(answer = answer)
                    join = answer != SleepDoubt.SEPARATE
                }
            }
            if (join) {
                block!!.add(r)
            } else {
                val next = mutableListOf(r)
                blocks += next
                if (block == null || r.end.isAfter(block.maxOf { it.end })) current = next
            }
        }
        return blocks to doubts
    }

    fun byDay(recs: List<SleepRec>, targetMin: Int, zone: ZoneId, answers: Map<String, String> = emptyMap()): SleepDays {
        val (blocks, doubts) = blocks(recs, zone, answers)
        val nights = LinkedHashMap<LocalDate, SleepSummary>()
        val nightRecs = mutableListOf<SleepRec>()
        val rest = mutableListOf<SleepRec>()
        for ((day, sameDay) in blocks.groupBy { b -> b.maxOf { it.end }.atZone(zone).toLocalDate() }) {
            // La notte è il blocco con più sonno tra quelli che possono esserlo; il resto è riposo a parte.
            val night = sameDay
                .filter { b -> !b.all { isNap(it, zone) } && b.sumOf { minutes(it.start, it.end) } >= MIN_NIGHT_SESSION_MIN }
                .maxByOrNull { b -> b.sumOf { asleepMin(it) } }
            for (b in sameDay) {
                if (b === night) {
                    nights[day] = summarize(b, targetMin)
                    nightRecs += b
                } else {
                    rest += b
                }
            }
        }
        // Due app che registrano lo stesso riposo non lo contano due volte; il tempo già dentro una notte non si ripete.
        val nightSpans = union(nightRecs.map { it.start to it.end })
        val napMin = rest.groupBy { it.end.atZone(zone).toLocalDate() }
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
        return SleepDays(nights, napMin, doubts)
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
        val gaps = mutableListOf<SleepStageItem>()
        var previousEnd: Instant? = null
        for (r in recs.sortedBy { it.start }) {
            // La pausa tra due pezzi della stessa notte è tempo a letto passato sveglio.
            val last = previousEnd
            if (last != null && r.start.isAfter(last)) {
                val gap = minutes(last, r.start)
                inBed += gap
                awake += gap
                gaps += SleepStageItem(r.id, last, r.start, SleepSessionRecord.STAGE_TYPE_AWAKE)
            }
            previousEnd = if (last == null || r.end.isAfter(last)) r.end else last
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
        if (staged) stageItems += gaps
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
            stages = stageItems.sortedBy { it.start },
        )
    }
}
