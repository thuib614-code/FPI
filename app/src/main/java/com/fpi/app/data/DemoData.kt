package com.fpi.app.data

import com.fpi.app.data.db.HeatmapEntity
import com.fpi.app.data.db.MatchEntity
import com.fpi.app.data.db.ReadinessEntity
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.model.Metric
import com.fpi.engine.model.StatKey
import java.time.LocalDate
import kotlin.random.Random

/**
 * Jeu de démonstration — UNIQUEMENT dans les builds de debug (bouton masqué en release).
 * Sert aux tests visuels : 12 simulations fictives sur 4 mois, readiness 10 jours, 2 heatmaps.
 * Toutes ces valeurs sont explicitement nommées « Démo ».
 */
object DemoData {
    suspend fun seed(repo: FpiRepository) {
        val p = repo.getProfile() ?: return
        val pos = p.mainPosition
        val today = LocalDate.now()
        val rnd = Random(42)
        for (i in 0 until 12) {
            val t = i / 11.0 // progression simulée
            fun r(base: Double, gain: Double, noise: Double) = Math.round(base + gain * t + rnd.nextDouble(-noise, noise)).toDouble().coerceAtLeast(0.0)
            val att = r(32.0, 8.0, 4.0)
            val dAtt = r(9.0, 2.0, 2.0)
            val stats = mapOf(
                StatKey.PASSES_ATTEMPTED to att, StatKey.PASSES_COMPLETED to minOf(att, Math.round(att * (0.68 + 0.12 * t + rnd.nextDouble(-0.04, 0.04))).toDouble()),
                StatKey.KEY_PASSES to r(1.0, 2.0, 1.0), StatKey.DRIBBLES_ATTEMPTED to dAtt, StatKey.DRIBBLES_COMPLETED to minOf(dAtt, r(4.0, 2.0, 1.0)),
                StatKey.DUELS_WON to r(5.0, 2.0, 2.0), StatKey.DUELS_LOST to r(6.0, -2.0, 2.0), StatKey.BALLS_LOST to r(16.0, -5.0, 3.0),
                StatKey.SHOTS_ON_TARGET to r(1.0, 1.0, 1.0), StatKey.SHOTS_OFF_TARGET to r(2.0, 0.0, 1.0), StatKey.GOALS to (if (i % 3 == 2) 1.0 else 0.0),
                StatKey.ASSISTS to (if (i % 4 == 1) 1.0 else 0.0), StatKey.CHANCES_CREATED to r(1.0, 2.0, 1.0),
                StatKey.DISTANCE_KM to Math.round((9.2 + 0.8 * t + rnd.nextDouble(-0.4, 0.4)) * 10) / 10.0, StatKey.SPRINTS to r(14.0, 6.0, 3.0),
                StatKey.HIGH_INTENSITY_KM to Math.round((0.7 + 0.3 * t) * 100) / 100.0, StatKey.MAX_SPEED_KMH to Math.round((29.0 + 1.5 * t) * 10) / 10.0,
                StatKey.INTERCEPTIONS to r(1.0, 1.0, 1.0), StatKey.TACKLES_WON to r(1.0, 1.0, 1.0), StatKey.BALLS_RECOVERED to r(4.0, 2.0, 2.0),
                StatKey.POSITIONING to r(6.0, 1.0, 1.0).coerceAtMost(10.0), StatKey.DECISION_MAKING to r(5.0, 2.0, 1.0).coerceAtMost(10.0),
                StatKey.INSTRUCTIONS to r(7.0, 1.0, 1.0).coerceAtMost(10.0), StatKey.FATIGUE to r(6.0, -1.0, 1.0),
            )
            repo.saveMatch(MatchEntity(name = "Démo — simulation ${i + 1}", dateEpochDay = today.minusDays(10L * (11 - i)).toEpochDay(), opponent = "Adversaire fictif",
                position = pos, minutes = if (i % 5 == 3) 70 else 90, difficulty = listOf("EASY", "BALANCED", "HARD")[i % 3], stats = Codec.encodeStats(stats), createdAtMillis = System.currentTimeMillis() + i))
        }
        repo.addGoal(Metric.PASS_ACCURACY, 82.0, today.plusMonths(2))
        repo.addGoal(Metric.DRIBBLE_SUCCESS, 60.0, null)
        for (d in 1..10) {
            repo.saveReadiness(ReadinessEntity(today.minusDays(d.toLong()).toEpochDay(), 7.0 + rnd.nextInt(0, 4) * 0.5, rnd.nextInt(3, 6), rnd.nextInt(2, 7), rnd.nextInt(1, 5),
                rnd.nextInt(6, 10), rnd.nextInt(5, 9), rnd.nextInt(4, 8), rnd.nextInt(4, 8), if (d % 4 == 0) 1 else 0, false))
        }
        listOf(0, 3).forEach { idx ->
            val pr = HeatmapEngine.PRESETS[idx]
            repo.saveHeatmap(HeatmapEntity(name = "Démo — ${pr.title}", position = pr.position.name, situation = pr.situation.name, phase = "FULL",
                zones = Codec.encodeZones(pr.zones), createdAtMillis = System.currentTimeMillis() + idx))
        }
    }
}
