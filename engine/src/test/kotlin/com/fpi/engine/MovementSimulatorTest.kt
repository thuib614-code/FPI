package com.fpi.engine

import com.fpi.engine.heatmap.HeatPhase
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.heatmap.MovementSimulator
import com.fpi.engine.heatmap.TacticalSituation
import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.Position
import com.fpi.engine.simulator.MatchStatsGenerator
import org.junit.Assert.*
import org.junit.Test

class MovementSimulatorTest {

    private fun analysis(pos: Position, seed: Long, diff: MatchDifficulty = MatchDifficulty.BALANCED): com.fpi.engine.heatmap.HeatmapAnalysis {
        val stats = MatchStatsGenerator.generate(pos, Level.AMATEUR, diff, 90, seed)
        val sim = MovementSimulator.simulate(pos, stats, 90, diff, seed)
        assertTrue(sim.zones.isNotEmpty())
        return HeatmapEngine.analyze(HeatmapConfig(0, "t", pos, TacticalSituation.BALANCED, HeatPhase.FULL, sim.zones))!!
    }

    @Test fun everyPositionStaysCoherentWithItsRole() {
        for (pos in Position.entries) for (seed in 0L until 5L) {
            val a = analysis(pos, seed)
            assertTrue("$pos seed $seed : distance au rôle ${a.roleDistance}", a.roleDistance < 0.2)
        }
    }

    @Test fun strikerIsHigherThanCenterBack() {
        val st = (0L until 5L).map { analysis(Position.STRIKER, it).centroidX }.average()
        val cb = (0L until 5L).map { analysis(Position.CENTER_BACK, it).centroidX }.average()
        val gk = analysis(Position.GOALKEEPER, 1).centroidX
        assertTrue("$st vs $cb", st > cb + 30)
        assertTrue(gk < 20)
    }

    @Test fun wingersUseTheirFlank() {
        val right = analysis(Position.RIGHT_WINGER, 2)
        val left = analysis(Position.LEFT_WINGER, 2)
        assertTrue(right.lanes.third > right.lanes.first)
        assertTrue(left.lanes.first > left.lanes.third)
    }

    @Test fun deterministicAndVariesBetweenMatches() {
        val stats = MatchStatsGenerator.generate(Position.CENTRAL_MID, Level.AMATEUR, MatchDifficulty.BALANCED, 90, 5)
        val a = MovementSimulator.simulate(Position.CENTRAL_MID, stats, 90, MatchDifficulty.BALANCED, 42)
        val b = MovementSimulator.simulate(Position.CENTRAL_MID, stats, 90, MatchDifficulty.BALANCED, 42)
        val c = MovementSimulator.simulate(Position.CENTRAL_MID, stats, 90, MatchDifficulty.BALANCED, 43)
        assertEquals(a, b)
        assertNotEquals(a.zones, c.zones)
    }

    @Test fun hardMatchPushesTeamBack() {
        val easy = (0L until 6L).map { analysis(Position.CENTRAL_MID, it, MatchDifficulty.EASY).centroidX }.average()
        val hard = (0L until 6L).map { analysis(Position.CENTRAL_MID, it, MatchDifficulty.VERY_HARD).centroidX }.average()
        assertTrue("$easy vs $hard", easy > hard)
    }

    @Test fun worksWithEmptyStats() {
        assertTrue(MovementSimulator.simulate(Position.LEFT_BACK, emptyMap(), null, seed = 1).zones.isNotEmpty())
    }
}
