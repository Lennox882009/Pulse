package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fotografia dei risultati delle formule PRIMA del refactoring della spec v2 (docs/formule-spec-v2.md).
 * Se uno di questi valori cambia, la modifica deve essere voluta e descritta in docs/formule.md.
 */
class FormulaBaselineTest {
    private val h = 3_600_000L

    @Test fun sleepScoreGoldenValues() {
        assertEquals(85, Scores.sleepScore(420, 480, 60, 70, true, 480))
        assertEquals(89, Scores.sleepScore(420, 480, 0, 0, false, 480))
        assertEquals(100, Scores.sleepScore(480, 500, 90, 100, true, 480))
    }

    @Test fun recoveryGoldenValue() {
        assertEquals(79, Scores.recovery(60.0, 50.0, 55.0, 60.0, 80, hrvLogStdDev = 0.2))
    }

    @Test fun strainGoldenValues() {
        assertEquals(8.2628, Scores.strain(100.0), 0.001)
        assertEquals(13.2745, Scores.strain(200.0), 0.001)
        assertEquals(0.0, Scores.strain(0.0), 0.0)
    }

    @Test fun trimpZoneBoundaries() {
        fun one(bpm: Int) = Scores.trimp(listOf(Instant.EPOCH to bpm), 200)
        assertEquals(0.0, one(99), 0.0)
        assertEquals(1.0, one(100), 0.0)
        assertEquals(2.0, one(120), 0.0)
        assertEquals(3.0, one(140), 0.0)
        assertEquals(4.0, one(160), 0.0)
        assertEquals(5.0, one(180), 0.0)
    }

    @Test fun trimpGapIsCappedAtFiveMinutes() {
        val s = listOf(Instant.EPOCH to 100, Instant.EPOCH.plusSeconds(600) to 100)
        assertEquals(6.0, Scores.trimp(s, 200), 0.0)
    }

    @Test fun strainGoalAndLabelThresholds() {
        assertEquals("leggera", Scores.strainGoal(33).label)
        assertEquals("moderata", Scores.strainGoal(34).label)
        assertEquals("moderata", Scores.strainGoal(66).label)
        assertEquals("impegnativa", Scores.strainGoal(67).label)
        assertEquals("moderata", Scores.strainGoal(null).label)
        assertEquals("Basso", Scores.recoveryLabel(33))
        assertEquals("Discreto", Scores.recoveryLabel(34))
        assertEquals("Discreto", Scores.recoveryLabel(66))
        assertEquals("Ottimo", Scores.recoveryLabel(67))
    }

    @Test fun tanakaMaxHr() {
        assertEquals(180, Scores.estimatedMaxHr(40))
    }

    @Test fun calibrationGoldenValues() {
        val w = List(8) { WorkoutSample(10.0, 4) }
        assertEquals(1.1832, Calibration.strainFactor(w), 0.0001)
        val m = List(8) { MorningSample(50, 4) }
        assertEquals(10, Calibration.recoveryShift(m))
        assertEquals(1.0, Calibration.strainFactor(emptyList()), 0.0)
        assertEquals(0, Calibration.recoveryShift(emptyList()))
    }

    @Test fun muscleFatigueGoldenValues() {
        val now = 100 * h
        val load = MuscleLoad(now - 31 * h, now - 30 * h, "Petto", mapOf("chest" to 10.0))
        val normal = MuscleRecovery.compute(listOf(load), now).states.getValue("chest")
        // 10 serie: 48 h x 1,6 = 76,8 h; ne sono passate 30.
        assertEquals(0.6094, normal.fatigue, 0.0001)
        assertEquals(47, normal.hoursLeft)
        assertEquals("Affaticato", MuscleRecovery.statusText(normal))
        val slower = MuscleRecovery.compute(listOf(load), now, personal = mapOf("chest|" to 1.2)).states.getValue("chest")
        assertEquals(0.6745, slower.fatigue, 0.0001)
        assertEquals(63, slower.hoursLeft)
    }

    @Test fun muscleMapHasSixteenGroupsAndOneBaseTime() {
        assertEquals(16, MuscleRecovery.all.size)
        assertEquals(48.0, MuscleRecovery.BASE_HOURS, 0.0)
        assertEquals(28.8, MuscleRecovery.neededHours(0.0), 0.0001)
        assertEquals(57.6, MuscleRecovery.neededHours(6.0), 0.0001)
        assertEquals(76.8, MuscleRecovery.neededHours(14.0), 0.0001)
    }

    @Test fun trainingLoadWarning() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 13)
        fun w(daysBack: Long, strain: Double): WorkoutItem {
            val start = today.minusDays(daysBack).atTime(12, 0).atZone(zone).toInstant()
            return WorkoutItem("x", start, start.plusSeconds(3600), null, null, strain, null)
        }
        val list = listOf(w(0, 10.0), w(8, 5.0), w(15, 5.0), w(22, 5.0))
        val s = TrainingLoad.summarize(list, today, 50, zone)
        assertEquals(5.0, s.baseline, 0.0001)
        assertEquals(2.0, s.ratio!!, 0.0001)
        assertTrue(s.warning)
        assertFalse(TrainingLoad.summarize(list, today, 0, zone).warning)
    }

    @Test fun sleepPlanGoldenValues() {
        val p = SleepPlanner.plan(120, 5, 480, 420, null)
        assertEquals(30, p.extraMin)
        assertEquals(510, p.needMin)
        assertEquals(420, p.wakeMin)
        assertEquals(22 * 60 + 15, p.bedtimeMin)
        val early = SleepPlanner.plan(120, 5, 480, 420, 480)
        assertEquals(390, early.wakeMin)
        assertEquals(21 * 60 + 45, early.bedtimeMin)
        assertEquals(45, SleepPlanner.plan(1000, 7, 480, 420, null).extraMin)
    }

    @Test fun goalCalcGoldenValues() {
        val r = GoalCalc.compute(SetupInput("male", 30, 180, 80f, "maintain", 80f, "normal", "mid", 3, 8f))
        assertEquals(1780, r.bmr)
        assertEquals(2532, r.tdee)
        assertEquals(2530, r.kcal)
        assertEquals(130, r.protein)
        assertEquals(70, r.fat)
        assertEquals(345, r.carbs)
    }
}

class PulseThresholdsTest {
    @Test fun bandBoundaries() {
        assertEquals(RecoveryBand.LOW, PulseThresholds.band(0))
        assertEquals(RecoveryBand.LOW, PulseThresholds.band(33))
        assertEquals(RecoveryBand.FAIR, PulseThresholds.band(34))
        assertEquals(RecoveryBand.FAIR, PulseThresholds.band(66))
        assertEquals(RecoveryBand.GOOD, PulseThresholds.band(67))
        assertEquals(RecoveryBand.GOOD, PulseThresholds.band(100))
        assertEquals("Basso", PulseThresholds.label(33))
        assertEquals("Ottimo", PulseThresholds.label(67))
        assertTrue(PulseThresholds.isLow(33))
        assertFalse(PulseThresholds.isLow(34))
        assertFalse(PulseThresholds.isLow(null))
    }
}

class EstimateInfoTest {
    @Test fun fewDaysMeansInsufficientWithCount() {
        val i = EstimateInfo.recovery(null, 3, 0.0, true, false, true)
        assertEquals(Sufficiency.INSUFFICIENT, i.sufficiency)
        assertEquals(Confidence.LOW, i.confidence)
        assertTrue(i.displayMessage.startsWith("Dati non ancora sufficienti (3/7)"))
        assertEquals("HRV e sonno", i.sourceSummary)
    }

    @Test fun sensorsReadyButFewVotesStaysStandard() {
        val i = EstimateInfo.recovery(70, 7, 3.0, true, true, true)
        assertEquals(Sufficiency.STANDARD, i.sufficiency)
        assertEquals("Baseline sensori attiva · Dati feedback non ancora sufficienti (3/5) per calibrazione personale", i.displayMessage)
        assertEquals("HRV, FC a riposo e sonno", i.sourceSummary)
    }

    @Test fun votesThresholds() {
        assertEquals(Sufficiency.STANDARD, EstimateInfo.recovery(70, 7, 4.9, true, true, true).sufficiency)
        assertEquals(Sufficiency.CALIBRATING, EstimateInfo.recovery(70, 7, 5.0, true, true, true).sufficiency)
        assertEquals(Sufficiency.CALIBRATING, EstimateInfo.recovery(70, 7, 7.9, true, true, true).sufficiency)
        assertEquals(Sufficiency.CALIBRATED, EstimateInfo.recovery(70, 7, 8.0, true, true, true).sufficiency)
    }

    @Test fun confidenceDependsOnCoverageNotOnScore() {
        assertEquals(Confidence.HIGH, EstimateInfo.recovery(20, 7, 6.0, true, true, true).confidence)
        assertEquals(Confidence.HIGH, EstimateInfo.recovery(95, 7, 6.0, true, true, true).confidence)
        assertEquals(Confidence.MEDIUM, EstimateInfo.recovery(70, 7, 0.0, true, false, true).confidence)
        assertEquals(Confidence.LOW, EstimateInfo.recovery(70, 7, 0.0, false, false, true).confidence)
    }

    @Test fun noSignalSource() {
        assertEquals("nessun segnale disponibile", EstimateInfo.sources(false, false, false))
    }
}

class SleepFeedbackTest {
    private val zone = java.time.ZoneId.of("Europe/Rome")
    private val today = java.time.LocalDate.of(2026, 12, 14)
    private fun at(h: Int) = today.atTime(h, 0).atZone(zone).toInstant()

    @org.junit.Test fun askedOnlyAfterANightEndedToday() {
        val q = FeedbackQueue.planSleep(today, at(6), 420, 85, at(8).toEpochMilli(), zone)
        org.junit.Assert.assertNotNull(q)
        org.junit.Assert.assertEquals("sleep:2026-12-14", q!!.dedupeKey)
        org.junit.Assert.assertEquals(FeedbackKind.SLEEP, q.kind)
        org.junit.Assert.assertEquals(FeedbackQueue.endOfDayMs(today, zone), q.expiresAt)
        org.junit.Assert.assertTrue(q.contextJson.contains("\"asleepMin\":420"))
    }

    @org.junit.Test fun notAskedWithoutFreshSleepOrBeforeFive() {
        org.junit.Assert.assertNull(FeedbackQueue.planSleep(today, null, 420, 85, at(8).toEpochMilli(), zone))
        org.junit.Assert.assertNull(FeedbackQueue.planSleep(today, at(6).minusSeconds(86_400), 420, 85, at(8).toEpochMilli(), zone))
        org.junit.Assert.assertNull(FeedbackQueue.planSleep(today, at(4), 420, 85, at(4).plusSeconds(600).toEpochMilli(), zone))
        org.junit.Assert.assertNull(FeedbackQueue.planSleep(today, at(6), 0, 85, at(8).toEpochMilli(), zone))
    }

    @org.junit.Test fun noNightsMeansStandardPlan() {
        val p = SleepPlanner.plan(0, 0, 480, null, null)
        org.junit.Assert.assertTrue(p.standardOnly)
        org.junit.Assert.assertEquals(0, p.extraMin)
        org.junit.Assert.assertFalse(SleepPlanner.plan(60, 3, 480, null, null).standardOnly)
    }

    @org.junit.Test fun extraRoundsDown() {
        // debito 119 min: 119/4 = 29 -> 25 minuti, mai 30
        org.junit.Assert.assertEquals(25, SleepPlanner.plan(119, 5, 480, null, null).extraMin)
    }
}

class DomsTest {
    private val h = 3_600_000L
    private val now = 1_000_000L * h

    private fun load(id: String?, endAgoH: Long, sets: Map<String, Double>) = MuscleLoad(now - (endAgoH + 1) * h, now - endAgoH * h, "Gambe", sets, id)

    private val zone = java.time.ZoneId.of("Europe/Rome")
    private val workoutDay = java.time.LocalDate.of(2026, 12, 20)
    private fun at(day: Long, hour: Int) = workoutDay.plusDays(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private val end = at(0, 18)
    private fun gym(sets: Map<String, Double>, id: String? = "a") = MuscleLoad(end - h, end, "Gambe", sets, id)
    private fun plan(nowMs: Long, loads: List<MuscleLoad>, blocked: Set<String> = emptySet(), answers: List<DomsAnswer> = emptyList()) =
        FeedbackQueue.planDoms(loads, blocked, answers, nowMs, 8 * 60, 20 * 60, zone)

    @org.junit.Test fun askedMorningAndEveningFromTheNextDayForFourDays() {
        val l = listOf(gym(mapOf("quadriceps" to 6.0, "calves" to 2.0)))
        org.junit.Assert.assertTrue(plan(at(0, 21), l).isEmpty()) // lo stesso giorno
        org.junit.Assert.assertTrue(plan(at(1, 7), l).isEmpty()) // ancora la sera dell'allenamento
        val morning = plan(at(1, 9), l).single()
        org.junit.Assert.assertEquals("doms:quadriceps:2026-12-21:mattina", morning.dedupeKey)
        org.junit.Assert.assertEquals("MUSCOLO:quadriceps", morning.category)
        org.junit.Assert.assertEquals(at(1, 8), morning.dueAt)
        org.junit.Assert.assertEquals(at(1, 20), morning.expiresAt)
        org.junit.Assert.assertEquals("doms:quadriceps:2026-12-21:sera", plan(at(1, 22), l).single().dedupeKey)
        org.junit.Assert.assertEquals(1, plan(at(4, 21), l).size)
        org.junit.Assert.assertTrue(plan(at(5, 9), l).isEmpty())
    }

    @org.junit.Test fun stopsWhenTheSorenessIsGone() {
        val l = listOf(gym(mapOf("quadriceps" to 6.0)))
        org.junit.Assert.assertEquals(1, plan(at(2, 9), l, answers = listOf(DomsAnswer("quadriceps", "a", 2, at(1, 9)))).size)
        org.junit.Assert.assertTrue(plan(at(2, 9), l, answers = listOf(DomsAnswer("quadriceps", "a", 1, at(1, 9)))).isEmpty())
    }

    @org.junit.Test fun smallLoadsAndInjuredMusclesAreSkipped() {
        val l = gym(mapOf("quadriceps" to 6.0, "calves" to 4.0))
        org.junit.Assert.assertTrue(plan(at(1, 9), listOf(l), setOf("quadriceps"))[0].contextJson.contains("calves"))
        org.junit.Assert.assertTrue(plan(at(1, 9), listOf(gym(mapOf("quadriceps" to 6.0))), setOf("quadriceps")).isEmpty())
        org.junit.Assert.assertTrue(plan(at(1, 9), listOf(gym(mapOf("chest" to 2.0)), gym(mapOf("chest" to 6.0), null))).isEmpty())
    }

    private fun episode(id: String, vararg answers: Pair<Int, Int>) =
        answers.map { (afterH, soreness) -> DomsAnswer("chest", id, soreness, now + afterH * h, now, 48.0) }

    @org.junit.Test fun oneQuestionPerMuscleForAllRecentWorkouts() {
        fun session(id: String, day: Long, sport: String, sets: Double) =
            MuscleLoad(at(day, 17), at(day, 18), id, mapOf("quadriceps" to sets), id, sport = sport)
        val loads = listOf(session("basket1", 0, "sport:8", 6.0), session("gambe", 1, "palestra", 6.0), session("basket2", 1, "sport:8", 6.0))
        val item = plan(at(2, 9), loads).single()
        org.junit.Assert.assertEquals("doms:quadriceps:2026-12-22:mattina", item.dedupeKey)
        org.junit.Assert.assertEquals("basket1", item.sourceId)
        org.junit.Assert.assertTrue(item.contextJson.contains("basket1 (") && item.contextJson.contains("gambe (") && item.contextJson.contains("basket2 ("))
        org.junit.Assert.assertTrue(item.contextJson.contains("\"sport:8\":0.667") && item.contextJson.contains("\"palestra\":0.333"))
        // Una risposta «passato» data prima dell'ultimo lavoro non chiude la domanda; una data dopo sì.
        org.junit.Assert.assertEquals(1, plan(at(2, 9), loads, answers = listOf(DomsAnswer("quadriceps", "basket1", 0, at(1, 9)))).size)
        org.junit.Assert.assertTrue(plan(at(2, 22), loads, answers = listOf(DomsAnswer("quadriceps", "basket1", 1, at(2, 9)))).isEmpty())
    }

    @org.junit.Test fun eachSportLearnsOnItsOwn() {
        fun sore(n: Int, sports: Map<String, Double>, from: Int = 1) =
            (from until from + n).flatMap { episode("w$it", 50 to 4).map { a -> a.copy(sports = sports) } }
        val basket = DomsInfo.factors(sore(5, mapOf("sport:8" to 1.0)), now + 60 * h)
        org.junit.Assert.assertEquals(setOf("chest|sport:8"), basket.keys)
        // Episodi misti contano a metà: cinque non bastano, dieci sì, per tutti e due gli sport.
        val half = mapOf("sport:8" to 0.5, "palestra" to 0.5)
        org.junit.Assert.assertTrue(DomsInfo.factors(sore(5, half), now + 60 * h).isEmpty())
        org.junit.Assert.assertEquals(setOf("chest|sport:8", "chest|palestra"), DomsInfo.factors(sore(10, half), now + 60 * h).keys)
    }

    @org.junit.Test fun episodeSaysIfTheEstimateWasShortOrLong() {
        org.junit.Assert.assertEquals(1, DomsInfo.signal(episode("w", 14 to 4, 50 to 3, 62 to 0))) // fa male oltre le 48 h
        org.junit.Assert.assertEquals(-1, DomsInfo.signal(episode("w", 14 to 3, 26 to 1))) // passato ben prima
        org.junit.Assert.assertEquals(0, DomsInfo.signal(episode("w", 26 to 3, 44 to 1))) // circa come stimato
        org.junit.Assert.assertNull(DomsInfo.signal(episode("w", 14 to 3))) // poi non hai più risposto
        org.junit.Assert.assertNull(DomsInfo.signal(listOf(DomsAnswer("chest", "w", 4, now)))) // risposta vecchia
    }

    @org.junit.Test fun factorOnlyAfterFiveEpisodesAndStaysSmall() {
        fun sore(n: Int) = (1..n).flatMap { episode("hevy-w$it", 50 to 4) }
        org.junit.Assert.assertTrue(DomsInfo.factors(sore(4), now + 60 * h).isEmpty())
        val five = DomsInfo.factors(sore(5), now + 60 * h).getValue("chest|palestra")
        org.junit.Assert.assertEquals(1.023, five, 0.001)
        org.junit.Assert.assertEquals(1.2, DomsInfo.factors(sore(20), now + 60 * h).getValue("chest|palestra"), 0.001)
        val early = (1..20).flatMap { episode("hevy-w$it", 14 to 0) }
        org.junit.Assert.assertEquals(1 / 1.2, DomsInfo.factors(early, now + 60 * h).getValue("chest|palestra"), 0.001)
    }

    @org.junit.Test fun atMostTwoDomsVisible() {
        val items = (1..4).map { i ->
            FeedbackItemEntity("d$i", FeedbackKind.DOMS, "MUSCOLO:chest", "w$i", 0, 0, 100L + i, FeedbackStatus.OPEN, 50, 10, "k$i", 1, 1, "{}", null, null, null, null, 0)
        }
        org.junit.Assert.assertEquals(2, FeedbackQueue.visible(items, null, 50).size)
    }

    @org.junit.Test fun latestAnswerIsShownForAWeek() {
        val a = listOf(
            DomsAnswer("chest", "w1", 4, now - 30 * h), DomsAnswer("chest", "w2", 2, now - 2 * h),
            DomsAnswer("calves", "w3", 3, now - 20 * 24 * h),
        )
        org.junit.Assert.assertEquals(2, DomsInfo.latest(a, "chest", now)!!.soreness)
        org.junit.Assert.assertNull(DomsInfo.latest(a, "calves", now)) // troppo vecchia
        org.junit.Assert.assertEquals(listOf("chest"), DomsInfo.recent(a, now).map { it.muscle })
        org.junit.Assert.assertEquals("Dolore segnalato: 2/5", DomsInfo.label(DomsInfo.latest(a, "chest", now)!!))
    }

    @org.junit.Test fun noLoadIsDeclared() {
        val l = MuscleLoad(now - 30 * h, now - 29 * h, "Petto", mapOf("chest" to 6.0))
        org.junit.Assert.assertFalse(MuscleRecovery.compute(emptyList(), now).hasLoads)
        org.junit.Assert.assertTrue(MuscleRecovery.compute(listOf(l), now).hasLoads)
    }
}

class NutritionTrendTest {
    private val today = java.time.LocalDate.of(2026, 12, 14)
    private val zone = java.time.ZoneId.of("Europe/Rome")

    private fun weights(n: Int, perWeek: Double, step: Int = 1) =
        (0 until n).map { i -> today.minusDays((n - 1 - i) * step.toLong()) to 80.0 + perWeek / 7.0 * (i * step) }

    @org.junit.Test fun ewmaTrendLagsBehindALinearChange() {
        // con alfa 0,15 la tendenza segue il peso in ritardo: la pendenza stimata ha lo stesso segno ma è più piccola in valore assoluto
        val t = NutritionTrend.weightTrend(weights(25, -0.35), today)
        org.junit.Assert.assertTrue(t.kgPerWeek!! < 0)
        org.junit.Assert.assertTrue(t.kgPerWeek!! > -0.35)
        org.junit.Assert.assertEquals(25, t.weighIns)
    }

    @org.junit.Test fun flatWeightHasZeroTrend() {
        org.junit.Assert.assertEquals(0.0, NutritionTrend.weightTrend(weights(20, 0.0), today).kgPerWeek!!, 1e-9)
    }

    @org.junit.Test fun trendHandComputedOnShortSeries() {
        // 10 pesate a giorni alterni su 18 giorni: 80, 80, ... poi 79 all'ultima. Ricalcolo a mano della EWMA.
        val days = (0 until 10).map { today.minusDays(18L - 2 * it) }
        val kg = List(9) { 80.0 } + 79.0
        var tr = kg[0]; for (i in 1 until 10) tr += 0.15 * (kg[i] - tr)
        val t = NutritionTrend.weightTrend(days.zip(kg), today)
        org.junit.Assert.assertEquals(7.0 * (tr - 80.0) / 18, t.kgPerWeek!!, 1e-9)
    }

    @org.junit.Test fun notEnoughWeighInsOrSpanGivesNoTrend() {
        org.junit.Assert.assertNull(NutritionTrend.weightTrend(weights(9, -0.35), today).kgPerWeek)        // 9 pesate
        org.junit.Assert.assertNull(NutritionTrend.weightTrend(weights(17, -0.35), today).kgPerWeek)       // arco di 16 giorni
        org.junit.Assert.assertNotNull(NutritionTrend.weightTrend(weights(19, -0.35), today).kgPerWeek)    // arco di 18 giorni
        val dup = (0 until 14).map { today.minusDays((it / 2).toLong()) to 80.0 }
        org.junit.Assert.assertNull(NutritionTrend.weightTrend(dup, today).kgPerWeek)                      // 7 giorni distinti
    }

    private fun meal(d: java.time.LocalDate, id: Long, h: Int, kcal: Int) =
        FoodEntry(id, "x", kcal, 0, 0, 0, d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli())

    private fun day(d: java.time.LocalDate, id: Long, kcalPerMeal: Int) = listOf(8, 13, 20).mapIndexed { i, h -> meal(d, id * 10 + i, h, kcalPerMeal) }

    @org.junit.Test fun completenessRule() {
        val d = today
        val bmr = 1700 // soglia 1105 kcal
        // due fasce con 5 ore tra la prima e l'ultima e calorie sufficienti
        org.junit.Assert.assertTrue(NutritionTrend.isComplete(listOf(meal(d, 1, 8, 600), meal(d, 2, 14, 700)), null, bmr, zone))
        // stesse calorie ma una sola fascia e due alimenti: non completo
        org.junit.Assert.assertFalse(NutritionTrend.isComplete(listOf(meal(d, 1, 8, 600), meal(d, 2, 9, 700)), null, bmr, zone))
        // tre alimenti nella stessa fascia bastano
        org.junit.Assert.assertTrue(NutritionTrend.isComplete(listOf(meal(d, 1, 8, 400), meal(d, 2, 9, 400), meal(d, 3, 10, 400)), null, bmr, zone))
        // sotto 0,65 x BMR non è completo anche con tanti alimenti
        org.junit.Assert.assertFalse(NutritionTrend.isComplete(listOf(meal(d, 1, 8, 100), meal(d, 2, 13, 100), meal(d, 3, 20, 100)), null, bmr, zone))
        // fasce diverse ma meno di 4 ore (10:30 e 11:30) e due alimenti: non completo
        org.junit.Assert.assertFalse(NutritionTrend.isComplete(listOf(meal(d, 1, 10, 700), meal(d, 2, 11, 700)), null, bmr, zone))
    }

    @org.junit.Test fun userFlagsWin() {
        val few = listOf(meal(today, 1, 8, 200))
        org.junit.Assert.assertTrue(NutritionTrend.isComplete(few, DiaryStatus.COMPLETE, 1700, zone))
        org.junit.Assert.assertFalse(NutritionTrend.isComplete(day(today, 1, 700), DiaryStatus.INCOMPLETE, 1700, zone))
        // un giorno segnato completo ma senza voci non conta zero calorie
        org.junit.Assert.assertFalse(NutritionTrend.isComplete(emptyList(), DiaryStatus.COMPLETE, 1700, zone))
    }

    @org.junit.Test fun incompleteDaysAreNotCountedAndMessageIsExact() {
        val food = (0 until 10).flatMap { day(today.minusDays(it.toLong()), it.toLong(), 700) } +
            FoodEntry(999, "x", 3000, 0, 0, 0, today.minusDays(12).atTime(13, 0).atZone(zone).toInstant().toEpochMilli())
        val e = NutritionTrend.estimate(food, weights(20, 0.0), today, zone)
        org.junit.Assert.assertEquals(10, e.completeDays)
        org.junit.Assert.assertNull(e.observedKcal)
        org.junit.Assert.assertEquals("Dati diario non ancora sufficienti (10/16 giorni completi) — obiettivo standard", e.message(2500))
    }

    @org.junit.Test fun observedTdeeSubtractsWeightChangeAndRoundsTo25() {
        val food = (0 until 25).flatMap { day(today.minusDays(it.toLong()), it.toLong(), 700) } // 2100 kcal al giorno
        val steady = NutritionTrend.estimate(food, weights(20, 0.0), today, zone)
        org.junit.Assert.assertEquals(2100, steady.observedKcal)
        val losing = NutritionTrend.estimate(food, weights(25, -0.5), today, zone)
        org.junit.Assert.assertTrue(losing.observedKcal!! > 2100)
        org.junit.Assert.assertEquals(0, losing.observedKcal!! % 25)
    }

    @org.junit.Test fun afterSicknessOnlyTheFollowingDaysCount() {
        val food = (0 until 28).flatMap { day(today.minusDays(it.toLong()), it.toLong(), 700) }
        fun fever(healed: Long) = SickDays(listOf(HealthIssue(
            id = 1, type = IssueType.ILLNESS, title = "Febbre", severity = 3, startDate = today.minusDays(healed + 3).toString(),
            plannedDays = 3, closedDate = today.minusDays(healed).toString(), createdAt = 0, updatedAt = 0,
        )))
        // guarito 10 giorni fa, 2 di margine: contano solo gli ultimi 8
        val recent = NutritionTrend.estimate(food, weights(20, 0.0), today, zone, sick = fever(10))
        org.junit.Assert.assertEquals(8, recent.completeDays)
        org.junit.Assert.assertNull(recent.observedKcal)
        org.junit.Assert.assertEquals(
            "Dati diario non ancora sufficienti (8/16 giorni completi) — obiettivo standard. Conto solo i giorni dopo il malessere.",
            recent.message(2500),
        )
        // con 22 giorni di arco dopo il malessere la stima torna
        val later = NutritionTrend.estimate(food, weights(28, 0.0), today, zone, sick = fever(24))
        org.junit.Assert.assertEquals(22, later.completeDays)
        org.junit.Assert.assertEquals(2100, later.observedKcal)
        org.junit.Assert.assertTrue(later.message(2500).endsWith("conferma. Conto solo i giorni dopo il malessere."))
        // malessere finito prima della finestra: non cambia niente
        org.junit.Assert.assertFalse(NutritionTrend.estimate(food, weights(20, 0.0), today, zone, sick = fever(40)).afterSickness)
    }

    @org.junit.Test fun confidenceNeedsManyCompleteDaysAndWeighIns() {
        val w = weights(20, 0.0)
        val food22 = (0 until 22).flatMap { day(today.minusDays(it.toLong()), it.toLong(), 700) }
        val food18 = (0 until 18).flatMap { day(today.minusDays(it.toLong()), it.toLong(), 700) }
        org.junit.Assert.assertEquals(TdeeConfidence.HIGH, NutritionTrend.estimate(food22, w, today, zone).confidence)
        org.junit.Assert.assertEquals(TdeeConfidence.MEDIUM, NutritionTrend.estimate(food18, w, today, zone).confidence)
        // 22 giorni ma solo 11 pesate (a giorni alterni, su 20 giorni): confidenza media
        val w11 = (0 until 11).map { today.minusDays(20L - 2 * it) to 80.0 }
        org.junit.Assert.assertEquals(TdeeConfidence.MEDIUM, NutritionTrend.estimate(food22, w11, today, zone).confidence)
    }
}

class TdeeUpdateTest {
    private val today = java.time.LocalDate.of(2026, 12, 14)

    @org.junit.Test fun needsSevenConsecutiveHighDays() {
        val six = (0 until 6).map { today.minusDays(it.toLong()) }.toSet()
        val seven = (0 until 7).map { today.minusDays(it.toLong()) }.toSet()
        org.junit.Assert.assertEquals(6, TdeeUpdate.consecutiveHigh(six, today))
        org.junit.Assert.assertNull(TdeeUpdate.step(2500, 2800, 6, 0))
        org.junit.Assert.assertEquals(100, TdeeUpdate.step(2500, 2800, 7, 0))
        org.junit.Assert.assertEquals(7, TdeeUpdate.consecutiveHigh(seven, today))
        // un buco spezza la serie
        org.junit.Assert.assertEquals(2, TdeeUpdate.consecutiveHigh(setOf(today, today.minusDays(1), today.minusDays(3)), today))
    }

    @org.junit.Test fun differenceUnderOneHundredProposesNothing() {
        org.junit.Assert.assertNull(TdeeUpdate.step(2500, 2575, 10, 0))
        org.junit.Assert.assertEquals(100, TdeeUpdate.step(2500, 2600, 10, 0))
        org.junit.Assert.assertEquals(-100, TdeeUpdate.step(2500, 2300, 10, 0))
    }

    @org.junit.Test fun stepIsCappedAt100AndAt300In28Days() {
        org.junit.Assert.assertEquals(100, TdeeUpdate.step(2000, 3000, 10, 0))
        org.junit.Assert.assertEquals(100, TdeeUpdate.step(2000, 3000, 10, 200))   // arriva a 300
        org.junit.Assert.assertNull(TdeeUpdate.step(2000, 3000, 10, 300))          // già al limite
        org.junit.Assert.assertEquals(-100, TdeeUpdate.step(2000, 1000, 10, 200))   // verso l'altra parte: il totale scende a 100
        org.junit.Assert.assertEquals(50, TdeeUpdate.step(2000, 3000, 10, 250))     // restano 50 di margine
    }
}

class DoubleCountingTest {
    private val input = SetupInput("male", 30, 180, 80f, "maintain", 80f, "normal", "mid", 3, 8f)

    @org.junit.Test fun setupWithoutSessionsIsLowerByTheAverage() {
        val with = GoalCalc.compute(input, includeSessions = true)
        val without = GoalCalc.compute(input, includeSessions = false)
        org.junit.Assert.assertEquals(2532, with.tdee)
        org.junit.Assert.assertEquals(2403, without.tdee) // 1780 x 1,35 = 2403
        org.junit.Assert.assertTrue(with.includesSessions)
        org.junit.Assert.assertFalse(without.includesSessions)
    }

    @org.junit.Test fun bonusDoesNotAddOnTopOfTheAverage() {
        // base 2530 con 129 kcal di media allenamenti dentro, giorno con 500 kcal bruciate: bonus 300
        val g = GoalAdjust.compute(2530, 130, 345, 70, 500, false, true, baseSessionKcal = 129)
        org.junit.Assert.assertEquals(2530 - 129 + 300, g.kcal)
        org.junit.Assert.assertEquals(345 - 32 + (300 * 0.65 / 4).let { Math.round(it).toInt() }, g.carbs)
        // giorno di riposo: la base scende della media
        org.junit.Assert.assertEquals(2530 - 129, GoalAdjust.compute(2530, 130, 345, 70, 0, false, true, 129).kcal)
        // opzione spenta o base senza media: nessun cambiamento
        org.junit.Assert.assertEquals(2530, GoalAdjust.compute(2530, 130, 345, 70, 0, false, false, 129).kcal)
        org.junit.Assert.assertEquals(2530, GoalAdjust.compute(2530, 130, 345, 70, 0, false, true, 0).kcal)
    }
}

class EffectSizeTest {
    @org.junit.Test fun hedgesGMatchesHandComputation() {
        // gruppi 10,12,14 e 6,8,10: d = 4/2 = 2; g = 2 * (1 - 3/(4*6-9)) = 2 * 0,8 = 1,6
        org.junit.Assert.assertEquals(1.6, EffectSize.hedgesG(listOf(10.0, 12.0, 14.0), listOf(6.0, 8.0, 10.0))!!, 1e-9)
        org.junit.Assert.assertNull(EffectSize.hedgesG(listOf(1.0, 1.0, 1.0), listOf(1.0, 1.0, 1.0)))
        org.junit.Assert.assertNull(EffectSize.hedgesG(listOf(1.0), listOf(1.0, 2.0)))
    }

    private val a = listOf(10.0, 12.0, 14.0, 11.0, 13.0, 15.0, 12.0, 14.0)
    private val b = listOf(6.0, 8.0, 10.0, 7.0, 9.0, 11.0, 8.0, 10.0)

    @org.junit.Test fun belowSevenDaysNoResult() {
        org.junit.Assert.assertNull(EffectSize.effect(a.take(6), b))
        org.junit.Assert.assertNull(EffectSize.effect(a, b.take(6)))
        org.junit.Assert.assertNotNull(EffectSize.effect(a.take(7), b.take(7)))
    }

    @org.junit.Test fun bootstrapIsSeededAndContainsEstimate() {
        val e1 = EffectSize.effect(a, b)!!
        val e2 = EffectSize.effect(a, b)!!
        org.junit.Assert.assertEquals(e1.lo!!, e2.lo!!, 0.0)
        org.junit.Assert.assertEquals(e1.hi!!, e2.hi!!, 0.0)
        org.junit.Assert.assertTrue(e1.lo!! < e1.g && e1.g < e1.hi!!)
        org.junit.Assert.assertEquals(4.0, e1.meanDiff, 1e-9)
        org.junit.Assert.assertFalse(e1.uncertain)
        org.junit.Assert.assertTrue(e1.relevant)
        org.junit.Assert.assertTrue(e1.text().contains("Evidenza rilevante"))
        org.junit.Assert.assertTrue(e1.text().contains("non dimostra la causa"))
    }

    @org.junit.Test fun noRealDifferenceIsNotRelevant() {
        val x = listOf(10.0, 12.0, 11.0, 13.0, 9.0, 12.0, 10.0, 12.0); val y = listOf(11.0, 10.0, 12.0, 9.0, 13.0, 11.0, 12.0, 10.0)
        val e = EffectSize.effect(x, y)!!
        org.junit.Assert.assertTrue(e.uncertain)
        org.junit.Assert.assertFalse(e.relevant)
        org.junit.Assert.assertTrue(e.text().contains("Nessuna associazione chiara"))
    }

    @org.junit.Test fun smallEffectIsNotRelevantEvenIfIntervalExcludesZero() {
        // g piccolo (< 0,35) con dispersione quasi nulla: intervallo lontano da zero ma effetto trascurabile
        val e = Effect(g = 0.2, lo = 0.05, hi = 0.4, n1 = 10, n0 = 10, meanDiff = 1.0)
        org.junit.Assert.assertFalse(e.uncertain)
        org.junit.Assert.assertFalse(e.relevant)
    }

    @org.junit.Test fun blockBootstrapWorksOnSlowSeries() {
        // serie con andamento lento: l'intervallo esiste ed è ordinato
        val slow1 = (0 until 21).map { 10.0 + it * 0.5 }
        val slow0 = (0 until 21).map { 8.0 + it * 0.5 }
        val e = EffectSize.effect(slow1, slow0)!!
        org.junit.Assert.assertTrue(e.hi!! - e.lo!! > 0.0)
        org.junit.Assert.assertEquals(21, e.n1)
    }
}

class BaselineAnomalyTest {
    private val today = java.time.LocalDate.of(2026, 12, 14)
    private fun flat(v: Double, noise: List<Double> = listOf(0.0, 1.0, -1.0, 0.5, -0.5, 2.0, -2.0), days: Int = 28) =
        (1..days).associate { today.minusDays(it.toLong()) to v + noise[it % noise.size] }

    @org.junit.Test fun robustZAndMadZero() {
        org.junit.Assert.assertEquals(0.0, BaselineAnomaly.robustZ(50.0, listOf(48.0, 50.0, 52.0, 49.0, 51.0))!!, 1e-9)
        org.junit.Assert.assertTrue(BaselineAnomaly.robustZ(80.0, listOf(48.0, 50.0, 52.0, 49.0, 51.0))!! > 3)
        // tutti uguali: nessuna informazione
        org.junit.Assert.assertNull(BaselineAnomaly.robustZ(60.0, listOf(50.0, 50.0, 50.0)))
        // MAD zero ma con qualche scarto: si usa lo scarto medio assoluto
        org.junit.Assert.assertNotNull(BaselineAnomaly.robustZ(60.0, listOf(50.0, 50.0, 50.0, 50.0, 51.0)))
    }

    @org.junit.Test fun twoDifferentGroupsOnSameDayRaiseAnAlert() {
        val hrv = flat(60.0) + (today to 20.0)
        val sleep = flat(450.0, listOf(0.0, 10.0, -10.0, 5.0, -5.0, 15.0, -15.0)) + (today to 200.0)
        val r = BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to hrv, BaselineSignal.SLEEP to sleep), today)
        org.junit.Assert.assertTrue(r.alert)
        org.junit.Assert.assertEquals(setOf(BaselineSignal.HRV, BaselineSignal.SLEEP), r.flagged.keys)
        org.junit.Assert.assertTrue(BaselineSignal.RESP in r.missing)
    }

    @org.junit.Test fun hrvAndRhrAreTheSameGroupSoNoAlert() {
        val hrv = flat(60.0) + (today to 20.0)
        val rhr = flat(55.0) + (today to 85.0)
        org.junit.Assert.assertFalse(BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to hrv, BaselineSignal.RHR to rhr), today).alert)
    }

    @org.junit.Test fun singleSignalAlertsOnlyIfPersistentThreeDays() {
        val one = flat(60.0) + (today to 20.0)
        org.junit.Assert.assertFalse(BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to one), today).alert)
        val three = flat(60.0) + (0..2).associate { today.minusDays(it.toLong()) to 20.0 }
        // i giorni anomali precedenti entrano nella baseline dei successivi ma il mediano resta ~60
        org.junit.Assert.assertTrue(BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to three), today).alert)
    }

    @org.junit.Test fun fewerThanSevenDaysOrImplausibleValuesAreIgnored() {
        val short = (1..5).associate { today.minusDays(it.toLong()) to 60.0 + it } + (today to 10.0)
        val r = BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to short), today)
        org.junit.Assert.assertTrue(r.available.isEmpty())
        val absurd = flat(60.0) + (today to 5000.0)
        org.junit.Assert.assertTrue(BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to absurd), today).flagged.isEmpty())
    }
}

class FitbitAirTest {
    private val t0 = java.time.Instant.parse("2026-12-10T10:00:00Z")
    private fun at(sec: Long) = t0.plusSeconds(sec)
    private val today = java.time.LocalDate.of(2026, 12, 14)

    @org.junit.Test fun heartRateIsClippedToTheHevyWindow() {
        val samples = (-60..400 step 2).map { at(it.toLong()) to 100 + it % 7 }
        val start = at(0); val end = at(300)
        val clipped = HeartRateZones.clip(samples, start, end)
        org.junit.Assert.assertTrue(clipped.all { !it.first.isBefore(start) && !it.first.isAfter(end) })
        org.junit.Assert.assertEquals(start, clipped.first().first)
        org.junit.Assert.assertEquals(end, clipped.last().first)
        org.junit.Assert.assertEquals(151, clipped.size)
        org.junit.Assert.assertTrue(HeartRateZones.clip(samples, at(1000), at(2000)).isEmpty())
    }

    @org.junit.Test fun singleHrPeakDoesNotMoveStrength() {
        val base = (0..1800 step 2).map { at(it.toLong()) to 118 }
        val spike = base.toMutableList().also { it[400] = it[400].first to 190 }
        val s0 = Scores.strain(Scores.trimp(base, 190))
        val s1 = Scores.strain(Scores.trimp(spike, 190))
        org.junit.Assert.assertEquals(s0, s1, 0.05)
        // e senza campioni non c'è nessun valore inventato
        org.junit.Assert.assertEquals(0.0, Scores.trimp(emptyList(), 190), 0.0)
    }

    private fun sleep(min: Int) = SleepSummary(at(0), at(min * 60L), min, min, 0, 0, 0, 0, false, 80)

    @org.junit.Test fun hrvNeedsASleepOfAtLeastThreeHours() {
        val recs = listOf(at(600) to 55.0, at(1200) to 65.0)
        org.junit.Assert.assertEquals(60.0, HrvNights.night(recs, sleep(180))!!, 1e-9)
        org.junit.Assert.assertNull(HrvNights.night(recs, sleep(179)))
        org.junit.Assert.assertNull(HrvNights.night(recs, null))
        // misure fuori dal sonno non contano: niente HRV di giorno
        org.junit.Assert.assertNull(HrvNights.night(listOf(at(99_999) to 70.0), sleep(420)))
    }

    @org.junit.Test fun hrvWrittenAtWakeBelongsToTheNight() {
        val night = sleep(420)
        val end = night.end
        // La misura scritta nell'istante del risveglio, o poco dopo, è quella della notte.
        org.junit.Assert.assertEquals(70.0, HrvNights.night(listOf(end to 70.0), night)!!, 1e-9)
        org.junit.Assert.assertEquals(72.0, HrvNights.night(listOf(end.plusSeconds(600) to 72.0), night)!!, 1e-9)
        // Se ce n'è una nel sonno, quelle successive non entrano.
        org.junit.Assert.assertEquals(50.0, HrvNights.night(listOf(at(600) to 50.0, end.plusSeconds(600) to 90.0), night)!!, 1e-9)
        // Oltre tre ore dal risveglio è una misura di giorno.
        org.junit.Assert.assertNull(HrvNights.night(listOf(end.plusSeconds(3 * 3600 + 1) to 70.0), night))
    }

    @org.junit.Test fun missingHrvKeepsBaselineAndRecoveryHonest() {
        val d = { n: Int -> today.minusDays(n.toLong()) }
        val nights = (1..10).associate { d(it) to 60.0 + it % 3 }
        val withNull = HrvNights.byDay(
            (1..10).map { at(1) to 60.0 + it % 3 },
            (1..10).associate { d(it) to sleep(420) } + (d(0) to sleep(120)),
        )
        org.junit.Assert.assertFalse(d(0) in withNull) // notte corta: il giorno non ha HRV e non entra nella baseline
        val b1 = Baselines.forDate(today, nights, emptyMap(), nights.keys)
        val b2 = Baselines.forDate(today, nights, emptyMap(), nights.keys)
        org.junit.Assert.assertEquals(b1.hrvBase!!, b2.hrvBase!!, 0.0)
        // senza HRV il Recupero si calcola solo da frequenza a riposo e sonno
        org.junit.Assert.assertNotNull(Scores.recovery(null, b1.hrvBase, 55.0, 56.0, 85, b1.hrvLogStdDev))
        org.junit.Assert.assertTrue(HrvNights.MISSING_TEXT.startsWith("HRV: dati non ancora sufficienti"))
    }

    private fun flat(v: Double, days: Int = 28) = (1..days).associate { today.minusDays(it.toLong()) to v + (it % 5 - 2) * 0.1 }

    @org.junit.Test fun missingSecondarySignalsDoNotRaiseOrCrash() {
        val hrv = (1..28).associate { today.minusDays(it.toLong()) to 60.0 + it % 5 } + (today to 20.0)
        val r = BaselineAnomaly.detect(mapOf(BaselineSignal.HRV to hrv), today)
        org.junit.Assert.assertFalse(r.alert)
        org.junit.Assert.assertTrue(BaselineSignal.SPO2 in r.missing && BaselineSignal.RESP in r.missing && BaselineSignal.SKIN_TEMP in r.missing)
        org.junit.Assert.assertFalse(BaselineAnomaly.detect(emptyMap(), today).alert)
    }

    @org.junit.Test fun skinTemperatureWorksOnDeltaNotAbsoluteDegrees() {
        // scostamenti piccoli e poi un giorno a +1,8 °C insieme a un sonno cortissimo: due gruppi diversi, avviso
        val temp = flat(0.0) + (today to 1.8)
        val sleep = (1..28).associate { today.minusDays(it.toLong()) to 450.0 + (it % 5 - 2) * 10.0 } + (today to 200.0)
        org.junit.Assert.assertTrue(BaselineAnomaly.detect(mapOf(BaselineSignal.SKIN_TEMP to temp, BaselineSignal.SLEEP to sleep), today).alert)
        // un valore assoluto in gradi (36,6) non è uno scostamento plausibile: ignorato, niente falso allarme
        val absolute = flat(36.5) + (today to 38.0)
        val r = BaselineAnomaly.detect(mapOf(BaselineSignal.SKIN_TEMP to absolute), today)
        org.junit.Assert.assertTrue(r.available.isEmpty() && !r.alert)
    }
}
