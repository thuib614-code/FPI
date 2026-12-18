package com.fpi.engine.rating

import com.fpi.engine.model.Category
import com.fpi.engine.model.Level
import com.fpi.engine.model.MatchDifficulty
import com.fpi.engine.model.MatchInput
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.model.Position
import com.fpi.engine.model.PositionGroup
import com.fpi.engine.model.StatKey
import com.fpi.engine.util.clamp
import com.fpi.engine.util.round1
import kotlin.math.max
import kotlin.math.sqrt

enum class Reliability(val label: String) {
    HIGH("Élevée"), MEDIUM("Moyenne"), LOW("Faible");

    companion object {
        fun of(percent: Double) = when {
            percent >= 70 -> HIGH
            percent >= 40 -> MEDIUM
            else -> LOW
        }
    }
}

data class MetricScore(
    val metric: Metric,
    val value: Double,
    val score: Double,
    val relevance: Int,
    val poor: Double,
    val good: Double,
)

data class CategoryScore(
    val category: Category,
    val score: Double?,
    /** Part (0..1) du poids des indicateurs pertinents réellement disponibles. */
    val coverage: Double,
    val weight: Double,
)

data class MatchRating(
    val overall: Double?,
    val categories: Map<Category, CategoryScore>,
    val metrics: List<MetricScore>,
    /** Fiabilité 0..100 de l'analyse. */
    val reliability: Double,
    val missingStats: List<StatKey>,
    val insufficientSamples: List<Metric>,
    val notes: List<String>,
) {
    val reliabilityLevel: Reliability get() = Reliability.of(reliability)
    fun categoryScore(c: Category): Double? = categories[c]?.score
    fun metricScore(m: Metric): MetricScore? = metrics.firstOrNull { it.metric == m }
}

/** Calcul des indicateurs dérivés à partir des statistiques saisies. */
object MetricCalculator {
    /** Plancher de normalisation : évite d'extrapoler 10 minutes de jeu à 90 minutes. */
    const val MIN_MINUTES_FOR_NORMALIZATION = 30

    sealed interface Outcome {
        data class Value(val v: Double) : Outcome
        data object Missing : Outcome
        data object InsufficientSample : Outcome
    }

    fun compute(metric: Metric, stats: Map<StatKey, Double>, minutes: Int?): Outcome {
        fun ratio(num: StatKey, den: Double?): Outcome {
            val n = stats[num] ?: return Outcome.Missing
            val d = den ?: return Outcome.Missing
            if (d < metric.minSample || d <= 0.0) return Outcome.InsufficientSample
            return Outcome.Value((n / d * 100.0).coerceIn(0.0, 100.0))
        }
        return when (metric.kind) {
            MetricKind.RATIO -> when (metric) {
                Metric.PASS_ACCURACY -> ratio(StatKey.PASSES_COMPLETED, stats[StatKey.PASSES_ATTEMPTED])
                Metric.DRIBBLE_SUCCESS -> ratio(StatKey.DRIBBLES_COMPLETED, stats[StatKey.DRIBBLES_ATTEMPTED])
                Metric.SAVE_PCT -> ratio(StatKey.SAVES, stats[StatKey.SHOTS_FACED_ON_TARGET])
                Metric.DUEL_SUCCESS -> {
                    val w = stats[StatKey.DUELS_WON]; val l = stats[StatKey.DUELS_LOST]
                    if (w == null || l == null) Outcome.Missing else ratio(StatKey.DUELS_WON, w + l)
                }
                Metric.SHOT_ACCURACY -> {
                    val on = stats[StatKey.SHOTS_ON_TARGET]; val off = stats[StatKey.SHOTS_OFF_TARGET]
                    if (on == null || off == null) Outcome.Missing else ratio(StatKey.SHOTS_ON_TARGET, on + off)
                }
                else -> Outcome.Missing
            }
            MetricKind.PER90 -> {
                val v = stats[metric.sources.first()] ?: return Outcome.Missing
                val mins = max(minutes ?: 90, MIN_MINUTES_FOR_NORMALIZATION)
                Outcome.Value(v * 90.0 / mins)
            }
            MetricKind.ABSOLUTE -> stats[metric.sources.first()]?.let { Outcome.Value(it) } ?: Outcome.Missing
            MetricKind.SCALE10 -> stats[metric.sources.first()]?.let { Outcome.Value(it * 10.0) } ?: Outcome.Missing
        }
    }

    fun computeAll(stats: Map<StatKey, Double>, minutes: Int?): Map<Metric, Outcome> =
        Metric.entries.associateWith { compute(it, stats, minutes) }
}

/**
 * Moteur de notation FPI Match Rating. Entièrement déterministe — voir docs/METHODOLOGIE.md.
 */
object MatchRatingEngine {

    /** Pondérations des catégories par famille de postes : TECH, PHYS, TACT, DEF, OFF. */
    private val CATEGORY_WEIGHTS: Map<PositionGroup, DoubleArray> = mapOf(
        PositionGroup.GK to doubleArrayOf(0.25, 0.10, 0.25, 0.40, 0.00),
        PositionGroup.CB to doubleArrayOf(0.20, 0.15, 0.20, 0.40, 0.05),
        PositionGroup.FB to doubleArrayOf(0.20, 0.20, 0.20, 0.25, 0.15),
        PositionGroup.DM to doubleArrayOf(0.25, 0.15, 0.25, 0.30, 0.05),
        PositionGroup.CM to doubleArrayOf(0.30, 0.15, 0.25, 0.15, 0.15),
        PositionGroup.AM to doubleArrayOf(0.30, 0.10, 0.20, 0.05, 0.35),
        PositionGroup.W to doubleArrayOf(0.30, 0.20, 0.15, 0.05, 0.30),
        PositionGroup.ST to doubleArrayOf(0.20, 0.15, 0.15, 0.05, 0.45),
    )

    fun categoryWeight(position: Position, category: Category): Double {
        val idx = Category.MATCH.indexOf(category)
        if (idx < 0) return 0.0
        return CATEGORY_WEIGHTS.getValue(position.group)[idx]
    }

    /** Référentiel (faible, excellent) ajusté au poste, au niveau et à la difficulté. */
    fun benchmark(metric: Metric, position: Position, level: Level, difficulty: MatchDifficulty): Pair<Double, Double> {
        val (p, g) = metric.baseBenchmark(position.group)
        val f = level.factor * difficulty.factor
        return when (metric.kind) {
            MetricKind.PER90 -> if (metric.inverted) (p / f) to (g / f) else (p * f) to (g * f)
            MetricKind.RATIO -> {
                val shift = (f - 1.0) * 15.0
                (p + shift).coerceIn(0.0, 99.0) to (g + shift).coerceIn(1.0, 100.0)
            }
            MetricKind.ABSOLUTE -> {
                val shift = (level.factor - 1.0) * 10.0
                (p + shift) to (g + shift)
            }
            MetricKind.SCALE10 -> p to g
        }
    }

    fun scoreValue(value: Double, poor: Double, good: Double): Double {
        if (good == poor) return 50.0
        return clamp(100.0 * (value - poor) / (good - poor), 0.0, 100.0)
    }

    fun rate(match: MatchInput, level: Level): MatchRating {
        val outcomes = MetricCalculator.computeAll(match.stats, match.minutes)
        val values = outcomes.mapNotNull { (m, o) -> (o as? MetricCalculator.Outcome.Value)?.let { m to it.v } }.toMap()
        val insufficient = outcomes.filter { it.value is MetricCalculator.Outcome.InsufficientSample }.keys
            .filter { it.relevanceFor(match.position.group) > 0 }
        val missing = outcomes.filter { it.value is MetricCalculator.Outcome.Missing }.keys
            .filter { it.relevanceFor(match.position.group) > 0 }
            .flatMap { m -> m.sources.filter { it !in match.stats } }
            .distinct()
        return rateValues(values, match.position, level, match.difficulty, match.minutes, missing, insufficient)
    }

    /**
     * Note un ensemble d'indicateurs déjà calculés (utilisé tel quel par le simulateur de performance).
     */
    fun rateValues(
        values: Map<Metric, Double>,
        position: Position,
        level: Level,
        difficulty: MatchDifficulty,
        minutes: Int?,
        missing: List<StatKey> = emptyList(),
        insufficient: List<Metric> = emptyList(),
    ): MatchRating {
        val group = position.group
        val scores = values.mapNotNull { (m, v) ->
            val rel = m.relevanceFor(group)
            if (rel == 0) return@mapNotNull null
            val (poor, good) = benchmark(m, position, level, difficulty)
            MetricScore(m, round1(v), round1(scoreValue(v, poor, good)), rel, poor, good)
        }.sortedBy { it.metric.ordinal }

        val categories = Category.MATCH.associateWith { cat ->
            val relevant = Metric.entries.filter { it.category == cat && it.relevanceFor(group) > 0 }
            val totalW = relevant.sumOf { it.relevanceFor(group) }.toDouble()
            val avail = scores.filter { it.metric.category == cat }
            val availW = avail.sumOf { it.relevance }.toDouble()
            val score = if (availW > 0) avail.sumOf { it.score * it.relevance } / availW else null
            CategoryScore(cat, score?.let(::round1), if (totalW > 0) availW / totalW else 0.0, categoryWeight(position, cat))
        }

        val usable = categories.values.filter { it.score != null && it.weight > 0 }
        val wSum = usable.sumOf { it.weight }
        val overall = if (wSum > 0) round1(usable.sumOf { it.score!! * it.weight } / wSum) else null

        val totalRel = Metric.entries.sumOf { it.relevanceFor(group) }.toDouble()
        val availRel = scores.sumOf { it.relevance }.toDouble()
        val minutesFactor = when {
            minutes == null -> 0.9
            minutes >= 45 -> 1.0
            minutes >= 30 -> 0.85
            else -> 0.7
        }
        val reliability = round1(100.0 * (availRel / totalRel) * minutesFactor)

        val notes = buildList {
            if (minutes == null) add("Durée de jeu non renseignée : normalisation sur 90 minutes.")
            else if (minutes < MetricCalculator.MIN_MINUTES_FOR_NORMALIZATION)
                add("Temps de jeu court ($minutes min) : normalisation plafonnée à ${MetricCalculator.MIN_MINUTES_FOR_NORMALIZATION} min pour éviter les extrapolations.")
            if (insufficient.isNotEmpty())
                add("Échantillon insuffisant pour : " + insufficient.joinToString { it.label } + " (non noté, sans pénalité).")
            val emptyCats = categories.values.filter { it.score == null && it.weight > 0 }
            if (emptyCats.isNotEmpty())
                add("Catégories non évaluées faute de données : " + emptyCats.joinToString { it.category.label } + ".")
        }
        return MatchRating(overall, categories, scores, reliability, missing, insufficient, notes)
    }

    /**
     * Régularité 0-100 à partir des notes générales récentes (minimum 3 matchs) :
     * 100 − 2,5 × écart-type. Retourne null si l'historique est insuffisant.
     */
    fun regularity(overalls: List<Double>): Double? {
        if (overalls.size < 3) return null
        val mean = overalls.average()
        val sd = sqrt(overalls.sumOf { (it - mean) * (it - mean) } / overalls.size)
        return round1(clamp(100.0 - 2.5 * sd, 0.0, 100.0))
    }
}
