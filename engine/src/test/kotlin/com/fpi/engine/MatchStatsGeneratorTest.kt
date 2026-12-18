package com.fpi.engine

import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.MatchInput
import com.fpi.engine.model.Position
import com.fpi.engine.model.StatGroup
import com.fpi.engine.model.StatKey
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.rating.StatsValidator
import com.fpi.engine.simulator.MatchStatsGenerator
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class MatchStatsGeneratorTest {

    @Test fun generatedStatsAreAlwaysCoherent() {
        var n = 0
        for (pos in Position.entries) for (lvl in Level.entries) for (diff in MatchDifficulty.entries)
            for (minutes in listOf(15, 45, 70, 90, 120)) for (seed in 0L until 8L) {
                val s = MatchStatsGenerator.generate(pos, lvl, diff, minutes, seed)
                val issues = StatsValidator.validate(s, minutes)
                assertTrue("$pos $lvl $diff $minutes $seed -> $issues", issues.isEmpty())
                n++
            }
        assertTrue(n > 5000)
    }

    @Test fun fillsEveryRelevantField() {
        for (pos in Position.entries) {
            val s = MatchStatsGenerator.generate(pos, Level.AMATEUR, MatchDifficulty.BALANCED, 90, 1)
            val expected = MatchStatsGenerator.relevantGroups(pos).flatMap { StatKey.byGroup(it) }.toSet()
            assertEquals(pos.name, expected, s.keys)
            if (pos != Position.GOALKEEPER) assertFalse(StatKey.SAVES in s)
        }
        assertTrue(StatKey.byGroup(StatGroup.GARDIEN).all { it in MatchStatsGenerator.generate(Position.GOALKEEPER, Level.PRO, MatchDifficulty.HARD, 90, 3) })
    }

    @Test fun sameSeedGivesSameMatch() {
        val a = MatchStatsGenerator.generate(Position.STRIKER, Level.CONFIRMED, MatchDifficulty.BALANCED, 90, 99)
        val b = MatchStatsGenerator.generate(Position.STRIKER, Level.CONFIRMED, MatchDifficulty.BALANCED, 90, 99)
        assertEquals(a, b)
    }

    @Test fun ratingIsFullyReliableAndVaries() {
        val notes = (0L until 30L).map { seed ->
            val s = MatchStatsGenerator.generate(Position.CENTRAL_MID, Level.AMATEUR, MatchDifficulty.BALANCED, 90, seed)
            MatchRatingEngine.rate(MatchInput(seed, LocalDate.now(), Position.CENTRAL_MID, 90, MatchDifficulty.BALANCED, s), Level.AMATEUR)
        }
        notes.forEach { assertTrue(it.reliability >= 90.0); assertNotNull(it.overall) }
        val overall = notes.mapNotNull { it.overall }
        assertTrue("notes trop uniformes : $overall", overall.max() - overall.min() >= 8)
        assertTrue("moyenne hors plage plausible : ${overall.average()}", overall.average() in 30.0..80.0)
    }

    @Test fun higherLevelPlaysBetterOnAverage() {
        fun avg(level: Level) = (0L until 40L).map { seed ->
            val s = MatchStatsGenerator.generate(Position.RIGHT_WINGER, level, MatchDifficulty.BALANCED, 90, seed)
            s.getValue(StatKey.PASSES_COMPLETED) / s.getValue(StatKey.PASSES_ATTEMPTED)
        }.average()
        assertTrue(avg(Level.PRO) > avg(Level.BEGINNER))
    }
}
