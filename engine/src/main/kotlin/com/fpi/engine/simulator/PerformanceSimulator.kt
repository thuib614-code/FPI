package com.fpi.engine.simulator

import com.fpi.engine.model.Category
import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.model.Position
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.rating.MatchRating
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.util.round1

data class MetricChange(val metric: Metric, val current: Double?, val simulated: Double, val delta: Double?, val scoreBefore: Double?, val scoreAfter: Double)

data class SimulationResult(
    val before: MatchRating,
    val after: MatchRating,
    val changes: List<MetricChange>,
    val categoryDelta: Map<Category, Double>,
    val overallDelta: Double?,
    val hypotheses: List<String>,
)

/**
 * Simulateur de performance : projette l'effet THÉORIQUE d'une amélioration d'indicateurs sur les notes FPI.
 * Ce n'est jamais une prédiction ni une progression acquise.
 */
object PerformanceSimulator {

    /** Valeurs de départ : moyenne des [lastN] dernières simulations (indicateur par indicateur). */
    fun baseline(history: List<RatedMatch>, lastN: Int = 3): Map<Metric, Double> {
        val recent = history.sortedBy { it.date }.takeLast(lastN)
        return recent.flatMap { it.rating.metrics }.groupBy { it.metric }.mapValues { (_, l) -> round1(l.map { it.value }.average()) }
    }

    fun range(metric: Metric, position: Position, level: Level): ClosedFloatingPointRange<Double> = when (metric.kind) {
        MetricKind.RATIO, MetricKind.SCALE10 -> 0.0..100.0
        MetricKind.ABSOLUTE -> 15.0..40.0
        MetricKind.PER90 -> {
            val (p, g) = MatchRatingEngine.benchmark(metric, position, level, MatchDifficulty.BALANCED)
            0.0..(maxOf(p, g) * 1.8).coerceAtLeast(1.0)
        }
    }

    fun adjustable(position: Position): List<Metric> = Metric.entries.filter { it.relevanceFor(position.group) >= 1 }

    fun simulate(base: Map<Metric, Double>, targets: Map<Metric, Double>, position: Position, level: Level): SimulationResult {
        val before = MatchRatingEngine.rateValues(base, position, level, MatchDifficulty.BALANCED, 90)
        val merged = base + targets
        val after = MatchRatingEngine.rateValues(merged, position, level, MatchDifficulty.BALANCED, 90)
        val changes = targets.map { (m, v) ->
            val cur = base[m]
            MetricChange(m, cur, v, cur?.let { round1(v - it) }, before.metricScore(m)?.score, after.metricScore(m)?.score ?: 0.0)
        }
        val catDelta = Category.MATCH.mapNotNull { c ->
            val a = after.categoryScore(c); val b = before.categoryScore(c)
            if (a != null && b != null) c to round1(a - b) else null
        }.toMap()
        val overallDelta = if (after.overall != null && before.overall != null) round1(after.overall - before.overall) else null
        val hyp = buildList {
            add("Projection théorique : seules les valeurs modifiées changent, toutes les autres restent égales à ta moyenne récente.")
            add("Calcul sur 90 minutes, adversaire « équilibré », niveau ${level.label.lowercase()}, poste ${position.label.lowercase()}.")
            add("Les référentiels et pondérations sont ceux du FPI Match Rating (voir Méthodologie).")
            if (changes.any { it.current == null }) add("Certaines valeurs de départ n'étaient pas renseignées : leur impact est calculé à partir de zéro donnée existante, la comparaison est donc partielle.")
            add("Une amélioration simulée n'est pas une progression acquise : elle doit être confirmée par de nouvelles simulations de match.")
        }
        return SimulationResult(before, after, changes, catDelta, overallDelta, hyp)
    }
}
