package com.fpi.engine

import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Category
import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.MatchInput
import com.fpi.engine.model.Metric
import com.fpi.engine.model.Position
import com.fpi.engine.model.StatKey
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.rating.MetricCalculator
import com.fpi.engine.rating.Reliability
import com.fpi.engine.rating.Severity
import com.fpi.engine.rating.StatsValidator
import com.fpi.engine.training.Skill
import org.junit.Assert.*
import org.junit.Test

class MatchRatingTest {

    @Test fun passAccuracyIsComputed() {
        val o = MetricCalculator.compute(Metric.PASS_ACCURACY, mapOf(StatKey.PASSES_COMPLETED to 26.0, StatKey.PASSES_ATTEMPTED to 40.0), 90)
        assertEquals(65.0, (o as MetricCalculator.Outcome.Value).v, 0.001)
    }

    @Test fun per90NormalizationUsesFloorOf30Minutes() {
        val o = MetricCalculator.compute(Metric.TACKLES, mapOf(StatKey.TACKLES_WON to 2.0), 10) as MetricCalculator.Outcome.Value
        assertEquals(6.0, o.v, 0.001) // 2 × 90 / 30, pas 2 × 90 / 10 = 18
        val o2 = MetricCalculator.compute(Metric.TACKLES, mapOf(StatKey.TACKLES_WON to 2.0), 45) as MetricCalculator.Outcome.Value
        assertEquals(4.0, o2.v, 0.001)
    }

    @Test fun smallSampleIsNotScored() {
        val o = MetricCalculator.compute(Metric.PASS_ACCURACY, mapOf(StatKey.PASSES_COMPLETED to 1.0, StatKey.PASSES_ATTEMPTED to 2.0), 90)
        assertTrue(o is MetricCalculator.Outcome.InsufficientSample)
    }

    @Test fun scoreInterpolationAndInversion() {
        assertEquals(50.0, MatchRatingEngine.scoreValue(75.0, 60.0, 90.0), 0.001)
        assertEquals(0.0, MatchRatingEngine.scoreValue(40.0, 60.0, 90.0), 0.001)
        assertEquals(100.0, MatchRatingEngine.scoreValue(95.0, 60.0, 90.0), 0.001)
        // inversé : ballons perdus, faible = 18, excellent = 4
        assertEquals(50.0, MatchRatingEngine.scoreValue(11.0, 18.0, 4.0), 0.001)
        assertEquals(100.0, MatchRatingEngine.scoreValue(2.0, 18.0, 4.0), 0.001)
    }

    @Test fun ratingIsDeterministic() {
        val m = TestData.fullMatch(1, TestData.TODAY)
        assertEquals(MatchRatingEngine.rate(m, Level.CONFIRMED), MatchRatingEngine.rate(m, Level.CONFIRMED))
    }

    @Test fun missingStatsAreNotPenalized() {
        val full = TestData.fullMatch(1, TestData.TODAY)
        // On retire toutes les statistiques physiques : la note technique ne doit pas bouger.
        val partial = full.copy(stats = full.stats.filterKeys { it.group != com.fpi.engine.model.StatGroup.PHYSIQUE })
        val a = MatchRatingEngine.rate(full, Level.CONFIRMED)
        val b = MatchRatingEngine.rate(partial, Level.CONFIRMED)
        assertEquals(a.categoryScore(Category.TECHNIQUE), b.categoryScore(Category.TECHNIQUE))
        assertNull(b.categoryScore(Category.PHYSIQUE))
        assertTrue(b.reliability < a.reliability)
        assertTrue(b.missingStats.contains(StatKey.DISTANCE_KM))
        // La note générale est une moyenne sur les catégories disponibles, pas une moyenne avec des zéros.
        val avail = Category.MATCH.filter { b.categoryScore(it) != null }
        val w = avail.sumOf { MatchRatingEngine.categoryWeight(Position.CENTRAL_MID, it) }
        val expected = avail.sumOf { b.categoryScore(it)!! * MatchRatingEngine.categoryWeight(Position.CENTRAL_MID, it) } / w
        assertEquals(expected, b.overall!!, 0.11)
    }

    @Test fun emptyMatchHasNoOverall() {
        val r = MatchRatingEngine.rate(MatchInput(1, TestData.TODAY, Position.STRIKER, 90, MatchDifficulty.BALANCED, emptyMap()), Level.AMATEUR)
        assertNull(r.overall)
        assertEquals(0.0, r.reliability, 0.001)
        assertEquals(Reliability.LOW, r.reliabilityLevel)
    }

    @Test fun positionChangesEvaluation() {
        val stats = TestData.fullMatch(1, TestData.TODAY).stats
        val cb = MatchRatingEngine.rate(MatchInput(1, TestData.TODAY, Position.CENTER_BACK, 90, MatchDifficulty.BALANCED, stats), Level.CONFIRMED)
        val st = MatchRatingEngine.rate(MatchInput(1, TestData.TODAY, Position.STRIKER, 90, MatchDifficulty.BALANCED, stats), Level.CONFIRMED)
        assertNotEquals(cb.overall, st.overall)
        // Les dégagements ne comptent pas pour un avant-centre.
        assertNull(st.metricScore(Metric.CLEARANCES))
        assertNotNull(cb.metricScore(Metric.CLEARANCES))
    }

    @Test fun levelAndDifficultyAdjustBenchmarks() {
        val (pBeg, gBeg) = MatchRatingEngine.benchmark(Metric.SPRINTS, Position.STRIKER, Level.BEGINNER, MatchDifficulty.BALANCED)
        val (pPro, gPro) = MatchRatingEngine.benchmark(Metric.SPRINTS, Position.STRIKER, Level.PRO, MatchDifficulty.BALANCED)
        assertTrue(gBeg < gPro && pBeg < pPro)
        val (_, gHard) = MatchRatingEngine.benchmark(Metric.PASS_ACCURACY, Position.CENTRAL_MID, Level.CONFIRMED, MatchDifficulty.VERY_HARD)
        assertTrue(gHard < 90.0)
    }

    @Test fun wingerExampleFromSpecification() {
        val ctx = TestData.winger
        val rm = TestData.rated(TestData.wingerExample())
        val a = InsightEngine.analyze(rm, emptyList(), ctx)
        val weakMetrics = a.weaknesses.map { it.metric }
        assertTrue(Metric.DRIBBLE_SUCCESS in weakMetrics)
        val allSkills = InsightEngine.weaknesses(rm.rating, ctx.copy()).let { list -> list + InsightEngine.recurringWeaknesses(listOf(rm), ctx) }.flatMap { it.skills }.toSet()
        assertTrue(Skill.DRIBBLING in allSkills)
        val metricsBelow = rm.rating.metrics.filter { it.score < 60 }.map { it.metric }
        assertTrue(Metric.PASS_ACCURACY in metricsBelow)
        assertTrue(Metric.HI_DISTANCE in metricsBelow)
        assertTrue(Metric.BALLS_LOST in metricsBelow)
        // Chaque recommandation est expliquée et propose des exercices.
        a.weaknesses.forEach { assertTrue(it.interpretation.isNotBlank()); assertTrue(it.exerciseIds.isNotEmpty()) }
    }

    @Test fun regularityNeedsThreeMatches() {
        assertNull(MatchRatingEngine.regularity(listOf(60.0, 70.0)))
        assertEquals(100.0, MatchRatingEngine.regularity(listOf(60.0, 60.0, 60.0))!!, 0.001)
        assertTrue(MatchRatingEngine.regularity(listOf(40.0, 80.0, 60.0))!! < 100.0)
    }

    @Test fun validatorBlocksIncoherentInputs() {
        val issues = StatsValidator.validate(mapOf(StatKey.PASSES_COMPLETED to 30.0, StatKey.PASSES_ATTEMPTED to 20.0), 90)
        assertTrue(StatsValidator.hasBlockingErrors(issues))
        val hi = StatsValidator.validate(mapOf(StatKey.DISTANCE_KM to 5.0, StatKey.HIGH_INTENSITY_KM to 6.0 / 2 * 2.5), 90)
        assertTrue(hi.any { it.severity == Severity.ERROR })
        val ok = StatsValidator.validate(mapOf(StatKey.PASSES_COMPLETED to 20.0, StatKey.PASSES_ATTEMPTED to 30.0), 90)
        assertFalse(StatsValidator.hasBlockingErrors(ok))
        val warn = StatsValidator.validate(mapOf(StatKey.GOALS to 2.0, StatKey.SHOTS_ON_TARGET to 1.0), 90)
        assertTrue(warn.any { it.severity == Severity.WARNING } && !StatsValidator.hasBlockingErrors(warn))
        assertTrue(StatsValidator.hasBlockingErrors(StatsValidator.validate(mapOf(StatKey.GOALS to 1.5), 90)))
        assertTrue(StatsValidator.hasBlockingErrors(StatsValidator.validate(mapOf(StatKey.DISTANCE_KM to 15.0), 30)))
        assertTrue(StatsValidator.hasBlockingErrors(StatsValidator.validate(emptyMap(), 0)))
    }
}
