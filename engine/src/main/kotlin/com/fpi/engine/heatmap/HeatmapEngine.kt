package com.fpi.engine.heatmap

import com.fpi.engine.model.Position
import com.fpi.engine.util.fmt
import com.fpi.engine.util.round1
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Convention de coordonnées : x ∈ [0,1] dans la longueur, l'équipe attaque vers x = 1 (la droite à l'écran) ;
 * y ∈ [0,1] dans la largeur, y = 0 = ligne de touche gauche (en haut à l'écran).
 * Toutes les heatmaps FPI sont SIMULÉES ou construites à partir de zones saisies manuellement.
 */
data class HeatZone(val x: Double, val y: Double, val intensity: Int, val radius: Double = DEFAULT_RADIUS) {
    companion object { const val DEFAULT_RADIUS = 0.085 }
}

enum class HeatPhase(val label: String) { FULL("Match complet"), FIRST_HALF("1re mi-temps simulée"), SECOND_HALF("2e mi-temps simulée") }

enum class TacticalSituation(val label: String) {
    BALANCED("Situation équilibrée"), ATTACKING("Phase offensive dominante"),
    DEFENDING("Phase défensive dominante"), PRESSING("Pressing haut"), COUNTER("Jeu en contre-attaque");
}

data class HeatmapConfig(
    val id: Long,
    val name: String,
    val position: Position,
    val situation: TacticalSituation,
    val phase: HeatPhase,
    val zones: List<HeatZone>,
)

data class HeatmapAnalysis(
    val thirds: Triple<Double, Double, Double>,      // défensif, milieu, offensif (%)
    val lanes: Triple<Double, Double, Double>,       // gauche, axe, droite (%)
    val opponentBox: Double,
    val ownBox: Double,
    val centroidX: Double,
    val centroidY: Double,
    val spread: Double,                              // 0..1 (entropie normalisée sur 9 zones)
    val roleDistance: Double,
    val observations: List<String>,
    val roleComment: String,
)

data class HeatmapComparison(val similarity: Double, val lines: List<String>)

object HeatmapEngine {
    const val COLS = 60
    const val ROWS = 40
    private const val BOX_X = 16.5 / 105.0
    private const val BOX_Y0 = (68.0 - 40.3) / 2 / 68.0

    /** Grille de densité normalisée (max = 1). density[row][col]. */
    fun density(zones: List<HeatZone>, cols: Int = COLS, rows: Int = ROWS): Array<DoubleArray> {
        val grid = Array(rows) { DoubleArray(cols) }
        if (zones.isEmpty()) return grid
        var max = 0.0
        for (r in 0 until rows) for (c in 0 until cols) {
            val px = (c + 0.5) / cols; val py = (r + 0.5) / rows
            var s = 0.0
            for (z in zones) {
                // Distance anisotrope : un terrain est ~1,54 fois plus long que large.
                val dx = (px - z.x) * 1.54; val dy = (py - z.y)
                val sigma = z.radius * 1.2
                s += z.intensity.coerceIn(1, 3) * exp(-(dx * dx + dy * dy) / (2 * sigma * sigma))
            }
            grid[r][c] = s; if (s > max) max = s
        }
        if (max > 0) for (r in 0 until rows) for (c in 0 until cols) grid[r][c] /= max
        return grid
    }

    /** Centre de gravité attendu par poste (x, y) — repère indicatif, pas une norme. */
    fun expectedCentroid(p: Position): Pair<Double, Double> = when (p) {
        Position.GOALKEEPER -> 0.06 to 0.5
        Position.CENTER_BACK -> 0.22 to 0.5
        Position.RIGHT_BACK -> 0.42 to 0.85
        Position.LEFT_BACK -> 0.42 to 0.15
        Position.DEFENSIVE_MID -> 0.38 to 0.5
        Position.CENTRAL_MID -> 0.5 to 0.5
        Position.ATTACKING_MID -> 0.65 to 0.5
        Position.RIGHT_WINGER -> 0.68 to 0.85
        Position.LEFT_WINGER -> 0.68 to 0.15
        Position.STRIKER -> 0.8 to 0.5
    }

    fun analyze(config: HeatmapConfig): HeatmapAnalysis? {
        if (config.zones.isEmpty()) return null
        val g = density(config.zones)
        var total = 0.0
        val thirds = DoubleArray(3); val lanes = DoubleArray(3); val nine = DoubleArray(9)
        var oppBox = 0.0; var ownBox = 0.0; var cx = 0.0; var cy = 0.0
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val v = g[r][c]; if (v <= 0) continue
            val x = (c + 0.5) / COLS; val y = (r + 0.5) / ROWS
            total += v
            val t = (x * 3).toInt().coerceIn(0, 2); val l = (y * 3).toInt().coerceIn(0, 2)
            thirds[t] += v; lanes[l] += v; nine[t * 3 + l] += v
            if (y in BOX_Y0..(1 - BOX_Y0)) {
                if (x >= 1 - BOX_X) oppBox += v
                if (x <= BOX_X) ownBox += v
            }
            cx += x * v; cy += y * v
        }
        fun pct(v: Double) = round1(v / total * 100)
        cx /= total; cy /= total
        val entropy = nine.filter { it > 0 }.sumOf { val p = it / total; -p * ln(p) } / ln(9.0)
        val (ex, ey) = expectedCentroid(config.position)
        val dist = hypot(cx - ex, cy - ey)

        val th = Triple(pct(thirds[0]), pct(thirds[1]), pct(thirds[2]))
        val ln3 = Triple(pct(lanes[0]), pct(lanes[1]), pct(lanes[2]))
        val obs = mutableListOf<String>()
        val laneNames = listOf("le couloir gauche", "l'axe central", "le couloir droit")
        val laneVals = listOf(ln3.first, ln3.second, ln3.third)
        val maxLane = laneVals.indices.maxBy { laneVals[it] }
        if (laneVals[maxLane] >= 50) {
            obs += if (maxLane == 1) "Occupation importante de l'axe central (${fmt(laneVals[1])} % de l'activité simulée)."
            else "Activité principalement concentrée dans ${laneNames[maxLane]} (${fmt(laneVals[maxLane])} %)."
        }
        val thirdNames = listOf("le tiers défensif", "le tiers médian", "le tiers offensif")
        val thirdVals = listOf(th.first, th.second, th.third)
        val maxThird = thirdVals.indices.maxBy { thirdVals[it] }
        obs += "Tiers le plus occupé : ${thirdNames[maxThird]} (${fmt(thirdVals[maxThird])} %)."
        val attacking = config.position in listOf(Position.STRIKER, Position.LEFT_WINGER, Position.RIGHT_WINGER, Position.ATTACKING_MID)
        val oppB = pct(oppBox)
        if (attacking && oppB < 8) obs += "Faible présence dans la surface adverse (${fmt(oppB)} %)."
        else if (oppB >= 20) obs += "Présence marquée dans la surface adverse (${fmt(oppB)} %)."
        if (pct(ownBox) >= 20 && config.position != Position.GOALKEEPER) obs += "Présence notable dans ta propre surface (${fmt(pct(ownBox))} %)."
        if (entropy >= 0.85) obs += "Répartition relativement équilibrée sur le terrain."
        else if (entropy <= 0.45) obs += "Activité très localisée sur une zone restreinte."

        when (config.situation) {
            TacticalSituation.DEFENDING -> if (th.third >= 35) obs += "En phase défensive simulée, une activité offensive élevée peut traduire un pressing ou un repli tardif : à confronter aux consignes."
            TacticalSituation.ATTACKING -> if (th.first >= 40 && config.position.group != com.fpi.engine.model.PositionGroup.GK && config.position.group != com.fpi.engine.model.PositionGroup.CB)
                obs += "En phase offensive simulée, beaucoup d'activité reste dans le tiers défensif : est-ce un choix tactique (équilibre) ou un manque de projection ?"
            TacticalSituation.PRESSING -> if (th.third < 25) obs += "Pour un scénario de pressing haut, la présence dans le tiers offensif reste limitée (${fmt(th.third)} %)."
            TacticalSituation.COUNTER -> if (th.second + th.third < 50) obs += "En contre-attaque, l'activité vers l'avant est peu représentée."
            TacticalSituation.BALANCED -> {}
        }
        val roleComment = when {
            dist < 0.15 -> "Le centre de gravité simulé est cohérent avec le rôle habituel d'un ${config.position.label.lowercase()}."
            dist < 0.30 -> "Le centre de gravité est légèrement décalé par rapport au rôle habituel d'un ${config.position.label.lowercase()} : cela peut correspondre à une consigne spécifique."
            else -> "Profil atypique pour un ${config.position.label.lowercase()} : ce n'est pas forcément négatif, vérifie que cela correspond au rôle demandé dans le scénario."
        }
        return HeatmapAnalysis(th, ln3, oppB, pct(ownBox), round1(cx * 100), round1(cy * 100), round1(entropy), round1(dist), obs, roleComment)
    }

    fun compare(a: HeatmapConfig, b: HeatmapConfig): HeatmapComparison? {
        val aa = analyze(a) ?: return null; val bb = analyze(b) ?: return null
        val ga = density(a.zones); val gb = density(b.zones)
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (r in 0 until ROWS) for (c in 0 until COLS) { dot += ga[r][c] * gb[r][c]; na += ga[r][c] * ga[r][c]; nb += gb[r][c] * gb[r][c] }
        val sim = if (na > 0 && nb > 0) round1(dot / sqrt(na * nb) * 100) else 0.0
        val lines = mutableListOf<String>()
        lines += "Similarité des deux cartographies : ${fmt(sim)} %."
        fun diff(label: String, x: Double, y: Double) { val d = y - x; if (kotlin.math.abs(d) >= 5) lines += "$label : ${fmt(x)} % → ${fmt(y)} % (${if (d > 0) "+" else ""}${fmt(d)} pts)." }
        diff("Tiers offensif", aa.thirds.third, bb.thirds.third)
        diff("Tiers défensif", aa.thirds.first, bb.thirds.first)
        diff("Axe central", aa.lanes.second, bb.lanes.second)
        diff("Couloir gauche", aa.lanes.first, bb.lanes.first)
        diff("Couloir droit", aa.lanes.third, bb.lanes.third)
        diff("Surface adverse", aa.opponentBox, bb.opponentBox)
        val dx = bb.centroidX - aa.centroidX
        if (kotlin.math.abs(dx) >= 5) lines += if (dx > 0) "Le centre de gravité avance de ${fmt(dx)} % de la longueur du terrain." else "Le centre de gravité recule de ${fmt(-dx)} % de la longueur du terrain."
        if (lines.size == 1) lines += "Pas de différence marquée entre les deux configurations."
        return HeatmapComparison(sim, lines)
    }

    data class Preset(val title: String, val description: String, val position: Position, val situation: TacticalSituation, val zones: List<HeatZone>)

    private fun z(x: Double, y: Double, i: Int, r: Double = HeatZone.DEFAULT_RADIUS) = HeatZone(x, y, i, r)

    val PRESETS: List<Preset> = listOf(
        Preset("Ailier dans son couloir", "Ailier gauche restant principalement dans son couloir.", Position.LEFT_WINGER, TacticalSituation.BALANCED,
            listOf(z(0.55, 0.1, 2), z(0.68, 0.1, 3), z(0.8, 0.12, 3), z(0.88, 0.2, 2), z(0.45, 0.14, 1), z(0.86, 0.38, 1))),
        Preset("Milieu box-to-box", "Milieu central couvrant une grande partie du terrain.", Position.CENTRAL_MID, TacticalSituation.BALANCED,
            listOf(z(0.3, 0.45, 2), z(0.45, 0.5, 3), z(0.55, 0.4, 3), z(0.62, 0.6, 2), z(0.72, 0.5, 2), z(0.4, 0.7, 1), z(0.5, 0.25, 1), z(0.82, 0.45, 1))),
        Preset("Avant-centre de surface", "Avant-centre présent principalement dans la surface.", Position.STRIKER, TacticalSituation.ATTACKING,
            listOf(z(0.92, 0.5, 3), z(0.88, 0.4, 3), z(0.88, 0.6, 2), z(0.78, 0.5, 2), z(0.7, 0.45, 1))),
        Preset("Latéral offensif", "Latéral droit participant aux phases offensives.", Position.RIGHT_BACK, TacticalSituation.ATTACKING,
            listOf(z(0.2, 0.9, 2), z(0.38, 0.9, 3), z(0.55, 0.9, 3), z(0.72, 0.88, 2), z(0.84, 0.82, 1))),
        Preset("Sentinelle", "Milieu défensif protégeant l'axe central.", Position.DEFENSIVE_MID, TacticalSituation.DEFENDING,
            listOf(z(0.3, 0.5, 3), z(0.38, 0.42, 3), z(0.38, 0.58, 2), z(0.24, 0.5, 2), z(0.48, 0.5, 1))),
        Preset("Défenseur central", "Défenseur central dans sa zone, sorties ponctuelles.", Position.CENTER_BACK, TacticalSituation.DEFENDING,
            listOf(z(0.12, 0.42, 3), z(0.2, 0.4, 3), z(0.28, 0.45, 2), z(0.18, 0.6, 1), z(0.4, 0.42, 1))),
        Preset("Meneur de jeu", "Milieu offensif entre les lignes.", Position.ATTACKING_MID, TacticalSituation.ATTACKING,
            listOf(z(0.62, 0.5, 3), z(0.7, 0.4, 3), z(0.7, 0.62, 2), z(0.8, 0.5, 2), z(0.52, 0.5, 1))),
        Preset("Gardien", "Gardien dans sa surface avec relances courtes.", Position.GOALKEEPER, TacticalSituation.BALANCED,
            listOf(z(0.03, 0.5, 3, 0.06), z(0.08, 0.5, 2, 0.06), z(0.12, 0.35, 1, 0.05), z(0.12, 0.65, 1, 0.05))),
    )
}
