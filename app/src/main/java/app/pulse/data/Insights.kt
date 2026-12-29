package app.pulse.data

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

enum class InsightKind { ALERT, CORRELATION, TREND }
enum class Mood { GOOD, NEUTRAL, WARN }

data class Insight(val id: String, val kind: InsightKind, val title: String, val text: String, val mood: Mood)

/** Una riga del riepilogo settimanale: valore di questa settimana e variazione rispetto alla precedente. */
data class WeekLine(val label: String, val value: String, val delta: String?, val mood: Mood)

data class InsightInput(
    val today: LocalDate,
    val points: List<DailyPoint>,
    val workouts: List<WorkoutDay>,
    val weights: List<Pair<LocalDate, Double>> = emptyList(),
    /** Caffeina assunta (mg) per giorno. */
    val caffeineMg: Map<LocalDate, Int> = emptyMap(),
    val sleepTargetH: Double = 8.0,
    val weightGoalKg: Double? = null,
    val caffeineLimitMg: Int = 400,
    val loadWarnPct: Int = 50,
    /** Allenamenti con i pesi da Hevy e catalogo degli esercizi (per i muscoli). */
    val hevy: List<HevyWorkout> = emptyList(),
    val templates: Map<String, HevyTemplate> = emptyMap(),
    /** Segnali extra (respirazione, temperatura cutanea, SpO2) per giorno, solo se il dispositivo li fornisce. */
    val extraSignals: Map<BaselineSignal, Map<LocalDate, Double>> = emptyMap(),
    /** Soglia z dell'avviso, tarata sul riscontro dell'utente. */
    val zLimit: Double = IllnessAlert.Z_DEFAULT,
    /** Giorni di malessere: fuori dalle norme e dalle correlazioni. */
    val sick: SickDays = SickDays(),
)

data class InsightResult(val week: List<WeekLine>, val insights: List<Insight>) {
    val alerts get() = insights.filter { it.kind == InsightKind.ALERT }
}

/** Analisi basate solo su regole sui tuoi dati: niente chiamate a Gemini, tutto spiegabile. */
object Insights {
    private const val STEP_GOAL = 10_000

    fun hm(min: Double): String = min.roundToInt().let { "${it / 60}h %02d".format(it % 60) }
    private fun signed(v: Int, unit: String) = (if (v > 0) "+" else if (v < 0) "−" else "") + abs(v) + unit

    private fun List<DailyPoint>.between(a: LocalDate, b: LocalDate) = filter { it.date in a..b }
    private fun avg(v: List<Double>): Double? = v.takeIf { it.isNotEmpty() }?.average()

    fun compute(i: InsightInput): InsightResult = InsightResult(week(i), alerts(i) + correlations(i) + trends(i) + hevyTrends(i))

    // ---- Riepilogo settimanale ----

    fun week(i: InsightInput): List<WeekLine> {
        val cur = i.points.between(i.today.minusDays(6), i.today)
        val prev = i.points.between(i.today.minusDays(13), i.today.minusDays(7))
        val out = ArrayList<WeekLine>()
        fun line(label: String, c: Double?, p: Double?, fmt: (Double) -> String, deltaFmt: (Double) -> String, higherBetter: Boolean?, threshold: Double) {
            if (c == null) return
            val d = if (p != null) c - p else null
            val mood = if (d == null || higherBetter == null || abs(d) < threshold) Mood.NEUTRAL else if ((d > 0) == higherBetter) Mood.GOOD else Mood.WARN
            out += WeekLine(label, fmt(c), d?.takeIf { abs(it) >= threshold }?.let(deltaFmt), mood)
        }
        val napped = (cur + prev).any { it.restMin() != null && it.napMin > 0 }
        line(if (napped) "Sonno medio (con riposi)" else "Sonno medio", avg(cur.mapNotNull { it.restMin() }), avg(prev.mapNotNull { it.restMin() }),
            { hm(it) }, { signed(it.roundToInt(), " min") }, true, 15.0)
        line("Recupero medio", avg(cur.mapNotNull { it.recovery?.toDouble() }), avg(prev.mapNotNull { it.recovery?.toDouble() }),
            { "%.0f%%".format(it) }, { signed(it.roundToInt(), " pt") }, true, 3.0)
        line("Sforzo totale", cur.sumOf { it.strain }.takeIf { it > 0 }, prev.sumOf { it.strain }.takeIf { it > 0 },
            { "%.1f".format(it) }, { signed(it.roundToInt(), "") }, null, 1.0)
        line("Passi al giorno", avg(cur.filter { it.steps > 0 }.map { it.steps.toDouble() }), avg(prev.filter { it.steps > 0 }.map { it.steps.toDouble() }),
            { "%,.0f".format(it) }, { signed(it.roundToInt(), "") }, true, 500.0)
        line("HRV medio", avg(cur.mapNotNull { it.hrv }), avg(prev.mapNotNull { it.hrv }), { "%.0f ms".format(it) }, { signed(it.roundToInt(), " ms") }, true, 2.0)
        line("FC a riposo", avg(cur.mapNotNull { it.rhr }), avg(prev.mapNotNull { it.rhr }), { "%.0f bpm".format(it) }, { signed(it.roundToInt(), " bpm") }, false, 1.0)
        val wc = i.workouts.filter { it.date in i.today.minusDays(6)..i.today }
        val wp = i.workouts.filter { it.date in i.today.minusDays(13)..i.today.minusDays(7) }
        if (wc.isNotEmpty() || wp.isNotEmpty()) out += WeekLine(
            "Allenamenti", "${wc.size} · ${hm(wc.sumOf { it.minutes }.toDouble())}",
            (wc.size - wp.size).takeIf { it != 0 }?.let { signed(it, "") }, Mood.NEUTRAL,
        )
        hevyWeeks(i)?.let { (c, p) ->
            val dv = c.first - p.first
            out += WeekLine(
                "Volume pesi", kgText(c.first), if (p.first > 0 && abs(dv) >= 100) (if (dv > 0) "+" else "−") + kgText(abs(dv)) else null, Mood.NEUTRAL,
            )
        }
        return out
    }

    private fun kgText(v: Double): String = if (v >= 10_000) "%.1f t".format(v / 1000) else "%,.0f kg".format(v)

    private fun hevyIn(i: InsightInput, from: LocalDate, to: LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) =
        i.hevy.filter { java.time.Instant.ofEpochMilli(it.startMs).atZone(zone).toLocalDate() in from..to }

    /** Volume (kg) e serie di questa settimana e della precedente; null se non ci sono dati di Hevy. */
    private fun hevyWeeks(i: InsightInput): Pair<Pair<Double, Int>, Pair<Double, Int>>? {
        if (i.hevy.isEmpty()) return null
        val c = hevyIn(i, i.today.minusDays(6), i.today); val p = hevyIn(i, i.today.minusDays(13), i.today.minusDays(7))
        if (c.isEmpty() && p.isEmpty()) return null
        return (c.sumOf { it.volumeKg } to c.sumOf { it.workingSets }) to (p.sumOf { it.volumeKg } to p.sumOf { it.workingSets })
    }

    private fun hevyLoad(i: InsightInput): Insight? {
        if (i.loadWarnPct <= 0 || i.hevy.isEmpty()) return null
        fun vol(back: Int) = i.today.minusDays(back * 7L).let { end -> hevyIn(i, end.minusDays(6), end).sumOf { it.volumeKg } }
        val cur = vol(0); val base = (1..3).map { vol(it) }.average()
        if (base <= 0 || cur < 1000.0 || cur / base <= 1 + i.loadWarnPct / 100.0) return null
        return Insight("hevy-load", InsightKind.ALERT, "Volume dei pesi in forte aumento",
            "Questa settimana ${kgText(cur)}, +${((cur / base - 1) * 100).roundToInt()}% rispetto alla media delle ultime tre: dai ai muscoli il tempo di recuperare.", Mood.WARN)
    }

    /** Record personali recenti e muscoli lasciati indietro. */
    fun hevyTrends(i: InsightInput): List<Insight> {
        if (i.hevy.isEmpty()) return emptyList()
        val out = ArrayList<Insight>()
        val recent = hevyIn(i, i.today.minusDays(13), i.today)
        val prs = LinkedHashSet<String>()
        recent.forEach { w -> HevyStats.recordsIn(w, i.hevy).forEach { k -> w.exercises.firstOrNull { HevyStats.key(it) == k }?.title?.let { prs += it } } }
        if (prs.isNotEmpty()) out += Insight("hevy-pr", InsightKind.TREND, "Nuovi record personali",
            "Negli ultimi 14 giorni: ${prs.take(3).joinToString(", ")}" + if (prs.size > 3) " e altri ${prs.size - 3}." else ".", Mood.GOOD)
        val before = HevyStats.muscleSets(hevyIn(i, i.today.minusDays(55), i.today.minusDays(14)), i.templates, i.today.minusDays(55), i.today.minusDays(14))
        val now = HevyStats.muscleSets(recent, i.templates, i.today.minusDays(13), i.today)
        val skipped = before.filter { it.value >= 4.0 && (now[it.key] ?: 0.0) < 1.0 && it.key in MuscleRecovery.all }.keys
        if (i.today !in i.sick && recent.isNotEmpty() && skipped.isNotEmpty()) out += Insight("hevy-skipped", InsightKind.TREND, "Muscoli lasciati indietro",
            skipped.take(3).joinToString(", ") { Hevy.muscleName(it) } + " non vengono allenati da 2 settimane, ma prima li lavoravi con regolarità.", Mood.NEUTRAL)
        return out
    }

    /** Elenco testuale degli insight, da dare al modello per il commento (e usato per capire se i dati sono cambiati). */
    fun digest(r: InsightResult): String = buildString {
        r.week.forEach { appendLine("Settimana, ${it.label}: ${it.value}" + (it.delta?.let { d -> " ($d rispetto alla precedente)" } ?: "")) }
        r.insights.forEach { appendLine("${it.title}: ${it.text}") }
    }.trim()

    /** Toglie dal commento del modello eventuali marcatori [[...]] e spazi in eccesso. */
    fun cleanComment(raw: String): String = raw.replace(Regex("""\[\[[^\]]*\]\]"""), "").trim()

    /** Una frase per la notifica del riepilogo. */
    fun headline(i: InsightInput): String {
        val r = compute(i)
        r.alerts.firstOrNull { it.mood == Mood.WARN }?.let { return it.title + ": " + it.text }
        val parts = r.week.filter { it.label.startsWith("Sonno medio") || it.label in setOf("Recupero medio", "Allenamenti") }.map { l -> "${l.label.lowercase()} ${l.value}" + (l.delta?.let { " ($it)" } ?: "") }
        return if (parts.isEmpty()) "Apri Pulse per il riepilogo della settimana." else parts.joinToString(" · ")
    }

    // ---- Avvisi ----

    fun alerts(i: InsightInput): List<Insight> {
        val out = ArrayList<Insight>()
        val last3 = i.points.between(i.today.minusDays(2), i.today)

        val rec = last3.mapNotNull { it.recovery }
        if (rec.size >= 2 && rec.all { it < 50 }) out += Insight("rec-low", InsightKind.ALERT, "Recupero basso da ${rec.size} giorni",
            "Media ${rec.average().roundToInt()}%: oggi conviene un allenamento leggero o un giorno di pausa.", Mood.WARN)

        val sleepMin = last3.mapNotNull { it.asleepMin?.takeIf { m -> m > 0 } }
        if (sleepMin.size >= 3 && sleepMin.all { it < i.sleepTargetH * 60 - 60 }) out += Insight("sleep-short", InsightKind.ALERT, "Poco sonno di fila",
            "Ultime ${sleepMin.size} notti sotto ${hm(i.sleepTargetH * 60 - 60)} (obiettivo ${hm(i.sleepTargetH * 60)}).", Mood.WARN)

        // Sia il «solito» sia gli ultimi giorni senza i valori di malessere; con pochi giorni sani non c'è un solito.
        val base = i.points.between(i.today.minusDays(16), i.today.minusDays(3)).filter { it.date !in i.sick }
        val recent = last3.filter { it.date !in i.sick }
        val rhrB = avg(base.mapNotNull { it.rhr }.takeIf { it.size >= HealthyNorm.MIN_RHR_DAYS }.orEmpty())
        val hrvB = avg(base.mapNotNull { it.hrv }.takeIf { it.size >= HrvBaseline.MIN_NIGHTS }.orEmpty())
        val rhrN = avg(recent.mapNotNull { it.rhr }); val hrvN = avg(recent.mapNotNull { it.hrv })
        // Con un malessere già registrato l'avviso di affaticamento non aggiunge niente.
        if (i.today !in i.sick && rhrB != null && rhrN != null && hrvB != null && hrvN != null && rhrN >= rhrB + 4 && hrvN <= hrvB * 0.85) out += Insight("strain-body", InsightKind.ALERT, "Segnali di affaticamento",
            "Frequenza a riposo +${(rhrN - rhrB).roundToInt()} bpm e HRV −${((1 - hrvN / hrvB) * 100).roundToInt()}% rispetto al solito: può essere stanchezza, stress o inizio di malattia.", Mood.WARN)

        baselineShift(i)?.let { out += it }
        load(i)?.let { out += it }
        hevyLoad(i)?.let { out += it }

        val wk = i.workouts.filter { it.date in i.today.minusDays(6)..i.today }
        val before = i.workouts.filter { it.date in i.today.minusDays(27)..i.today.minusDays(7) }
        // Dopo un malessere non si fa notare che non ti alleni.
        if (wk.isEmpty() && before.size >= 2 && (0..7).none { i.today.minusDays(it.toLong()) in i.sick }) out += Insight("inactive", InsightKind.ALERT, "Nessun allenamento da 7 giorni",
            "Nelle 3 settimane prima ne avevi fatti ${before.size}.", Mood.NEUTRAL)

        val days = (0..6).map { i.today.minusDays(it.toLong()) }
        val high = days.count { (i.caffeineMg[it] ?: 0) > i.caffeineLimitMg }
        if (high >= 3) out += Insight("caffeine-high", InsightKind.ALERT, "Caffeina sopra il limite",
            "$high giorni su 7 oltre ${i.caffeineLimitMg} mg.", Mood.WARN)

        if (i.today !in i.sick && out.none { it.mood == Mood.WARN } && last3.size >= 2) {
            val r = rec.takeIf { it.isNotEmpty() }?.average()
            if (r != null && r >= 70) out += Insight("all-good", InsightKind.ALERT, "Recupero alto", "Recupero medio ${r.roundToInt()}% negli ultimi giorni: puoi spingere.", Mood.GOOD)
        }
        if (out.isEmpty()) {
            val recent = i.points.between(i.today.minusDays(6), i.today).count { it.recovery != null || (it.asleepMin ?: 0) > 0 }
            if (recent < 3) out += Insight("insufficient", InsightKind.ALERT, "Dati insufficienti", "Dati insufficienti per un riepilogo affidabile: negli ultimi 7 giorni ho solo $recent giorni con recupero o sonno.", Mood.NEUTRAL)
        }
        return out
    }

    /** Le serie giornaliere dei segnali per il confronto con la propria norma: quelle di base più le extra, se il dispositivo le dà. */
    fun baselineSeries(points: List<DailyPoint>, extra: Map<BaselineSignal, Map<LocalDate, Double>>): Map<BaselineSignal, Map<LocalDate, Double>> {
        val series = HashMap<BaselineSignal, Map<LocalDate, Double>>()
        series[BaselineSignal.HRV] = points.mapNotNull { p -> p.hrv?.let { p.date to it } }.toMap()
        series[BaselineSignal.RHR] = points.mapNotNull { p -> p.rhr?.let { p.date to it } }.toMap()
        series[BaselineSignal.SLEEP] = points.mapNotNull { p -> p.asleepMin?.takeIf { it > 0 }?.let { p.date to it.toDouble() } }.toMap()
        extra.forEach { (s, m) -> series[s] = m }
        return series
    }

    /** Segnali fuori dalla tua norma (conteggio e durata). Informativa, non una diagnosi. */
    fun baselineShift(i: InsightInput): Insight? {
        if (i.today in i.sick) return null
        val series = baselineSeries(i.points, i.extraSignals)
        val r = IllnessAlert.evaluate(series, i.today, i.zLimit, i.sick)
        if (!r.active) return null
        return Insight("baseline-shift", InsightKind.ALERT, "Segnali fuori dalla tua norma",
            IllnessAlert.text(r) +
                (if (r.preliminary) " Baseline ancora preliminare." else "") +
                (if (r.missing.isNotEmpty()) " Non disponibili: ${r.missing.joinToString(", ") { it.label }}." else ""),
            Mood.NEUTRAL)
    }

    private fun load(i: InsightInput): Insight? {
        if (i.loadWarnPct <= 0) return null
        fun week(back: Int) = i.today.minusDays(back * 7L).let { end -> i.workouts.filter { it.date in end.minusDays(6)..end }.sumOf { it.strain } }
        val cur = week(0)
        val base = (1..3).map { week(it) }.average()
        if (base <= 0 || cur < 6.0 || cur / base <= 1 + i.loadWarnPct / 100.0) return null
        return Insight("load", InsightKind.ALERT, "Carico in forte aumento", "Questa settimana +${((cur / base - 1) * 100).roundToInt()}% rispetto alla media delle ultime tre: occhio a recuperare.", Mood.WARN)
    }

    // ---- Correlazioni ----

    /** Confronta il valore medio tra due gruppi; null se i gruppi sono troppo piccoli o la differenza è trascurabile. */
    fun compare(pairs: List<Pair<Boolean, Double>>, minGroup: Int, minDiff: Double): Triple<Double, Double, Double>? {
        val yes = pairs.filter { it.first }.map { it.second }
        val no = pairs.filter { !it.first }.map { it.second }
        if (yes.size < minGroup || no.size < minGroup) return null
        val d = yes.average() - no.average()
        return if (abs(d) >= minDiff) Triple(yes.average(), no.average(), d) else null
    }

    /** Frase con l'effetto standardizzato e il suo intervallo, o niente se il campione non basta. */
    private fun effectSuffix(pairs: List<Pair<Boolean, Double>>): String = EffectSize.fromPairs(pairs)?.let { " " + it.text() } ?: ""

    fun correlations(i: InsightInput): List<Insight> {
        val out = ArrayList<Insight>()
        val healthy = i.points.filter { it.date !in i.sick }
        val byDate = healthy.associateBy { it.date }
        val from = i.today.minusDays(120)

        // Caffeina di ieri → sonno di stanotte
        val caf = i.caffeineMg.filterValues { it > 0 }
        if (caf.size >= 6) {
            val median = caf.values.sorted()[caf.size / 2]
            val pairs = healthy.filter { it.date >= from }.mapNotNull { p ->
                val m = p.asleepMin?.takeIf { it > 0 } ?: return@mapNotNull null
                val c = i.caffeineMg[p.date.minusDays(1)] ?: return@mapNotNull null
                (c >= median) to m.toDouble()
            }
            compare(pairs, 7, 20.0)?.let { (hi, lo, d) ->
                out += Insight("corr-caffeine", InsightKind.CORRELATION, "Caffeina e sonno",
                    "Dopo i giorni con più caffeina (da $median mg) dormi in media ${hm(hi)}, contro ${hm(lo)}: ${if (d < 0) "${abs(d).roundToInt()} min in meno" else "${d.roundToInt()} min in più"}." + effectSuffix(pairs), if (d < 0) Mood.WARN else Mood.NEUTRAL)
            }
        }

        // Allenamento serale → sonno
        val lateDays = i.workouts.filter { it.startHour >= 20 }.map { it.date }.toSet()
        val workDays = i.workouts.map { it.date }.toSet()
        val late = healthy.filter { it.date >= from }.mapNotNull { p ->
            val m = p.asleepMin?.takeIf { it > 0 } ?: return@mapNotNull null
            val y = p.date.minusDays(1)
            if (y !in workDays) null else (y in lateDays) to m.toDouble()
        }
        compare(late, 7, 20.0)?.let { (l, e, d) ->
            out += Insight("corr-late", InsightKind.CORRELATION, "Allenamento serale e sonno",
                "Dopo un allenamento dalle 20 in poi dormi ${hm(l)}, contro ${hm(e)} dopo uno più presto (${if (d < 0) "−" else "+"}${abs(d).roundToInt()} min)." + effectSuffix(late), if (d < 0) Mood.WARN else Mood.GOOD)
        }

        // Giornata intensa → recupero del giorno dopo
        val hard = healthy.filter { it.date >= from }.mapNotNull { p ->
            val r = p.recovery ?: return@mapNotNull null
            val y = byDate[p.date.minusDays(1)] ?: return@mapNotNull null
            if (y.strain <= 0) null else (y.strain >= 14.0) to r.toDouble()
        }
        compare(hard, 7, 8.0)?.let { (h, e, d) ->
            out += Insight("corr-hard", InsightKind.CORRELATION, "Giornate intense e recupero",
                "Dopo una giornata con sforzo da 14 in su il recupero è ${h.roundToInt()}%, contro ${e.roundToInt()}% dopo giornate più leggere." + effectSuffix(hard), if (d < 0) Mood.NEUTRAL else Mood.GOOD)
        }
        return out
    }

    // ---- Tendenze e obiettivi ----

    fun trends(i: InsightInput): List<Insight> {
        val out = ArrayList<Insight>()
        val cur = i.points.between(i.today.minusDays(29), i.today)
        val prev = i.points.between(i.today.minusDays(59), i.today.minusDays(30))

        val steps = avg(cur.filter { it.steps > 0 }.map { it.steps.toDouble() })
        val stepsP = avg(prev.filter { it.steps > 0 }.map { it.steps.toDouble() })
        if (steps != null && cur.count { it.steps > 0 } >= 7) out += Insight("trend-steps", InsightKind.TREND, "Passi",
            "Media di 30 giorni: %,.0f al giorno (%d%% dell'obiettivo)".format(steps, (steps * 100 / STEP_GOAL).roundToInt()) +
                (stepsP?.let { " · prima %,.0f".format(it) } ?: ""), if (steps >= STEP_GOAL) Mood.GOOD else Mood.NEUTRAL)

        val sl = avg(cur.mapNotNull { it.asleepMin?.takeIf { m -> m > 0 }?.toDouble() })
        if (sl != null && cur.count { (it.asleepMin ?: 0) > 0 } >= 7) {
            // Il confronto con l'obiettivo resta sulla sola notte: il pisolino non la sostituisce.
            val gap = i.sleepTargetH * 60 - sl
            val rest = avg(cur.mapNotNull { it.restMin() }) ?: sl
            val total = if (cur.any { it.restMin() != null && it.napMin > 0 }) "${hm(rest)} con i riposi, solo notte ${hm(sl)}" else hm(sl)
            out += Insight("trend-sleep", InsightKind.TREND, "Sonno",
                "Media di 30 giorni: $total" + if (gap > 15) " (${hm(gap)} sotto l'obiettivo)" else " (in linea con l'obiettivo)", if (gap > 30) Mood.WARN else Mood.GOOD)
        }

        val wPer = { a: LocalDate, b: LocalDate -> i.workouts.count { it.date in a..b } / 4.0 }
        val wc = wPer(i.today.minusDays(27), i.today); val wp = wPer(i.today.minusDays(55), i.today.minusDays(28))
        if (wc > 0 || wp > 0) out += Insight("trend-workouts", InsightKind.TREND, "Allenamenti",
            "%.1f a settimana nelle ultime 4 settimane, %.1f nelle 4 prima.".format(wc, wp), if (wc > wp) Mood.GOOD else Mood.NEUTRAL)

        val ws = i.weights.filter { it.first in i.today.minusDays(29)..i.today }.sortedBy { it.first }
        if (ws.size >= 2) {
            val d = ws.last().second - ws.first().second
            val goal = i.weightGoalKg
            val text = "%s%.1f kg in 30 giorni (ora %.1f kg)".format(if (d > 0) "+" else if (d < 0) "−" else "", abs(d), ws.last().second) +
                (goal?.let { g -> val left = ws.last().second - g; if (abs(left) < 0.1) " · obiettivo raggiunto" else " · mancano %.1f kg all'obiettivo di %.1f".format(abs(left), g) } ?: "")
            val toward = goal?.let { g -> if (ws.last().second > g) d < 0 else d > 0 }
            out += Insight("trend-weight", InsightKind.TREND, "Peso", text, if (toward == true) Mood.GOOD else if (toward == false && abs(d) >= 0.3) Mood.WARN else Mood.NEUTRAL)
        }
        return out
    }
}
