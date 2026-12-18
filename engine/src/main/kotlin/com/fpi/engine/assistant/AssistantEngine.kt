package com.fpi.engine.assistant

import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.heatmap.HeatmapAnalysis
import com.fpi.engine.model.Category
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.progress.ProgressReport
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.progress.Trend
import com.fpi.engine.readiness.ReadinessLevel
import com.fpi.engine.readiness.ReadinessResult
import com.fpi.engine.training.ExerciseCatalog
import com.fpi.engine.util.fmt
import com.fpi.engine.util.frDate
import com.fpi.engine.util.normalizeText
import com.fpi.engine.util.signed

enum class SectionKind(val label: String) {
    STATS("Statistiques"), INTERPRETATION("Interprétation"), HYPOTHESIS("Hypothèses"),
    RECOMMENDATION("Recommandations"), WARNING("Limites et précautions"),
}

data class AnswerSection(val kind: SectionKind, val lines: List<String>)

data class AssistantAnswer(val title: String, val sections: List<AnswerSection>) {
    fun asText(): String = buildString {
        appendLine(title)
        sections.forEach { s -> appendLine(); appendLine(s.kind.label.uppercase()); s.lines.forEach { appendLine("• $it") } }
    }.trim()
}

data class AssistantContext(
    val player: PlayerContext,
    val history: List<RatedMatch>,
    val progress: ProgressReport?,
    val readiness: ReadinessResult?,
    val heatmap: HeatmapAnalysis?,
)

enum class Intent { CATEGORY_WHY, TOP_FLAWS, STRENGTHS, THIS_WEEK, FINISHING, STAGNATION, PRE_MATCH, POSITION, READINESS, NUTRITION, HEATMAP, SUMMARY }

/**
 * Assistant FPI local. Il n'invente aucun chiffre : toutes les valeurs proviennent du moteur statistique.
 * Il s'exécute entièrement sur l'appareil, sans connexion ni serveur.
 */
object AssistantEngine {

    val EXAMPLES = listOf(
        "Pourquoi ma note technique est-elle faible ?",
        "Quels sont mes trois principaux défauts ?",
        "Que dois-je travailler cette semaine ?",
        "Comment améliorer mon efficacité devant le but ?",
        "Pourquoi mon indice de progression stagne-t-il ?",
        "Quel programme me recommandes-tu avant mon prochain match simulé ?",
        "Comment améliorer mes performances sur mon poste ?",
    )

    fun detectIntent(question: String): Pair<Intent, Category?> {
        val q = normalizeText(question)
        val cat = when {
            "techni" in q -> Category.TECHNIQUE
            "physi" in q -> Category.PHYSIQUE
            "tacti" in q -> Category.TACTIQUE
            "defensi" in q -> Category.DEFENSIF
            "offensi" in q -> Category.OFFENSIF
            else -> null
        }
        val intent = when {
            "stagn" in q || ("indice" in q && "progress" in q) || "progresse pas" in q -> Intent.STAGNATION
            "prochain match" in q || "avant mon match" in q || "avant le match" in q -> Intent.PRE_MATCH
            cat != null && ("pourquoi" in q || "faible" in q || "basse" in q || "note" in q) -> Intent.CATEGORY_WHY
            "defaut" in q || "faiblesse" in q || "points faibles" in q || "lacune" in q -> Intent.TOP_FLAWS
            "point fort" in q || "points forts" in q || "qualite" in q -> Intent.STRENGTHS
            "but" in q || "finition" in q || "marquer" in q || "efficacite" in q || "tir" in q -> Intent.FINISHING
            "semaine" in q || "travailler" in q || "programme" in q || "entrainement" in q -> Intent.THIS_WEEK
            "fatigue" in q || "recuper" in q || "sommeil" in q || "disponibilite" in q || "douleur" in q -> Intent.READINESS
            "manger" in q || "nutrition" in q || "repas" in q || "aliment" in q || "allerg" in q -> Intent.NUTRITION
            "heatmap" in q || "zone" in q || "terrain" in q || "placement" in q -> Intent.HEATMAP
            "poste" in q -> Intent.POSITION
            else -> Intent.SUMMARY
        }
        return intent to cat
    }

    private fun noData() = AssistantAnswer("Pas encore de données", listOf(
        AnswerSection(SectionKind.STATS, listOf("Aucune simulation de match enregistrée.")),
        AnswerSection(SectionKind.RECOMMENDATION, listOf("Crée un match simulé dans l'onglet Matchs : l'assistant pourra ensuite analyser tes statistiques.")),
    ))

    private fun mv(m: Metric, v: Double) = InsightEngine.valueText(m, v)

    private fun exerciseLine(id: String): String? = ExerciseCatalog.byId(id)?.let { "${it.name} (${it.durationMin} min, ${it.difficultyLabel.lowercase()})" }

    fun answer(question: String, c: AssistantContext): AssistantAnswer {
        val (intent, cat) = detectIntent(question)
        if (c.history.isEmpty() && intent !in setOf(Intent.READINESS, Intent.NUTRITION)) return noData()
        val last = c.history.maxByOrNull { it.date }
        val p = c.player
        return when (intent) {
            Intent.CATEGORY_WHY -> categoryWhy(cat!!, last!!, c)
            Intent.TOP_FLAWS -> {
                val w = InsightEngine.recurringWeaknesses(c.history, p).take(3)
                AssistantAnswer("Tes trois principaux axes de progression", listOfNotNull(
                    AnswerSection(SectionKind.STATS, if (w.isEmpty()) listOf("Aucun indicateur sous le seuil de 6/10 sur tes 3 dernières simulations.") else w.map { it.statement }),
                    if (w.isNotEmpty()) AnswerSection(SectionKind.INTERPRETATION, w.map { it.interpretation }) else null,
                    AnswerSection(SectionKind.RECOMMENDATION, w.flatMap { it.exerciseIds.take(1) }.mapNotNull(::exerciseLine).ifEmpty { listOf("Continue ton programme d'entretien.") }),
                    AnswerSection(SectionKind.WARNING, listOf("Moyenne des 3 dernières simulations (${c.history.takeLast(3).size} disponible(s)) ; poste de référence : ${p.position.label}.")),
                ))
            }
            Intent.STRENGTHS -> {
                val s = InsightEngine.strengths(last!!.rating, p)
                AssistantAnswer("Tes points forts", listOf(
                    AnswerSection(SectionKind.STATS, s.map { it.statement }.ifEmpty { listOf("Aucun indicateur ≥ 7/10 sur ta dernière simulation.") }),
                    AnswerSection(SectionKind.INTERPRETATION, listOf("Un point fort est un indicateur pertinent pour ton poste dont la sous-note atteint au moins 7/10.")),
                ))
            }
            Intent.FINISHING -> finishing(c)
            Intent.THIS_WEEK -> thisWeek(c, preMatch = false)
            Intent.PRE_MATCH -> thisWeek(c, preMatch = true)
            Intent.STAGNATION -> stagnation(c)
            Intent.POSITION -> position(c)
            Intent.READINESS -> readiness(c)
            Intent.NUTRITION -> AssistantAnswer("Nutrition", listOf(
                AnswerSection(SectionKind.RECOMMENDATION, listOf(
                    "Ouvre le module Nutrition : chaque repas proposé est filtré par ton profil d'allergènes avant affichage.",
                    "Priorité : glucides complexes avant l'effort, protéines + glucides dans l'heure qui suit, hydratation régulière.",
                )),
                AnswerSection(SectionKind.WARNING, listOf(
                    "L'assistant ne propose pas d'aliments en dehors du catalogue vérifié par la logique de sécurité allergènes.",
                    if (p.isMinor) "Joueur mineur : recommandations prudentes, demande conseil à un professionnel de santé." else "Ces conseils ne remplacent pas un diététicien du sport.",
                )),
            ))
            Intent.HEATMAP -> heatmap(c)
            Intent.SUMMARY -> summary(c)
        }
    }

    private fun categoryWhy(cat: Category, last: RatedMatch, c: AssistantContext): AssistantAnswer {
        val r = last.rating
        val score = r.categoryScore(cat)
        val metrics = r.metrics.filter { it.metric.category == cat }.sortedBy { it.score }
        val missing = r.missingStats.filter { k -> Metric.entries.any { it.category == cat && k in it.sources } }
        val stats = buildList {
            add("Note ${cat.label.lowercase()} : ${score?.let { com.fpi.engine.util.n10(it) } ?: "non calculable"} (dernière simulation du ${frDate(last.date)}).")
            metrics.forEach { add("${it.metric.label} : ${mv(it.metric, it.value)} → ${com.fpi.engine.util.n10(it.score)} (poids ${it.relevance})") }
            if (missing.isNotEmpty()) add("Non renseigné : ${missing.joinToString { it.label.lowercase() }}.")
        }
        val low = metrics.filter { it.score < 50 }
        return AssistantAnswer("Pourquoi ta note ${cat.label.lowercase()} est-elle à ce niveau ?", listOf(
            AnswerSection(SectionKind.STATS, stats),
            AnswerSection(SectionKind.INTERPRETATION, if (low.isEmpty()) listOf("Aucun indicateur ${cat.label.lowercase()} n'est sous 5/10 : la note est tirée par l'ensemble plutôt que par un défaut isolé.")
            else low.take(3).map { "${it.metric.label} tire la note vers le bas (${com.fpi.engine.util.n10(it.score)} avec un poids ${it.relevance} pour ton poste)." }),
            AnswerSection(SectionKind.HYPOTHESIS, listOf("Les référentiels dépendent de ton poste (${last.match.position.label}), de ton niveau (${c.player.level.label}) et de la difficulté déclarée (${last.match.difficulty.label}).")),
            AnswerSection(SectionKind.RECOMMENDATION, low.take(2).flatMap { InsightEngine.skillsFor(it.metric).take(1) }.flatMap { ExerciseCatalog.forSkill(it).take(1) }
                .map { "${it.name} — ${it.objective}" }.ifEmpty { listOf("Maintiens ta régularité sur cette catégorie.") }),
        ))
    }

    private fun finishing(c: AssistantContext): AssistantAnswer {
        val recent = c.history.sortedBy { it.date }.takeLast(5)
        val on = recent.sumOf { it.match.stats[com.fpi.engine.model.StatKey.SHOTS_ON_TARGET] ?: 0.0 }
        val off = recent.sumOf { it.match.stats[com.fpi.engine.model.StatKey.SHOTS_OFF_TARGET] ?: 0.0 }
        val goals = recent.sumOf { it.match.stats[com.fpi.engine.model.StatKey.GOALS] ?: 0.0 }
        val shots = on + off
        val stats = buildList {
            add("Sur tes ${recent.size} dernière(s) simulation(s) : ${fmt(goals, 0)} but(s), ${fmt(on, 0)} tir(s) cadré(s), ${fmt(off, 0)} non cadré(s).")
            if (shots >= 3) {
                add("Précision : ${fmt(on / shots * 100)} % de tirs cadrés.")
                add("Conversion : ${fmt(goals / shots * 100)} % des tirs transformés.")
            } else add("Moins de 3 tirs renseignés : échantillon insuffisant pour juger l'efficacité.")
        }
        val interp = buildList {
            if (shots >= 3 && on / shots < 0.4) add("Ta précision est le premier levier : beaucoup de tirs ne sont pas cadrés.")
            else if (shots >= 3 && on > 0 && goals / on < 0.3) add("Tu cadres correctement mais convertis peu : travaille le placement et le choix de zone.")
            else if (shots >= 3) add("Ton efficacité est correcte ; augmente le volume d'occasions en travaillant tes appels.")
        }
        return AssistantAnswer("Améliorer ton efficacité devant le but", listOf(
            AnswerSection(SectionKind.STATS, stats),
            AnswerSection(SectionKind.INTERPRETATION, interp.ifEmpty { listOf("Pas assez de données pour interpréter.") }),
            AnswerSection(SectionKind.RECOMMENDATION, listOfNotNull(exerciseLine("finishing_placement"), exerciseLine("finishing_first_time"), exerciseLine("pressure_penalties"), exerciseLine("third_man_runs"))),
        ))
    }

    private fun thisWeek(c: AssistantContext, preMatch: Boolean): AssistantAnswer {
        val w = InsightEngine.recurringWeaknesses(c.history, c.player).take(3)
        val rd = c.readiness
        val reco = buildList {
            if (rd?.medicalAdvice == true) add("Priorité santé : douleur importante déclarée, demande un avis médical avant tout entraînement intense.")
            if (rd?.level == ReadinessLevel.ALERT || rd?.level == ReadinessLevel.RECOVERY) add("Ta disponibilité physique est basse (${com.fpi.engine.util.n10(rd.score ?: 0.0)}) : commence par une récupération active.")
            if (preMatch) {
                add("J-3 : séance technique d'intensité modérée ciblée sur ${w.firstOrNull()?.skills?.first()?.label?.lowercase() ?: "tes fondamentaux"}.")
                add("J-2 : séance tactique courte (placement, prise d'information) sans sprint maximal répété.")
                add("J-1 : activation légère (20-30 min) + routine mentale (visualisation).")
                add("Jour J : repas d'avant-match 3 à 4 h avant, hydratation régulière.")
            } else {
                w.forEach { ins -> ins.exerciseIds.firstOrNull()?.let(::exerciseLine)?.let { add("${ins.skills.first().label} : $it") } }
                add("Génère ton programme hebdomadaire complet dans l'onglet Entraînement pour planifier ces exercices.")
            }
        }
        return AssistantAnswer(if (preMatch) "Programme avant ton prochain match simulé" else "Ce que tu dois travailler cette semaine", listOfNotNull(
            AnswerSection(SectionKind.STATS, w.map { it.statement }.ifEmpty { listOf("Pas de lacune marquée sur tes dernières simulations.") }),
            rd?.score?.let { AnswerSection(SectionKind.INTERPRETATION, listOf("FPI Physical Readiness du ${frDate(rd.date)} : ${com.fpi.engine.util.n10(it)} (${rd.level?.label?.lowercase()}).")) },
            AnswerSection(SectionKind.RECOMMENDATION, reco),
            AnswerSection(SectionKind.WARNING, listOf("Charge adaptée à ton niveau (${c.player.level.label})${if (c.player.isMinor) " et à ton âge" else ""}. Arrête en cas de douleur.")),
        ))
    }

    private fun stagnation(c: AssistantContext): AssistantAnswer {
        val pr = c.progress ?: return noData()
        val cur = pr.current ?: return noData()
        val flat = pr.skills.filter { it.trend == Trend.STAGNANT }
        val down = pr.skills.filter { it.trend == Trend.REGRESSING }
        val up = pr.skills.filter { it.trend == Trend.IMPROVING }
        val stats = buildList {
            add("FPI Progress Index : ${com.fpi.engine.util.n10(cur.index)}${pr.delta30?.let { " (${com.fpi.engine.util.signed10(it)} sur 30 jours)" } ?: ""}.")
            add("Simulations prises en compte : ${cur.matchCount}. Fiabilité : ${fmt(cur.reliability, 0)} %.")
            up.take(2).forEach { add("En hausse : ${it.metric.label} (${com.fpi.engine.util.signed10(it.delta)} de sous-note).") }
            down.take(2).forEach { add("En baisse : ${it.metric.label} (${com.fpi.engine.util.signed10(it.delta)}).") }
            flat.take(2).forEach { add("Stable : ${it.metric.label}.") }
        }
        val interp = buildList {
            if (cur.matchCount < 4) add("Avec moins de 4 simulations, la tendance n'est pas encore mesurable : l'indice reflète surtout ton niveau.")
            if (down.isNotEmpty() && up.isNotEmpty()) add("Tes progrès sur certains indicateurs sont compensés par des baisses sur d'autres : l'indice global reste plat.")
            if (pr.skills.isNotEmpty() && flat.size >= pr.skills.size / 2) add("La majorité de tes indicateurs sont stables : ton entraînement actuel entretient ton niveau sans le faire évoluer.")
            if (pr.goals.isNotEmpty() && pr.goals.none { it.achieved }) add("Aucun de tes objectifs n'est encore atteint : la composante « objectifs » freine l'indice.")
        }
        return AssistantAnswer("Pourquoi ton indice de progression évolue peu", listOf(
            AnswerSection(SectionKind.STATS, stats),
            AnswerSection(SectionKind.INTERPRETATION, interp.ifEmpty { listOf("Ton indice évolue normalement ; aucune stagnation marquée n'est détectée.") }),
            AnswerSection(SectionKind.HYPOTHESIS, listOf("Hypothèse : l'absence de travail ciblé sur tes indicateurs stables ou en baisse. Elle doit être vérifiée par tes prochaines simulations.")),
            AnswerSection(SectionKind.RECOMMENDATION, (down + flat).take(2).map { "Travail ciblé : ${InsightEngine.skillsFor(it.metric).first().label.lowercase()} (${it.metric.label.lowercase()})." }
                .ifEmpty { listOf("Continue et renseigne des simulations complètes pour affiner l'analyse.") }),
        ))
    }

    private fun position(c: AssistantContext): AssistantAnswer {
        val p = c.player.position
        val key = Metric.entries.filter { it.relevanceFor(p.group) == 3 }
        val last = c.history.maxByOrNull { it.date }!!
        val stats = key.map { m -> last.rating.metricScore(m)?.let { "${m.label} : ${mv(m, it.value)} → ${com.fpi.engine.util.n10(it.score)}" } ?: "${m.label} : non renseigné" }
        val weights = Category.MATCH.joinToString { "${it.label} ${fmt(com.fpi.engine.rating.MatchRatingEngine.categoryWeight(p, it) * 100, 0)} %" }
        val weakest = key.mapNotNull { last.rating.metricScore(it) }.minByOrNull { it.score }
        return AssistantAnswer("Performer au poste de ${p.label.lowercase()}", listOfNotNull(
            AnswerSection(SectionKind.STATS, listOf("Pondérations FPI de ton poste : $weights.") + stats),
            weakest?.let { AnswerSection(SectionKind.INTERPRETATION, listOf("Parmi les indicateurs clés de ton poste, ${it.metric.label.lowercase()} est le plus faible (${com.fpi.engine.util.n10(it.score)}).")) },
            AnswerSection(SectionKind.RECOMMENDATION, (weakest?.let { InsightEngine.skillsFor(it.metric) } ?: emptyList()).take(2)
                .flatMap { ExerciseCatalog.forSkill(it).filter { e -> e.suitsPosition(p.group) }.take(1) }.map { "${it.name} — ${it.objective}" }
                .ifEmpty { listOf("Renseigne les indicateurs clés de ton poste pour une analyse ciblée.") }),
        ))
    }

    private fun readiness(c: AssistantContext): AssistantAnswer {
        val r = c.readiness ?: return AssistantAnswer("Disponibilité physique", listOf(
            AnswerSection(SectionKind.RECOMMENDATION, listOf("Fais ta saisie quotidienne FPI Physical Readiness (moins d'une minute) pour obtenir une recommandation.")),
        ))
        return AssistantAnswer("Ta disponibilité physique", listOf(
            AnswerSection(SectionKind.STATS, listOf("FPI Physical Readiness du ${frDate(r.date)} : ${r.score?.let { com.fpi.engine.util.n10(it) } ?: "non calculable"} — fiabilité ${fmt(r.reliability, 0)} %.") +
                r.components.map { "${it.key} : ${com.fpi.engine.util.n10(it.value)}" }),
            AnswerSection(SectionKind.INTERPRETATION, (listOfNotNull(r.level?.label) + r.flags)),
            AnswerSection(SectionKind.RECOMMENDATION, r.recommendations),
            AnswerSection(SectionKind.WARNING, listOf("Indicateur informatif fondé sur tes déclarations : ce n'est ni un diagnostic médical ni une certification d'aptitude.")),
        ))
    }

    private fun heatmap(c: AssistantContext): AssistantAnswer {
        val h = c.heatmap ?: return AssistantAnswer("Heatmap simulée", listOf(
            AnswerSection(SectionKind.RECOMMENDATION, listOf("Crée une configuration dans FPI Player Heatmap pour que je puisse l'interpréter.")),
        ))
        return AssistantAnswer("Lecture de ta heatmap simulée", listOf(
            AnswerSection(SectionKind.STATS, listOf(
                "Tiers défensif / médian / offensif : ${fmt(h.thirds.first)} % / ${fmt(h.thirds.second)} % / ${fmt(h.thirds.third)} %.",
                "Couloir gauche / axe / couloir droit : ${fmt(h.lanes.first)} % / ${fmt(h.lanes.second)} % / ${fmt(h.lanes.third)} %.",
                "Surface adverse : ${fmt(h.opponentBox)} %.",
            )),
            AnswerSection(SectionKind.INTERPRETATION, h.observations + h.roleComment),
            AnswerSection(SectionKind.WARNING, listOf("Cartographie simulée à partir de zones saisies : ce n'est pas une mesure réelle de tes déplacements.")),
        ))
    }

    private fun summary(c: AssistantContext): AssistantAnswer {
        val last = c.history.maxByOrNull { it.date }!!
        val a = InsightEngine.analyze(last, c.history, c.player)
        return AssistantAnswer("Synthèse de ta dernière simulation", listOf(
            AnswerSection(SectionKind.STATS, listOf(a.summary) + a.strengths.map { "Point fort — ${it.statement}" } + a.weaknesses.map { "À travailler — ${it.statement}" }),
            AnswerSection(SectionKind.RECOMMENDATION, a.weaknesses.take(2).map { it.interpretation }),
            AnswerSection(SectionKind.WARNING, a.limits + "Exemples de questions : ${EXAMPLES.take(3).joinToString(" / ")}"),
        ))
    }

    /** Objectif hebdomadaire affiché sur le tableau de bord. */
    fun weeklyObjective(c: AssistantContext): String? {
        val w = InsightEngine.recurringWeaknesses(c.history, c.player).firstOrNull() ?: return null
        val m = w.metric
        val target = when (m.kind) {
            MetricKind.RATIO -> (w.value + 5).coerceAtMost(100.0)
            MetricKind.SCALE10 -> (w.value + 10).coerceAtMost(100.0)
            MetricKind.ABSOLUTE -> w.value + 0.5
            MetricKind.PER90 -> if (m.inverted) (w.value * 0.9) else (w.value * 1.15).coerceAtLeast(w.value + 0.5)
        }
        return "${w.skills.first().label} : faire passer ${m.label.lowercase()} de ${mv(m, w.value)} à ${mv(m, com.fpi.engine.util.round1(target))} sur tes prochaines simulations."
    }
}
