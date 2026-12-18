package com.fpi.engine

import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Goal
import com.fpi.engine.model.Metric
import com.fpi.engine.model.Position
import com.fpi.engine.progress.Period
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.progress.Trend
import com.fpi.engine.readiness.ReadinessEngine
import com.fpi.engine.readiness.ReadinessInput
import com.fpi.engine.readiness.ReadinessLevel
import org.junit.Assert.*
import org.junit.Test

class IndicesTest {
    private val today = TestData.TODAY

    private fun series(qualities: List<Double>, spacingDays: Long = 7) = qualities.mapIndexed { i, q ->
        TestData.rated(TestData.fullMatch(i + 1L, today.minusDays((qualities.size - 1 - i) * spacingDays), quality = q))
    }

    @Test fun noMatchNoIndex() {
        val r = ProgressIndexEngine.report(emptyList(), Position.CENTRAL_MID, emptyList(), today)
        assertNull(r.current)
        assertTrue(r.series.isEmpty())
    }

    @Test fun indexInRangeAndDeterministic() {
        val h = series(listOf(0.8, 0.9, 1.0, 1.1, 1.2, 1.3))
        val a = ProgressIndexEngine.report(h, Position.CENTRAL_MID, emptyList(), today)
        val b = ProgressIndexEngine.report(h, Position.CENTRAL_MID, emptyList(), today)
        assertEquals(a, b)
        assertTrue(a.current!!.index in 0.0..100.0)
    }

    @Test fun improvingPlayerHasHigherIndexThanDecliningPlayer() {
        val up = series(listOf(0.7, 0.8, 0.9, 1.0, 1.1, 1.2, 1.3, 1.4))
        val down = series(listOf(1.4, 1.3, 1.2, 1.1, 1.0, 0.9, 0.8, 0.7))
        val iUp = ProgressIndexEngine.report(up, Position.CENTRAL_MID, emptyList(), today)
        val iDown = ProgressIndexEngine.report(down, Position.CENTRAL_MID, emptyList(), today)
        assertTrue(iUp.current!!.index > iDown.current!!.index)
        assertTrue(iUp.delta30!! > 0)
        assertTrue(iDown.delta30!! < 0)
        assertTrue(iUp.skills.any { it.trend == Trend.IMPROVING })
    }

    @Test fun stablePlayerTrendIsFlat() {
        // 8 simulations : la régularité est déjà disponible 30 jours plus tôt, l'indice doit rester constant.
        val flat = series(List(8) { 1.0 })
        val r = ProgressIndexEngine.report(flat, Position.CENTRAL_MID, emptyList(), today)
        assertEquals(0.0, r.delta30!!, 0.5)
        assertTrue(r.skills.all { it.trend == Trend.STAGNANT })
    }

    @Test fun reliabilityGrowsWithMatchCount() {
        val few = ProgressIndexEngine.report(series(listOf(1.0, 1.0)), Position.CENTRAL_MID, emptyList(), today)
        val many = ProgressIndexEngine.report(series(List(8) { 1.0 }), Position.CENTRAL_MID, emptyList(), today)
        assertTrue(many.current!!.reliability > few.current!!.reliability)
        assertTrue(few.notes.isNotEmpty())
    }

    @Test fun goalsAreEvaluated() {
        val h = series(listOf(1.0, 1.0, 1.0))
        val reached = Goal(1, Metric.PASS_ACCURACY, 70.0, today.minusDays(100))
        val missed = Goal(2, Metric.PASS_ACCURACY, 95.0, today.minusDays(100))
        val st = ProgressIndexEngine.evaluateGoals(listOf(reached, missed), h)
        assertTrue(st[0].achieved); assertFalse(st[1].achieved)
        val withGoal = ProgressIndexEngine.snapshot(h, Position.CENTRAL_MID, listOf(reached), today)!!
        assertEquals(100.0, withGoal.components[ProgressIndexEngine.GOALS_KEY]!!, 0.001)
        // Atteinte partielle : entre 0 et 100, jamais négative.
        val partial = ProgressIndexEngine.attainment(st[1])!!
        assertTrue(partial in 0.0..99.9)
    }

    @Test fun addingAGoalDoesNotCreateArtificialDrop() {
        val h = series(List(8) { 1.0 })
        val g = Goal(1, Metric.PASS_ACCURACY, 99.0, today) // objectif créé aujourd'hui, non atteint
        val r = ProgressIndexEngine.report(h, Position.CENTRAL_MID, listOf(g), today)
        assertEquals(0.0, r.delta30 ?: 0.0, 0.5)
    }

    @Test fun progressNarrativeMentionsEvolution() {
        val up = series(listOf(0.7, 0.8, 0.9, 1.0, 1.1, 1.2, 1.3, 1.4))
        val r = ProgressIndexEngine.report(up, Position.CENTRAL_MID, emptyList(), today, Period.MONTH)
        val text = InsightEngine.progressNarrative(r, "les 30 derniers jours")
        assertTrue(text, text.contains("augmenté"))
    }

    @Test fun readinessLevels() {
        val good = ReadinessEngine.compute(ReadinessInput(today, 8.5, 5, 2, 1, 9, 9, 3, 3, 0, false), 22)
        assertEquals(ReadinessLevel.HIGH, good.level)
        val bad = ReadinessEngine.compute(ReadinessInput(today, 5.0, 2, 9, 5, 3, 2, 9, 9, 2, false), 22)
        assertTrue(bad.level == ReadinessLevel.ALERT || bad.level == ReadinessLevel.RECOVERY)
        assertTrue(good.score!! > bad.score!!)
    }

    @Test fun severePainCapsScoreAndAdvisesDoctor() {
        val r = ReadinessEngine.compute(ReadinessInput(today, 9.0, 5, 1, 8, 10, 10, 1, 1, 0, false), 22)
        assertTrue(r.score!! <= 39.0)
        assertTrue(r.medicalAdvice)
        assertTrue(r.recommendations.first().contains("médecin"))
    }

    @Test fun unusualFatigueCaps() {
        val r = ReadinessEngine.compute(ReadinessInput(today, 9.0, 5, 1, 0, 10, 10, 1, 1, 0, true), 22)
        assertEquals(49.0, r.score!!, 0.001)
    }

    @Test fun missingAnswersReduceReliabilityNotScore() {
        val full = ReadinessEngine.compute(ReadinessInput(today, 8.0, 4, 3, 2, 8, 8, 4, 4, 0, false), 22)
        val partial = ReadinessEngine.compute(ReadinessInput(today, sleepHours = 8.0, fatigue = 3, soreness = 2), 22)
        assertTrue(partial.reliability < full.reliability)
        assertNotNull(partial.score)
        val tooFew = ReadinessEngine.compute(ReadinessInput(today, motivation = 8), 22)
        assertNull(tooFew.score)
    }

    @Test fun minorsNeedMoreSleep() {
        val adult = ReadinessEngine.compute(ReadinessInput(today, sleepHours = 8.0, fatigue = 3, soreness = 2), 25)
        val minor = ReadinessEngine.compute(ReadinessInput(today, sleepHours = 8.0, fatigue = 3, soreness = 2), 15)
        assertTrue(minor.components["Durée du sommeil"]!! < adult.components["Durée du sommeil"]!!)
    }

    @Test fun persistentPainTriggersMedicalAdvice() {
        val hist = (1..3).map { ReadinessInput(today.minusDays(it.toLong()), 8.0, 4, 4, 5, 7, 6) }
        val r = ReadinessEngine.compute(ReadinessInput(today, 8.0, 4, 4, 5, 7, 6), 22, hist)
        assertTrue(r.medicalAdvice)
    }
}
