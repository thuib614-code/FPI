package com.fpi.engine.heatmap

import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.Position
import com.fpi.engine.model.PositionGroup
import com.fpi.engine.model.StatKey
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Simulation des DÉPLACEMENTS d'un joueur pendant un match fictif, pour produire sa heatmap.
 *
 * Aucune donnée réelle (ni GPS, ni vidéo, ni capteur) : la trajectoire est entièrement simulée.
 * Modèle (pas de 10 secondes) :
 *  - le joueur est attiré vers une position cible qui dépend de son poste et de la phase de jeu de l'équipe
 *    (attaque / défense, alternance aléatoire, possession plus faible quand le match est difficile) ;
 *  - il se décale vers le côté du ballon (le ballon se déplace lui-même aléatoirement en largeur) ;
 *  - les statistiques du match orientent la simulation : tirs, passes clés et dribbles le poussent vers l'avant,
 *    tacles, interceptions et dégagements le ramènent vers son but, les centres l'envoient sur les côtés,
 *    les sprints déclenchent des courses, la distance parcourue règle l'amplitude des mouvements ;
 *  - chaque action (tir, centre, dégagement, arrêt…) ajoute du temps passé dans la zone correspondante.
 * La trajectoire est ensuite agrégée en zones de chaleur (format [HeatZone]).
 */
object MovementSimulator {

    data class Result(val zones: List<HeatZone>, val samples: Int)

    private const val STEP_S = 10
    private const val GRID_X = 21
    private const val GRID_Y = 14

    // Poussée vers l'avant en attaque / repli en défense, par famille de postes (GK, CB, FB, DM, CM, AM, W, ST).
    private val ATTACK_PUSH = doubleArrayOf(0.05, 0.13, 0.24, 0.15, 0.18, 0.14, 0.12, 0.07)
    private val DEFENSE_DROP = doubleArrayOf(0.03, 0.07, 0.20, 0.14, 0.17, 0.18, 0.17, 0.12)
    private val BALL_SIDE = doubleArrayOf(0.10, 0.18, 0.08, 0.30, 0.32, 0.30, 0.10, 0.25)
    private val AMPLITUDE = doubleArrayOf(0.35, 0.8, 1.0, 0.95, 1.05, 1.1, 1.1, 1.0)

    fun simulate(
        position: Position,
        stats: Map<StatKey, Double>,
        minutes: Int?,
        difficulty: MatchDifficulty = MatchDifficulty.BALANCED,
        seed: Long,
    ): Result {
        val rnd = Random(seed)
        val g = position.group.ordinal
        val mins = (minutes ?: 90).coerceIn(1, 130)
        val per90 = 90.0 / mins.coerceAtLeast(30)
        fun s(k: StatKey) = (stats[k] ?: 0.0)
        fun p90(k: StatKey) = s(k) * per90

        val (ax, ay) = HeatmapEngine.expectedCentroid(position)
        val gk = position == Position.GOALKEEPER

        // Tendances issues des statistiques (bornées pour rester réalistes).
        val offensive = (p90(StatKey.SHOTS_ON_TARGET) + p90(StatKey.SHOTS_OFF_TARGET) + p90(StatKey.KEY_PASSES) +
            0.5 * p90(StatKey.DRIBBLES_ATTEMPTED) + 0.5 * p90(StatKey.CHANCES_CREATED))
        val defensive = (p90(StatKey.TACKLES_WON) + p90(StatKey.INTERCEPTIONS) + p90(StatKey.CLEARANCES) + 0.4 * p90(StatKey.BALLS_RECOVERED))
        val attackBias = (offensive / 8.0).coerceIn(0.0, 1.0) * 0.07
        val defenseBias = (defensive / 12.0).coerceIn(0.0, 1.0) * 0.07
        val distPerMin = stats[StatKey.DISTANCE_KM]?.let { it / mins } ?: 0.105
        val amp = AMPLITUDE[g] * (distPerMin / 0.105).coerceIn(0.6, 1.4)
        val crosses = p90(StatKey.CROSSES_COMPLETED)
        // Un joueur axial qui centre beaucoup dérive vers un côté.
        val driftSide = if (crosses >= 1.0 && ay in 0.3..0.7) (if (rnd.nextBoolean()) -1.0 else 1.0) * (crosses / 20.0).coerceAtMost(0.08) else 0.0

        val possession = when (difficulty) {
            MatchDifficulty.EASY -> 0.58; MatchDifficulty.BALANCED -> 0.50
            MatchDifficulty.HARD -> 0.42; MatchDifficulty.VERY_HARD -> 0.36
        }

        val steps = mins * 60 / STEP_S
        val pts = ArrayList<Triple<Double, Double, Double>>(steps + 200) // x, y, poids
        var x = ax; var y = ay
        var attacking = rnd.nextDouble() < possession
        var ballY = 0.5
        var runLeft = 0; var runDx = 0.0; var runDy = 0.0
        val sprintProb = (s(StatKey.SPRINTS) / steps.toDouble()).coerceIn(0.0, 0.2)

        for (i in 0 until steps) {
            // Changement de phase de jeu (en moyenne toutes les ~90 s).
            if (rnd.nextDouble() < 0.11) attacking = rnd.nextDouble() < possession
            ballY = (ballY + (0.5 - ballY) * 0.05 + gauss(rnd) * 0.08).coerceIn(0.03, 0.97)
            val fatigue = if (i > steps / 2) 0.92 else 1.0

            var tx = if (attacking) ax + ATTACK_PUSH[g] + attackBias else ax - DEFENSE_DROP[g] - defenseBias
            var ty = ay + driftSide + (ballY - ay) * BALL_SIDE[g]
            if (gk) { tx = tx.coerceIn(0.02, 0.2); ty = 0.5 + (ty - 0.5) * 0.5 }

            if (runLeft == 0 && !gk && rnd.nextDouble() < sprintProb) {
                runLeft = 2 + rnd.nextInt(2)
                val dir = if (attacking) 1.0 else -1.0
                runDx = dir * rnd.nextDouble(0.03, 0.06); runDy = gauss(rnd) * 0.03
            }
            if (runLeft > 0) { x += runDx; y += runDy; runLeft-- }

            x += (tx - x) * 0.12 + gauss(rnd) * 0.04 * amp * fatigue
            y += (ty - y) * 0.12 + gauss(rnd) * 0.05 * amp * fatigue
            x = x.coerceIn(0.01, 0.99); y = y.coerceIn(0.02, 0.98)
            pts += Triple(x, y, 1.0)
        }

        // Actions de match : temps passé dans les zones correspondantes.
        fun addAction(n: Double, weight: Double, gen: () -> Pair<Double, Double>) {
            repeat(n.toInt().coerceAtMost(60)) { val (px, py) = gen(); pts += Triple(px.coerceIn(0.01, 0.99), py.coerceIn(0.02, 0.98), weight) }
        }
        val side = if (ay < 0.5) 0.1 else if (ay > 0.5) 0.9 else if (rnd.nextBoolean()) 0.1 else 0.9
        addAction(s(StatKey.SHOTS_ON_TARGET) + s(StatKey.SHOTS_OFF_TARGET), 4.0) { rnd.nextDouble(0.8, 0.95) to rnd.nextDouble(0.33, 0.67) }
        addAction(s(StatKey.CROSSES_COMPLETED), 4.0) { rnd.nextDouble(0.8, 0.95) to side + gauss(rnd) * 0.04 }
        addAction(s(StatKey.KEY_PASSES), 3.0) { rnd.nextDouble(0.62, 0.85) to (ay + gauss(rnd) * 0.18) }
        addAction(s(StatKey.CLEARANCES), 3.0) { rnd.nextDouble(0.04, 0.17) to rnd.nextDouble(0.3, 0.7) }
        addAction(s(StatKey.AERIAL_DUELS_WON), 2.0) { (ax + gauss(rnd) * 0.06) to (ay + gauss(rnd) * 0.1) }
        if (gk) addAction(s(StatKey.SAVES), 4.0) { rnd.nextDouble(0.01, 0.06) to rnd.nextDouble(0.4, 0.6) }

        return Result(toZones(pts), steps)
    }

    /** Agrège la trajectoire sur une grille ~5 m × 5 m et la convertit en zones d'intensité 1 à 3. */
    private fun toZones(pts: List<Triple<Double, Double, Double>>): List<HeatZone> {
        val grid = Array(GRID_Y) { DoubleArray(GRID_X) }
        for ((x, y, w) in pts) {
            val c = (x * GRID_X).toInt().coerceIn(0, GRID_X - 1); val r = (y * GRID_Y).toInt().coerceIn(0, GRID_Y - 1)
            grid[r][c] += w
        }
        val max = grid.maxOf { it.max() }
        if (max <= 0) return emptyList()
        val zones = mutableListOf<HeatZone>()
        for (r in 0 until GRID_Y) for (c in 0 until GRID_X) {
            val v = grid[r][c] / max
            if (v < 0.04) continue
            val intensity = when { v >= 0.6 -> 3; v >= 0.3 -> 2; else -> 1 }
            zones += HeatZone((c + 0.5) / GRID_X, (r + 0.5) / GRID_Y, intensity, 0.05)
        }
        return zones
    }

    /** Loi normale centrée réduite (Box-Muller). */
    private fun gauss(rnd: Random): Double {
        val u = rnd.nextDouble(1e-12, 1.0); val v = rnd.nextDouble()
        return sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
    }
}
