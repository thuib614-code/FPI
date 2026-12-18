package com.fpi.engine.simulator

import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.Position
import com.fpi.engine.model.PositionGroup
import com.fpi.engine.model.StatGroup
import com.fpi.engine.model.StatKey
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Génère automatiquement une feuille de statistiques FICTIVE et cohérente pour un match simulé.
 *
 * - Volumes de référence par 90 minutes propres à chaque famille de postes, ramenés à la durée de jeu.
 * - La qualité (précision, réussite) dépend du niveau du joueur et de la difficulté du match.
 * - Une « forme du jour » aléatoire crée de la variété d'un match à l'autre.
 * - Toutes les contraintes de [com.fpi.engine.rating.StatsValidator] sont respectées par construction
 *   (réussis ≤ tentés, buts ≤ tirs cadrés, passes décisives ≤ passes clés, haute intensité ≤ distance…).
 *
 * Ce sont des données simulées : elles ne représentent aucune mesure réelle.
 */
object MatchStatsGenerator {

    /** Index dans les tableaux ci-dessous : ordre de [PositionGroup] (GK, CB, FB, DM, CM, AM, W, ST). */
    private fun PositionGroup.i() = ordinal

    // Volumes par 90 minutes (niveau confirmé, match équilibré).
    private val PASSES = doubleArrayOf(28.0, 48.0, 44.0, 58.0, 56.0, 44.0, 34.0, 24.0)
    private val PASS_ACC = doubleArrayOf(0.66, 0.84, 0.78, 0.85, 0.84, 0.79, 0.76, 0.71)
    private val KEY_PASSES = doubleArrayOf(0.05, 0.4, 1.0, 0.8, 1.3, 2.2, 1.8, 1.2)
    private val LONG_SHARE = doubleArrayOf(0.35, 0.18, 0.10, 0.12, 0.10, 0.06, 0.05, 0.04)
    private val CROSSES = doubleArrayOf(0.0, 0.1, 1.4, 0.2, 0.4, 0.8, 1.6, 0.3)
    private val DRIBBLES = doubleArrayOf(0.1, 0.6, 2.0, 1.2, 2.0, 3.5, 5.0, 2.5)
    private val DUELS = doubleArrayOf(2.0, 12.0, 11.0, 13.0, 11.0, 9.0, 11.0, 14.0)
    private val CONTROLS = doubleArrayOf(18.0, 38.0, 38.0, 48.0, 48.0, 42.0, 38.0, 28.0)
    private val LOST = doubleArrayOf(4.0, 6.0, 10.0, 9.0, 10.0, 13.0, 15.0, 12.0)
    private val RECOVERED = doubleArrayOf(3.0, 7.0, 6.0, 9.0, 7.0, 5.0, 4.0, 3.0)
    private val SHOTS = doubleArrayOf(0.0, 0.5, 0.7, 0.8, 1.4, 2.4, 2.4, 3.4)
    private val DIST_KM = doubleArrayOf(5.5, 9.6, 10.4, 10.9, 11.1, 10.5, 10.2, 9.8)
    private val HI_SHARE = doubleArrayOf(0.04, 0.08, 0.12, 0.09, 0.10, 0.11, 0.14, 0.12)
    private val SPRINTS = doubleArrayOf(3.0, 12.0, 22.0, 14.0, 16.0, 18.0, 26.0, 22.0)
    private val SPEED_BONUS = doubleArrayOf(-3.0, 0.0, 1.0, -0.5, 0.0, 0.5, 1.5, 1.0)
    private val ACCEL = doubleArrayOf(15.0, 40.0, 55.0, 48.0, 52.0, 55.0, 60.0, 55.0)
    private val TACKLES = doubleArrayOf(0.1, 1.8, 2.0, 2.5, 1.7, 0.9, 0.8, 0.5)
    private val INTERCEPT = doubleArrayOf(0.3, 2.2, 1.6, 2.2, 1.4, 0.7, 0.5, 0.3)
    private val CLEAR = doubleArrayOf(3.0, 6.0, 2.5, 2.0, 1.0, 0.3, 0.3, 0.6)
    private val AERIAL = doubleArrayOf(1.0, 4.0, 1.5, 2.5, 1.2, 0.6, 0.5, 2.5)
    private val ERRORS = doubleArrayOf(0.3, 0.3, 0.3, 0.3, 0.2, 0.1, 0.1, 0.1)

    /** Groupes de statistiques pertinents pour le poste (le bloc gardien n'est rempli que pour un gardien). */
    fun relevantGroups(position: Position): List<StatGroup> =
        StatGroup.entries.filter { it != StatGroup.GARDIEN || position == Position.GOALKEEPER }

    fun generate(
        position: Position,
        level: Level,
        difficulty: MatchDifficulty,
        minutes: Int?,
        seed: Long = System.nanoTime(),
    ): Map<StatKey, Double> {
        val rnd = Random(seed)
        val g = position.group.i()
        val mins = (minutes ?: 90).coerceIn(1, 130)
        val t = mins / 90.0
        // Qualité 0..1 : niveau, adversaire et forme du jour.
        val form = rnd.nextDouble(-0.12, 0.12)
        val q = ((level.ordinal / 4.0) * 0.6 + 0.2 + (difficulty.factor - 1.0) * 1.5 + form).coerceIn(0.05, 0.95)
        // Volume : un niveau plus élevé et un match facile donnent plus de ballons.
        val vol = (0.75 + 0.25 * level.ordinal / 4.0) * (0.9 + 0.1 * difficulty.factor / 1.05) * (1.0 + form / 2)

        fun count(per90: Double, max: Double) = poisson(per90 * t * vol, rnd).toDouble().coerceAtMost(max)
        fun binom(n: Double, p: Double) = (0 until n.toInt()).count { rnd.nextDouble() < p.coerceIn(0.0, 1.0) }.toDouble()
        fun scale10(center: Double) = (center + rnd.nextDouble(-1.3, 1.3)).roundToInt().coerceIn(1, 10).toDouble()

        val s = linkedMapOf<StatKey, Double>()

        // --- Technique
        val passAtt = count(PASSES[g], StatKey.PASSES_ATTEMPTED.max)
        val passOk = binom(passAtt, PASS_ACC[g] + (q - 0.5) * 0.16)
        s[StatKey.PASSES_ATTEMPTED] = passAtt
        s[StatKey.PASSES_COMPLETED] = passOk
        s[StatKey.LONG_PASSES_COMPLETED] = binom(passOk, LONG_SHARE[g])
        val keyPasses = count(KEY_PASSES[g] * (0.7 + 0.6 * q), StatKey.KEY_PASSES.max).coerceAtMost(passAtt)
        s[StatKey.KEY_PASSES] = keyPasses
        s[StatKey.CROSSES_COMPLETED] = count(CROSSES[g] * (0.7 + 0.6 * q), StatKey.CROSSES_COMPLETED.max)
        val dribAtt = count(DRIBBLES[g], StatKey.DRIBBLES_ATTEMPTED.max)
        s[StatKey.DRIBBLES_ATTEMPTED] = dribAtt
        s[StatKey.DRIBBLES_COMPLETED] = binom(dribAtt, 0.38 + 0.3 * q)
        val duels = count(DUELS[g], 100.0)
        val duelsWon = binom(duels, 0.38 + 0.24 * q)
        s[StatKey.DUELS_WON] = duelsWon.coerceAtMost(StatKey.DUELS_WON.max)
        s[StatKey.DUELS_LOST] = (duels - duelsWon).coerceAtMost(StatKey.DUELS_LOST.max)
        s[StatKey.CONTROLS_SUCCESSFUL] = binom(count(CONTROLS[g], StatKey.CONTROLS_SUCCESSFUL.max), 0.8 + 0.15 * q)
        s[StatKey.BALLS_LOST] = count(LOST[g] * (1.35 - 0.7 * q), StatKey.BALLS_LOST.max)
        val shots = count(SHOTS[g], 40.0)
        val onTarget = binom(shots, 0.3 + 0.25 * q)
        s[StatKey.SHOTS_ON_TARGET] = onTarget.coerceAtMost(StatKey.SHOTS_ON_TARGET.max)
        s[StatKey.SHOTS_OFF_TARGET] = (shots - onTarget).coerceAtMost(StatKey.SHOTS_OFF_TARGET.max)
        s[StatKey.GOALS] = binom(s.getValue(StatKey.SHOTS_ON_TARGET), 0.2 + 0.2 * q)
        s[StatKey.ASSISTS] = binom(keyPasses, 0.08 + 0.1 * q)
        s[StatKey.CHANCES_CREATED] = (keyPasses + poisson(0.3 * t, rnd)).coerceAtMost(StatKey.CHANCES_CREATED.max)

        // --- Physique (estimations simulées, aucune mesure)
        val physLevel = 0.85 + 0.15 * level.ordinal / 4.0
        val dist = (DIST_KM[g] * t * physLevel * rnd.nextDouble(0.93, 1.07)).coerceAtMost(mins * 0.14)
        s[StatKey.DISTANCE_KM] = round1(dist)
        s[StatKey.HIGH_INTENSITY_KM] = round2((dist * HI_SHARE[g] * physLevel * rnd.nextDouble(0.8, 1.2)).coerceAtMost(StatKey.HIGH_INTENSITY_KM.max))
        s[StatKey.SPRINTS] = count(SPRINTS[g] * physLevel, StatKey.SPRINTS.max)
        s[StatKey.MAX_SPEED_KMH] = round1((26.5 + 5.0 * level.ordinal / 4.0 + SPEED_BONUS[g] + rnd.nextDouble(-1.0, 1.0)).coerceIn(20.0, 35.0))
        s[StatKey.ACCELERATIONS] = count(ACCEL[g] * physLevel, StatKey.ACCELERATIONS.max)
        s[StatKey.DECELERATIONS] = count(ACCEL[g] * 0.92 * physLevel, StatKey.DECELERATIONS.max)
        s[StatKey.FATIGUE] = (3.0 + 4.0 * t + (1.0 - difficulty.factor) * 10 + rnd.nextDouble(-1.0, 1.0)).roundToInt().coerceIn(1, 10).toDouble()

        // --- Défensif
        s[StatKey.BALLS_RECOVERED] = count(RECOVERED[g] * (0.8 + 0.4 * q), StatKey.BALLS_RECOVERED.max)
        s[StatKey.TACKLES_WON] = count(TACKLES[g] * (0.8 + 0.4 * q), StatKey.TACKLES_WON.max)
        s[StatKey.INTERCEPTIONS] = count(INTERCEPT[g] * (0.8 + 0.4 * q), StatKey.INTERCEPTIONS.max)
        s[StatKey.CLEARANCES] = count(CLEAR[g] / difficulty.factor, StatKey.CLEARANCES.max)
        s[StatKey.AERIAL_DUELS_WON] = count(AERIAL[g] * (0.8 + 0.4 * q), StatKey.AERIAL_DUELS_WON.max)
        s[StatKey.DEFENSIVE_ERRORS] = poisson(ERRORS[g] * t * (1.5 - q), rnd).toDouble().coerceAtMost(StatKey.DEFENSIVE_ERRORS.max)

        // --- Gardien
        if (position == Position.GOALKEEPER) {
            val faced = poisson(4.0 * t / difficulty.factor / difficulty.factor, rnd).toDouble().coerceAtMost(StatKey.SHOTS_FACED_ON_TARGET.max)
            s[StatKey.SHOTS_FACED_ON_TARGET] = faced
            s[StatKey.SAVES] = binom(faced, 0.6 + 0.2 * q)
        }

        // --- Tactique (auto-évaluation simulée /10)
        val c = 3.5 + 5.0 * q
        listOf(StatKey.POSITIONING, StatKey.INVOLVEMENT, StatKey.INSTRUCTIONS, StatKey.DECISION_MAKING,
            StatKey.AVAILABILITY, StatKey.OFF_BALL_MOVEMENT, StatKey.SPACE_OCCUPATION).forEach { s[it] = scale10(c) }

        return s
    }

    /** Tirage de Poisson (Knuth pour les petites moyennes, approximation normale au-delà). */
    private fun poisson(lambda: Double, rnd: Random): Int {
        if (lambda <= 0) return 0
        if (lambda > 30) {
            val u = rnd.nextDouble(1e-9, 1.0); val v = rnd.nextDouble()
            val z = sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
            return (lambda + z * sqrt(lambda)).roundToInt().coerceAtLeast(0)
        }
        val l = exp(-lambda); var k = 0; var p = 1.0
        do { k++; p *= rnd.nextDouble() } while (p > l)
        return k - 1
    }

    private fun round1(v: Double) = Math.round(v * 10) / 10.0
    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
