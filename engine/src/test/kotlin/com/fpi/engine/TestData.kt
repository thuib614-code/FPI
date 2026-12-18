package com.fpi.engine

import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.MatchInput
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.model.Position
import com.fpi.engine.model.StatKey
import com.fpi.engine.model.StatKey.*
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.rating.MatchRatingEngine
import java.time.LocalDate

object TestData {
    val TODAY: LocalDate = LocalDate.of(2026, 12, 18)

    /** Exemple du cahier des charges : ailier, 35 % dribbles, 65 % passes, peu d'intensité, ballons perdus. */
    fun wingerExample(id: Long = 1, date: LocalDate = TODAY) = MatchInput(
        id, date, Position.LEFT_WINGER, 90, MatchDifficulty.BALANCED,
        mapOf(
            PASSES_COMPLETED to 26.0, PASSES_ATTEMPTED to 40.0,
            DRIBBLES_COMPLETED to 7.0, DRIBBLES_ATTEMPTED to 20.0,
            HIGH_INTENSITY_KM to 0.35, SPRINTS to 5.0, BALLS_LOST to 20.0,
            KEY_PASSES to 1.0, SHOTS_ON_TARGET to 1.0, SHOTS_OFF_TARGET to 2.0,
        ),
    )

    fun fullMatch(id: Long, date: LocalDate, position: Position = Position.CENTRAL_MID, quality: Double = 1.0): MatchInput {
        fun q(v: Double) = Math.round(v * quality).toDouble()
        val stats = mutableMapOf<StatKey, Double>(
            PASSES_ATTEMPTED to 50.0, PASSES_COMPLETED to minOf(50.0, q(38.0)), KEY_PASSES to q(2.0), LONG_PASSES_COMPLETED to q(3.0),
            CROSSES_COMPLETED to q(1.0), DRIBBLES_ATTEMPTED to 6.0, DRIBBLES_COMPLETED to minOf(6.0, q(3.0)),
            DUELS_WON to q(6.0), DUELS_LOST to 5.0, CONTROLS_SUCCESSFUL to q(30.0), BALLS_LOST to 10.0, BALLS_RECOVERED to q(6.0),
            SHOTS_ON_TARGET to q(1.0), SHOTS_OFF_TARGET to 1.0, GOALS to 0.0, ASSISTS to 0.0, CHANCES_CREATED to q(2.0),
            DISTANCE_KM to 9.5, HIGH_INTENSITY_KM to 0.9, SPRINTS to 12.0, MAX_SPEED_KMH to 28.0, ACCELERATIONS to 18.0, DECELERATIONS to 16.0,
            TACKLES_WON to q(2.0), INTERCEPTIONS to q(2.0), CLEARANCES to 1.0, AERIAL_DUELS_WON to 1.0, DEFENSIVE_ERRORS to 0.0,
            POSITIONING to 6.0, INVOLVEMENT to 6.0, INSTRUCTIONS to 7.0, DECISION_MAKING to 6.0, AVAILABILITY to 6.0, OFF_BALL_MOVEMENT to 6.0, SPACE_OCCUPATION to 6.0,
        )
        return MatchInput(id, date, position, 90, MatchDifficulty.BALANCED, stats)
    }

    fun rated(m: MatchInput, level: Level = Level.CONFIRMED) = RatedMatch(m, MatchRatingEngine.rate(m, level))

    val winger = PlayerContext(Position.LEFT_WINGER, level = Level.CONFIRMED, ageYears = 22, heightCm = 178, weightKg = 70.0, trainingsPerWeek = 4)
    val midfielder = PlayerContext(Position.CENTRAL_MID, level = Level.CONFIRMED, ageYears = 24, heightCm = 180, weightKg = 74.0, trainingsPerWeek = 4)
}
