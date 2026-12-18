package com.fpi.engine.training

import com.fpi.engine.analysis.Insight
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Level
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.readiness.ReadinessLevel
import java.time.DayOfWeek

enum class SessionType(val label: String, val intensity: Intensity) {
    TECHNIQUE("Technique et contrôle de balle", Intensity.MODERATE),
    PHYSIQUE("Vitesse et explosivité", Intensity.HIGH),
    TACTIQUE("Tactique et prise de décision", Intensity.MODERATE),
    SPECIFIQUE("Travail spécifique au poste", Intensity.MODERATE),
    RECUPERATION("Récupération active", Intensity.LOW),
    MATCH("Match ou simulation", Intensity.HIGH),
    REPOS("Repos", Intensity.LOW),
}

data class PlannedExercise(val exerciseId: String, val why: String)

data class DayPlan(
    val day: DayOfWeek,
    val type: SessionType,
    val exercises: List<PlannedExercise>,
    val totalMinutes: Int,
)

data class FocusItem(val insight: Insight)

data class TrainingProgram(
    val title: String,
    val focus: List<Insight>,
    val days: List<DayPlan>,
    val notes: List<String>,
)

data class ProgramRequest(
    val ctx: PlayerContext,
    val weaknesses: List<Insight>,
    val readinessToday: ReadinessLevel? = null,
    val today: DayOfWeek = DayOfWeek.MONDAY,
    val matchDay: DayOfWeek? = DayOfWeek.SATURDAY,
    val availableDays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val equipment: Set<Equipment> = Equipment.entries.toSet(),
)

/**
 * Génère un programme hebdomadaire à partir des lacunes identifiées par le moteur.
 * Garde-fous : jamais deux jours intenses consécutifs, veille de match légère, volume plafonné
 * selon le niveau et l'âge, séance du jour allégée si la disponibilité physique est faible.
 */
object ProgramGenerator {

    fun maxSessions(ctx: PlayerContext): Int {
        var max = when (ctx.level) { Level.BEGINNER -> 3; Level.AMATEUR -> 4; Level.CONFIRMED -> 5; else -> 6 }
        if (ctx.isMinor) max = minOf(max, if ((ctx.ageYears ?: 18) < 14) 3 else 4)
        return max
    }

    fun sessionMinutes(ctx: PlayerContext): Int {
        var m = when (ctx.level) { Level.BEGINNER -> 45; Level.AMATEUR -> 60; Level.CONFIRMED -> 75; else -> 90 }
        if (ctx.isMinor) m = minOf(m, if ((ctx.ageYears ?: 18) < 14) 50 else 70)
        return m
    }

    fun maxDifficulty(level: Level) = when (level) { Level.BEGINNER -> 1; Level.AMATEUR -> 2; else -> 3 }

    private fun typeFor(insight: Insight): SessionType = when (insight.skills.first().category) {
        ExerciseCategory.TECHNIQUE -> SessionType.TECHNIQUE
        ExerciseCategory.PHYSIQUE -> SessionType.PHYSIQUE
        ExerciseCategory.TACTIQUE, ExerciseCategory.MENTAL -> SessionType.TACTIQUE
        ExerciseCategory.RECUPERATION -> SessionType.RECUPERATION
    }

    fun generate(req: ProgramRequest): TrainingProgram {
        val ctx = req.ctx
        val notes = mutableListOf<String>()
        val sessionsWanted = req.ctx.trainingsPerWeek.coerceIn(1, 7)
        val sessions = minOf(sessionsWanted, maxSessions(ctx))
        if (sessions < sessionsWanted) notes += "Nombre de séances limité à $sessions par semaine (niveau ${ctx.level.label.lowercase()}${if (ctx.isMinor) ", joueur mineur" else ""}) pour éviter une charge excessive."

        // 1) Jours fixes : match, lendemain de match en récupération.
        val plan = linkedMapOf<DayOfWeek, SessionType>()
        req.matchDay?.let { md ->
            plan[md] = SessionType.MATCH
            plan[md.plus(1)] = SessionType.RECUPERATION
        }
        // 2) Ordre de priorité des types selon les lacunes.
        val focusTypes = req.weaknesses.map { typeFor(it) }.distinct()
        val rotation = (focusTypes + listOf(SessionType.TECHNIQUE, SessionType.PHYSIQUE, SessionType.TACTIQUE, SessionType.SPECIFIQUE)).distinct()
        val free = DayOfWeek.entries.filter { it in req.availableDays && it !in plan.keys }
        // Répartition homogène dans la semaine (ex. 2 séances sur 5 jours → mardi et jeudi) plutôt que des jours consécutifs.
        val candidates = if (sessions >= free.size) free
            else (0 until sessions).map { i -> free[((i + 0.5) * free.size / sessions).toInt().coerceIn(0, free.lastIndex)] }.distinct()
        var placed = 0; var rot = 0
        for (day in candidates) {
            if (placed >= sessions) break
            var type = rotation[rot % rotation.size]
            val prevHigh = plan[day.minus(1)]?.intensity == Intensity.HIGH
            val nextIsMatch = plan[day.plus(1)] == SessionType.MATCH
            if (type.intensity == Intensity.HIGH && (prevHigh || nextIsMatch)) {
                type = rotation.firstOrNull { it.intensity != Intensity.HIGH } ?: SessionType.TECHNIQUE
            } else rot++
            if (nextIsMatch && type == SessionType.TACTIQUE) type = SessionType.SPECIFIQUE
            plan[day] = type; placed++
        }
        // Récupération mi-semaine si 4 séances ou plus et un jour libre existe.
        for (day in DayOfWeek.entries) if (day !in plan) plan[day] = SessionType.REPOS

        // 3) Disponibilité physique du jour.
        val todayType = plan[req.today]
        if (req.readinessToday != null && todayType != null && todayType != SessionType.REPOS && todayType != SessionType.MATCH) {
            if (req.readinessToday == ReadinessLevel.ALERT) {
                plan[req.today] = SessionType.REPOS
                notes += "Signaux de fatigue importants aujourd'hui : la séance du jour est remplacée par du repos."
            } else if (req.readinessToday == ReadinessLevel.RECOVERY && todayType.intensity != Intensity.LOW) {
                plan[req.today] = SessionType.RECUPERATION
                notes += "Récupération à privilégier aujourd'hui : séance remplacée par une récupération active."
            }
        }

        // 4) Remplissage en exercices.
        val minutes = sessionMinutes(ctx)
        val maxDiff = maxDifficulty(ctx.level)
        val warm = PlannedExercise("warmup_dynamic", "Échauffement systématique pour préparer l'effort et limiter le risque de blessure.")
        val cool = PlannedExercise("cooldown_stretch", "Retour au calme pour favoriser la récupération.")
        fun pool(cat: ExerciseCategory?, skillFilter: Set<Skill>?) = ExerciseCatalog.ALL.filter { e ->
            e.id != "warmup_dynamic" && e.id != "cooldown_stretch" &&
                e.difficulty <= maxDiff && e.suitsPosition(ctx.position.group) &&
                e.equipment.all { it in req.equipment } &&
                (cat == null || e.category == cat) && (skillFilter == null || e.skills.any { it in skillFilter })
        }
        val used = mutableSetOf<String>()
        val days = DayOfWeek.entries.map { day ->
            val type = plan.getValue(day)
            val list = mutableListOf<PlannedExercise>()
            when (type) {
                SessionType.REPOS -> {}
                SessionType.MATCH -> {}
                SessionType.RECUPERATION -> {
                    list += pool(ExerciseCategory.RECUPERATION, null).take(2).map { PlannedExercise(it.id, "Récupération active : favorise le retour à un état de fraîcheur sans charge supplémentaire.") }
                }
                else -> {
                    list += warm
                    val cat = when (type) {
                        SessionType.TECHNIQUE, SessionType.SPECIFIQUE -> ExerciseCategory.TECHNIQUE
                        SessionType.PHYSIQUE -> ExerciseCategory.PHYSIQUE
                        else -> ExerciseCategory.TACTIQUE
                    }
                    var budget = minutes - 22
                    val related = req.weaknesses.filter { typeFor(it).let { t -> t == type || (type == SessionType.SPECIFIQUE && t == SessionType.TECHNIQUE) || (type == SessionType.TACTIQUE && it.skills.first().category == ExerciseCategory.MENTAL) } }
                    for (ins in related) {
                        val ex = pool(null, ins.skills.toSet()).filter { it.id !in used || used.size > 25 }
                            .filter { type != SessionType.SPECIFIQUE || it.intensity != Intensity.HIGH }
                            .firstOrNull { it.durationMin <= budget } ?: continue
                        list += PlannedExercise(ex.id, "Recommandé car ${ins.statement.replaceFirstChar { c -> c.lowercase() }}")
                        used += ex.id; budget -= ex.durationMin
                        if (budget < 10) break
                    }
                    if (budget >= 10) for (ex in pool(cat, null)) {
                        if (ex.id in used || ex.durationMin > budget) continue
                        if (type == SessionType.SPECIFIQUE && ex.intensity == Intensity.HIGH) continue
                        list += PlannedExercise(ex.id, "Complément ${cat.label.lowercase()} adapté à ton poste de ${ctx.position.label.lowercase()}.")
                        used += ex.id; budget -= ex.durationMin
                        if (budget < 10 || list.size >= 4) break
                    }
                    list += cool
                }
            }
            val total = list.sumOf { ExerciseCatalog.byId(it.exerciseId)?.durationMin ?: 0 }
            DayPlan(day, type, list, total)
        }
        if (req.weaknesses.isEmpty()) notes += "Aucune lacune marquée détectée : programme d'entretien équilibré."
        if (ctx.isMinor) notes += "Joueur mineur : volumes réduits, pas de charges lourdes. Fais valider ton programme par ton éducateur."
        notes += "Le programme est indicatif. Arrête l'exercice en cas de douleur et adapte selon ton FPI Physical Readiness."
        val title = if (req.weaknesses.isNotEmpty()) "Programme ciblé : " + req.weaknesses.take(2).joinToString(" + ") { it.skills.first().label.lowercase() }
        else "Programme d'entretien"
        return TrainingProgram(title, req.weaknesses, days, notes)
    }

    fun explainWeakness(i: Insight) = "${i.statement} ${i.interpretation}"

    fun fromHistory(history: List<com.fpi.engine.progress.RatedMatch>, req: ProgramRequest) =
        generate(req.copy(weaknesses = InsightEngine.recurringWeaknesses(history, req.ctx)))
}
