package com.fpi.engine.analysis

import com.fpi.engine.model.Category
import com.fpi.engine.model.Goal
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.progress.ProgressReport
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.progress.Trend
import com.fpi.engine.rating.MatchRating
import com.fpi.engine.rating.MetricScore
import com.fpi.engine.training.ExerciseCatalog
import com.fpi.engine.training.Skill
import com.fpi.engine.util.fmt
import com.fpi.engine.util.round1
import com.fpi.engine.util.signed

data class Insight(
    val metric: Metric,
    val value: Double,
    val score: Double,
    /** Fait statistique (calculé par le moteur). */
    val statement: String,
    /** Interprétation. */
    val interpretation: String,
    val skills: List<Skill>,
    val exerciseIds: List<String>,
    val priority: Double,
    val linkedToGoal: Boolean,
)

data class GoalCheck(val goal: Goal, val value: Double?, val achieved: Boolean?)

data class MatchAnalysis(
    val strengths: List<Insight>,
    val weaknesses: List<Insight>,
    val goalChecks: List<GoalCheck>,
    val evolution: Map<Category, Double>,
    val overallEvolution: Double?,
    val summary: String,
    val limits: List<String>,
)

/** Transforme les sous-notes du moteur en constats, interprétations et recommandations justifiées. */
object InsightEngine {

    fun skillsFor(metric: Metric): List<Skill> = when (metric) {
        Metric.PASS_ACCURACY -> listOf(Skill.PASSING, Skill.DECISION_MAKING)
        Metric.LONG_PASSES -> listOf(Skill.PASSING, Skill.VISION)
        Metric.CROSSES -> listOf(Skill.CROSSING)
        Metric.DRIBBLE_SUCCESS -> listOf(Skill.DRIBBLING, Skill.DECISION_MAKING)
        Metric.DUEL_SUCCESS -> listOf(Skill.BALL_PROTECTION, Skill.POWER)
        Metric.CONTROLS -> listOf(Skill.ORIENTED_CONTROL, Skill.FIRST_TOUCH)
        Metric.BALLS_LOST -> listOf(Skill.BALL_PROTECTION, Skill.DECISION_MAKING)
        Metric.RECOVERIES, Metric.INTERCEPTIONS -> listOf(Skill.ANTICIPATION, Skill.GAME_READING)
        Metric.TACKLES -> listOf(Skill.ANTICIPATION, Skill.PLACEMENT)
        Metric.CLEARANCES -> listOf(Skill.PLACEMENT, Skill.HEADING)
        Metric.AERIALS -> listOf(Skill.HEADING, Skill.EXPLOSIVENESS)
        Metric.DEF_ERRORS -> listOf(Skill.CONCENTRATION, Skill.ERROR_MANAGEMENT)
        Metric.SAVE_PCT, Metric.SAVES -> listOf(Skill.GOALKEEPING, Skill.CONCENTRATION)
        Metric.KEY_PASSES, Metric.CHANCES, Metric.ASSISTS -> listOf(Skill.VISION, Skill.PASSING)
        Metric.SHOT_ACCURACY, Metric.GOALS -> listOf(Skill.FINISHING, Skill.PRESSURE)
        Metric.DISTANCE -> listOf(Skill.ENDURANCE)
        Metric.HI_DISTANCE, Metric.SPRINTS -> listOf(Skill.REPEATED_SPRINTS, Skill.ENDURANCE)
        Metric.MAX_SPEED -> listOf(Skill.SPEED, Skill.ACCELERATION)
        Metric.ACCELERATIONS -> listOf(Skill.ACCELERATION, Skill.EXPLOSIVENESS)
        Metric.DECELERATIONS -> listOf(Skill.AGILITY)
        Metric.T_POSITIONING -> listOf(Skill.PLACEMENT, Skill.GAME_READING)
        Metric.T_INVOLVEMENT -> listOf(Skill.VISION, Skill.OFF_BALL_MOVEMENT)
        Metric.T_INSTRUCTIONS -> listOf(Skill.DISCIPLINE, Skill.CONCENTRATION)
        Metric.T_DECISION -> listOf(Skill.DECISION_MAKING, Skill.VISION)
        Metric.T_AVAILABILITY -> listOf(Skill.OFF_BALL_MOVEMENT, Skill.SPACE_MANAGEMENT)
        Metric.T_OFF_BALL -> listOf(Skill.OFF_BALL_MOVEMENT, Skill.ANTICIPATION)
        Metric.T_SPACE -> listOf(Skill.SPACE_MANAGEMENT, Skill.PLACEMENT)
    }

    fun valueText(m: Metric, v: Double): String = when (m.kind) {
        MetricKind.RATIO -> "${fmt(v)} %"
        MetricKind.SCALE10 -> "${fmt(v / 10)}/10"
        else -> "${fmt(v)}${if (m.unit.isNotBlank()) " ${m.unit}" else ""}"
    }

    private fun interpretationFor(ms: MetricScore, weak: Boolean, positionLabel: String): String {
        val m = ms.metric
        if (!weak) return "Point d'appui de ton profil de ${positionLabel.lowercase()} : continue à t'appuyer dessus."
        return when (m) {
            Metric.DRIBBLE_SUCCESS -> "Ton efficacité en un contre un est limitée : travaille la technique de feinte, le changement de rythme et le choix du moment pour dribbler."
            Metric.PASS_ACCURACY -> "La précision de passe peut venir de la technique (surface de contact) mais aussi de la prise d'information avant réception."
            Metric.BALLS_LOST -> "Les pertes de balle répétées traduisent souvent un manque de protection du ballon ou des choix trop risqués : la prise de décision est un levier."
            Metric.HI_DISTANCE, Metric.SPRINTS -> "Le volume d'efforts intenses est faible pour ton poste : développe ta capacité à répéter les sprints."
            Metric.MAX_SPEED -> "La vitesse maximale déclarée est sous le référentiel : un travail d'accélération et de vitesse lancée, avec récupération complète, est conseillé."
            Metric.SHOT_ACCURACY, Metric.GOALS -> "L'efficacité devant le but peut progresser : privilégie la précision et la qualité de la dernière touche."
            Metric.DUEL_SUCCESS -> "Les duels perdus pèsent sur ton influence : travaille l'engagement, le placement du corps et la protection."
            Metric.DEF_ERRORS -> "Les erreurs défensives sont souvent liées à la concentration et à la gestion des moments clés."
            else -> if (m.category == Category.TACTIQUE) "Ton auto-évaluation tactique est basse sur ce critère : un travail spécifique de compréhension du jeu est recommandé."
            else "Cet indicateur est sous le référentiel attendu pour ton poste et ton niveau."
        }
    }

    private fun toInsight(ms: MetricScore, weak: Boolean, ctx: PlayerContext, goals: List<Goal>): Insight {
        val linked = goals.any { it.metric == ms.metric }
        val skills = skillsFor(ms.metric)
        val exercises = skills.flatMap { ExerciseCatalog.forSkill(it) }
            .filter { it.suitsPosition(ctx.position.group) && it.id != "warmup_dynamic" && it.id != "cooldown_stretch" }
            .distinctBy { it.id }.take(3).map { it.id }
        val ref = if (ms.metric.inverted) "référentiel ≤ ${fmt(ms.good)}" else "référentiel excellent ${valueText(ms.metric, ms.good)}"
        val statement = "${ms.metric.label} : ${valueText(ms.metric, ms.value)} — sous-note ${com.fpi.engine.util.n10(ms.score)} ($ref pour ${ctx.position.label.lowercase()}, ${ctx.level.label.lowercase()})."
        val gap = if (weak) (60.0 - ms.score) else ms.score
        val priority = round1(gap * ms.relevance * (if (linked) 1.5 else 1.0))
        return Insight(ms.metric, ms.value, ms.score, statement, interpretationFor(ms, weak, ctx.position.label), skills, exercises, priority, linked)
    }

    fun strengths(rating: MatchRating, ctx: PlayerContext): List<Insight> =
        rating.metrics.filter { it.relevance >= 2 && it.score >= 70 }
            .map { toInsight(it, false, ctx, ctx.goals) }
            .sortedByDescending { it.priority }.take(3)

    fun weaknesses(rating: MatchRating, ctx: PlayerContext): List<Insight> =
        rating.metrics.filter { it.relevance >= 1 && it.score < 60 }
            .map { toInsight(it, true, ctx, ctx.goals) }
            .sortedByDescending { it.priority }.take(4)

    fun analyze(current: RatedMatch, previous: List<RatedMatch>, ctx: PlayerContext): MatchAnalysis {
        val r = current.rating
        val strengths = strengths(r, ctx)
        val weaknesses = weaknesses(r, ctx)
        val goalChecks = ctx.goals.map { g ->
            val v = r.metrics.firstOrNull { it.metric == g.metric }?.value
            GoalCheck(g, v, v?.let { if (g.metric.inverted) it <= g.target else it >= g.target })
        }
        val prev = previous.filter { it.match.id != current.match.id && !it.date.isAfter(current.date) }.takeLast(5)
        val evolution = mutableMapOf<Category, Double>()
        for (c in Category.MATCH) {
            val now = r.categoryScore(c) ?: continue
            val before = prev.mapNotNull { it.rating.categoryScore(c) }
            if (before.isNotEmpty()) evolution[c] = round1(now - before.average())
        }
        val prevOverall = prev.mapNotNull { it.rating.overall }
        val overallEvo = if (r.overall != null && prevOverall.isNotEmpty()) round1(r.overall - prevOverall.average()) else null

        val summary = buildString {
            if (r.overall == null) { append("Pas assez de statistiques pour calculer une note générale. "); return@buildString }
            append("Note générale ${com.fpi.engine.util.rating10(r.overall)}/10 au poste de ${current.match.position.label.lowercase()}")
            if (overallEvo != null) append(" (${com.fpi.engine.util.signed10(overallEvo)} vs ta moyenne des ${prevOverall.size} simulation(s) précédente(s))")
            append(". ")
            strengths.firstOrNull()?.let { append("Principal point fort : ${it.metric.label.lowercase()}. ") }
            weaknesses.firstOrNull()?.let { append("Axe prioritaire : ${it.metric.label.lowercase()}. ") }
            append("Fiabilité de l'analyse : ${r.reliabilityLevel.label.lowercase()} (${fmt(r.reliability, 0)} %).")
        }
        val limits = buildList {
            add("Analyse fondée uniquement sur des statistiques saisies ou simulées : il ne s'agit pas d'une mesure réelle.")
            addAll(r.notes)
            if (r.missingStats.isNotEmpty()) add("${r.missingStats.size} statistique(s) utile(s) pour ton poste non renseignée(s) : non pénalisées, mais la fiabilité baisse.")
        }
        return MatchAnalysis(strengths, weaknesses, goalChecks, evolution, overallEvo, summary, limits)
    }

    /** Agrège les faiblesses sur les derniers matchs (moyenne des sous-notes) pour construire un programme. */
    fun recurringWeaknesses(history: List<RatedMatch>, ctx: PlayerContext, lastN: Int = 3): List<Insight> {
        val recent = history.sortedBy { it.date }.takeLast(lastN)
        if (recent.isEmpty()) return emptyList()
        val byMetric = recent.flatMap { it.rating.metrics }.groupBy { it.metric }
        val averaged = byMetric.map { (m, list) ->
            MetricScore(m, round1(list.map { it.value }.average()), round1(list.map { it.score }.average()), list.first().relevance, list.first().poor, list.first().good)
        }
        val fake = MatchRating(null, emptyMap(), averaged, 100.0, emptyList(), emptyList(), emptyList())
        return weaknesses(fake, ctx)
    }

    /** Interprétation textuelle de l'indice de progression (ex. « +8 points sur 30 jours… »). */
    fun progressNarrative(report: ProgressReport, periodLabel: String): String {
        val cur = report.current ?: return "Aucune simulation enregistrée : crée ton premier match simulé pour calculer ton FPI Progress Index."
        return buildString {
            val d = report.periodDelta
            when {
                d == null -> append("Ton FPI Progress Index est de ${com.fpi.engine.util.n10(cur.index)}. Il faut davantage d'historique pour mesurer une évolution sur $periodLabel. ")
                d >= 1 -> append("Ton indice de progression FPI a augmenté de ${com.fpi.engine.util.rating10(d)} sur $periodLabel. ")
                d <= -1 -> append("Ton indice de progression FPI a baissé de ${com.fpi.engine.util.rating10(-d)} sur $periodLabel. ")
                else -> append("Ton indice de progression FPI est stable sur $periodLabel (${com.fpi.engine.util.signed10(d)}). ")
            }
            val up = report.skills.filter { it.trend == Trend.IMPROVING }.take(2)
            val flat = report.skills.filter { it.trend == Trend.STAGNANT }.take(1)
            val down = report.skills.filter { it.trend == Trend.REGRESSING }.take(2)
            if (up.isNotEmpty()) append("${up.joinToString(" et ") { it.metric.label }} montre${if (up.size > 1) "nt" else ""} une amélioration. ")
            if (down.isNotEmpty()) append("En revanche, ${down.joinToString(" et ") { it.metric.label.lowercase() }} ${if (down.size > 1) "sont" else "est"} en recul. ")
            else if (flat.isNotEmpty()) append("En revanche, ${flat.first().metric.label.lowercase()} reste stable. ")
            val target = down.firstOrNull() ?: flat.firstOrNull()
            if (target != null) {
                val skill = skillsFor(target.metric).first()
                append("Nous te recommandons d'intégrer un travail spécifique : ${skill.label.lowercase()}. ")
            }
            if (report.skills.isEmpty()) append("Les tendances par compétence apparaîtront avec au moins 2 simulations dans chaque période comparée. ")
            append("Fiabilité : ${fmt(cur.reliability, 0)} % (${cur.matchCount} simulation(s)).")
        }
    }
}
