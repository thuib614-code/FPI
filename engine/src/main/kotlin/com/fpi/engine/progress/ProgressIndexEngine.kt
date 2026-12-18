package com.fpi.engine.progress

import com.fpi.engine.model.Category
import com.fpi.engine.model.Goal
import com.fpi.engine.model.MatchInput
import com.fpi.engine.model.Metric
import com.fpi.engine.model.Position
import com.fpi.engine.rating.MatchRating
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.rating.MetricCalculator
import com.fpi.engine.util.clamp
import com.fpi.engine.util.round1
import java.time.LocalDate
import kotlin.math.pow

enum class Period(val label: String, val days: Long?) {
    WEEK("7 jours", 7), MONTH("30 jours", 30), QUARTER("3 mois", 90),
    HALF_YEAR("6 mois", 180), YEAR("12 mois", 365), ALL("Depuis le début", null);
}

/** Un match noté, prêt pour les calculs historiques. */
data class RatedMatch(val match: MatchInput, val rating: MatchRating) {
    val date: LocalDate get() = match.date
}

enum class Trend(val label: String) { IMPROVING("En amélioration"), STAGNANT("Stable"), REGRESSING("En régression") }

data class SkillTrend(
    val metric: Metric,
    val trend: Trend,
    val before: Double,
    val after: Double,
    val delta: Double,
    val samplesBefore: Int,
    val samplesAfter: Int,
)

data class GoalStatus(val goal: Goal, val current: Double?, val achieved: Boolean, val samples: Int)

data class ProgressSnapshot(
    val date: LocalDate,
    val index: Double,
    /** Valeur 0-100 de chaque composante disponible (catégories, REGULARITE, objectifs = null-key absent). */
    val components: Map<String, Double>,
    val reliability: Double,
    val matchCount: Int,
)

data class ProgressReport(
    val current: ProgressSnapshot?,
    val previous: ProgressSnapshot?,
    val delta30: Double?,
    val delta90: Double?,
    val periodDelta: Double?,
    val series: List<ProgressSnapshot>,
    val skills: List<SkillTrend>,
    val goals: List<GoalStatus>,
    val notes: List<String>,
)

/**
 * FPI PROGRESS INDEX — voir docs/METHODOLOGIE.md §3.
 *
 * Niveau lissé L_c (moyenne exponentielle, demi-vie 5 matchs, pondérée par la fiabilité)
 * + tendance Δ_c = L_c(t) − L_c(t − 30 j), composante C_c = clamp(L_c + 0,5·Δ_c, 0, 100).
 * Un joueur stable conserve exactement son niveau ; une progression ajoute un bonus, une régression un malus.
 * Indice = Σ w·C / Σ w sur les composantes disponibles (catégories pondérées selon le poste,
 * régularité 10 %, objectifs 10 %). Les données manquantes réduisent la fiabilité, jamais l'indice.
 */
object ProgressIndexEngine {
    const val HALF_LIFE_MATCHES = 5.0
    const val TREND_WINDOW_DAYS = 30L
    const val TREND_GAIN = 0.5
    const val REGULARITY_WEIGHT = 0.10
    const val GOALS_WEIGHT = 0.10
    const val MATCHES_FOR_FULL_RELIABILITY = 8
    const val SKILL_THRESHOLD = 5.0

    private fun smoothedLevel(history: List<RatedMatch>, category: Category): Double? {
        val pts = history.mapNotNull { rm -> rm.rating.categoryScore(category)?.let { it to rm.rating.reliability } }
        if (pts.isEmpty()) return null
        val n = pts.size
        var num = 0.0; var den = 0.0
        pts.forEachIndexed { i, (score, rel) ->
            val w = 0.5.pow((n - 1 - i) / HALF_LIFE_MATCHES) * (0.25 + 0.75 * rel / 100.0)
            num += score * w; den += w
        }
        return num / den
    }

    fun evaluateGoals(goals: List<Goal>, history: List<RatedMatch>): List<GoalStatus> = goals.map { goal ->
        val values = history.takeLast(10).mapNotNull { rm ->
            (MetricCalculator.compute(goal.metric, rm.match.stats, rm.match.minutes) as? MetricCalculator.Outcome.Value)?.v
        }.takeLast(3)
        val current = if (values.isEmpty()) null else round1(values.average())
        val achieved = current != null && if (goal.metric.inverted) current <= goal.target else current >= goal.target
        GoalStatus(goal, current, achieved, values.size)
    }

    /**
     * Taux d'atteinte d'un objectif (0–100) : 100 si atteint, 0 si la valeur actuelle est à 70 % de la cible
     * ou moins, linéaire entre les deux. Ratio inversé pour les indicateurs « moins = mieux ». Null sans donnée.
     */
    fun attainment(s: GoalStatus): Double? {
        val cur = s.current ?: return null
        if (s.achieved) return 100.0
        val ratio = if (s.goal.metric.inverted) (if (cur <= 0) 1.0 else s.goal.target / cur) else (if (s.goal.target <= 0) 1.0 else cur / s.goal.target)
        return clamp((ratio - GOAL_FLOOR) / (1 - GOAL_FLOOR) * 100, 0.0, 100.0)
    }

    const val GOAL_FLOOR = 0.70

    fun snapshot(all: List<RatedMatch>, position: Position, goals: List<Goal>, at: LocalDate): ProgressSnapshot? {
        val history = all.filter { !it.date.isAfter(at) }.sortedWith(compareBy({ it.date }, { it.match.id }))
        if (history.isEmpty()) return null
        val past = history.filter { !it.date.isAfter(at.minusDays(TREND_WINDOW_DAYS)) }

        val comps = linkedMapOf<String, Double>()
        val weights = linkedMapOf<String, Double>()
        for (cat in Category.MATCH) {
            val w = MatchRatingEngine.categoryWeight(position, cat) * (1 - REGULARITY_WEIGHT - GOALS_WEIGHT)
            if (w <= 0) continue
            val level = smoothedLevel(history, cat) ?: continue
            val before = if (past.isNotEmpty()) smoothedLevel(past, cat) else null
            val value = if (before != null) clamp(level + TREND_GAIN * (level - before), 0.0, 100.0) else level
            comps[cat.name] = round1(value); weights[cat.name] = w
        }
        MatchRatingEngine.regularity(history.takeLast(8).mapNotNull { it.rating.overall })?.let {
            comps[Category.REGULARITE.name] = it; weights[Category.REGULARITE.name] = REGULARITY_WEIGHT
        }
        // Mêmes objectifs évalués à toutes les dates : ajouter un objectif ne crée pas de « chute » artificielle.
        if (goals.isNotEmpty()) {
            val att = evaluateGoals(goals, history).mapNotNull { attainment(it) }
            if (att.isNotEmpty()) { comps[GOALS_KEY] = round1(att.average()); weights[GOALS_KEY] = GOALS_WEIGHT }
        }
        if (comps.isEmpty()) return null
        val wSum = weights.values.sum()
        val index = comps.entries.sumOf { it.value * weights.getValue(it.key) } / wSum
        val recent = history.takeLast(MATCHES_FOR_FULL_RELIABILITY)
        val reliability = 100.0 * (recent.size.toDouble() / MATCHES_FOR_FULL_RELIABILITY).coerceAtMost(1.0) *
            (recent.sumOf { it.rating.reliability } / recent.size / 100.0)
        return ProgressSnapshot(at, round1(index), comps, round1(reliability), history.size)
    }

    fun skillTrends(all: List<RatedMatch>, position: Position, period: Period, today: LocalDate): List<SkillTrend> {
        val sorted = all.sortedBy { it.date }
        if (sorted.size < 4) return emptyList()
        val (before, after) = if (period.days == null) {
            val half = sorted.size / 2
            sorted.take(half) to sorted.drop(half)
        } else {
            val start = today.minusDays(period.days)
            val prevStart = start.minusDays(period.days)
            sorted.filter { it.date.isAfter(prevStart) && !it.date.isAfter(start) } to sorted.filter { it.date.isAfter(start) && !it.date.isAfter(today) }
        }
        return Metric.entries.filter { it.relevanceFor(position.group) > 0 }.mapNotNull { m ->
            val b = before.mapNotNull { it.rating.metricScore(m)?.score }
            val a = after.mapNotNull { it.rating.metricScore(m)?.score }
            if (b.size < 2 || a.size < 2) return@mapNotNull null
            val delta = a.average() - b.average()
            val trend = when {
                delta > SKILL_THRESHOLD -> Trend.IMPROVING
                delta < -SKILL_THRESHOLD -> Trend.REGRESSING
                else -> Trend.STAGNANT
            }
            SkillTrend(m, trend, round1(b.average()), round1(a.average()), round1(delta), b.size, a.size)
        }.sortedByDescending { kotlin.math.abs(it.delta) }
    }

    fun report(all: List<RatedMatch>, position: Position, goals: List<Goal>, today: LocalDate, period: Period = Period.MONTH): ProgressReport {
        val sorted = all.sortedWith(compareBy({ it.date }, { it.match.id }))
        val current = snapshot(sorted, position, goals, today)
        val dates = sorted.map { it.date }.distinct()
        val series = dates.mapNotNull { snapshot(sorted, position, goals, it) }
        val previousDate = dates.filter { it.isBefore(dates.lastOrNull() ?: today) }.lastOrNull()
        val previous = previousDate?.let { snapshot(sorted, position, goals, it) }
        fun deltaOver(days: Long): Double? {
            val then = snapshot(sorted, position, goals, today.minusDays(days)) ?: return null
            return current?.let { round1(it.index - then.index) }
        }
        val periodStart = period.days?.let { today.minusDays(it) }
        val filteredSeries = if (periodStart == null) series else series.filter { it.date.isAfter(periodStart) }
        val periodDelta = if (period.days == null) {
            if (series.size >= 2 && current != null) round1(current.index - series.first().index) else null
        } else deltaOver(period.days)
        val notes = buildList {
            if (sorted.size < 3) add("Moins de 3 simulations : l'indice reflète surtout ton niveau actuel, la tendance n'est pas encore mesurable.")
            if (current != null && current.reliability < 40) add("Fiabilité faible : ajoute des simulations complètes pour consolider l'indice.")
        }
        return ProgressReport(
            current, previous, deltaOver(30), deltaOver(90), periodDelta,
            filteredSeries, skillTrends(sorted, position, period, today), evaluateGoals(goals, sorted), notes,
        )
    }

    const val GOALS_KEY = "OBJECTIFS"
}
