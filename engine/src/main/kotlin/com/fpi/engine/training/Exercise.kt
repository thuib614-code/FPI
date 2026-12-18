package com.fpi.engine.training

import com.fpi.engine.model.PositionGroup

enum class ExerciseCategory(val label: String) {
    TECHNIQUE("Technique"), PHYSIQUE("Physique"), TACTIQUE("Tactique"), MENTAL("Mental"), RECUPERATION("Récupération")
}

enum class Skill(val label: String, val category: ExerciseCategory) {
    PASSING("Précision des passes", ExerciseCategory.TECHNIQUE),
    ORIENTED_CONTROL("Contrôle orienté", ExerciseCategory.TECHNIQUE),
    FIRST_TOUCH("Première touche", ExerciseCategory.TECHNIQUE),
    DRIBBLING("Dribbles", ExerciseCategory.TECHNIQUE),
    BALL_CARRYING("Conduite de balle", ExerciseCategory.TECHNIQUE),
    FINISHING("Finition", ExerciseCategory.TECHNIQUE),
    HEADING("Jeu de tête", ExerciseCategory.TECHNIQUE),
    CROSSING("Centres", ExerciseCategory.TECHNIQUE),
    BALL_PROTECTION("Protection du ballon", ExerciseCategory.TECHNIQUE),
    GOALKEEPING("Technique de gardien", ExerciseCategory.TECHNIQUE),
    SPEED("Vitesse", ExerciseCategory.PHYSIQUE),
    EXPLOSIVENESS("Explosivité", ExerciseCategory.PHYSIQUE),
    ACCELERATION("Accélération", ExerciseCategory.PHYSIQUE),
    ENDURANCE("Endurance", ExerciseCategory.PHYSIQUE),
    REPEATED_SPRINTS("Répétition des sprints", ExerciseCategory.PHYSIQUE),
    AGILITY("Agilité", ExerciseCategory.PHYSIQUE),
    COORDINATION("Coordination", ExerciseCategory.PHYSIQUE),
    POWER("Puissance musculaire", ExerciseCategory.PHYSIQUE),
    PLACEMENT("Placement", ExerciseCategory.TACTIQUE),
    GAME_READING("Lecture du jeu", ExerciseCategory.TACTIQUE),
    ANTICIPATION("Anticipation", ExerciseCategory.TACTIQUE),
    VISION("Vision du jeu", ExerciseCategory.TACTIQUE),
    DECISION_MAKING("Prise de décision", ExerciseCategory.TACTIQUE),
    OFF_BALL_MOVEMENT("Déplacements sans ballon", ExerciseCategory.TACTIQUE),
    SPACE_MANAGEMENT("Gestion des espaces", ExerciseCategory.TACTIQUE),
    CONCENTRATION("Concentration", ExerciseCategory.MENTAL),
    CONFIDENCE("Confiance", ExerciseCategory.MENTAL),
    PRESSURE("Gestion de la pression", ExerciseCategory.MENTAL),
    CONSISTENCY("Régularité", ExerciseCategory.MENTAL),
    DISCIPLINE("Discipline", ExerciseCategory.MENTAL),
    ERROR_MANAGEMENT("Gestion des erreurs", ExerciseCategory.MENTAL),
    ACTIVE_RECOVERY("Récupération active", ExerciseCategory.RECUPERATION),
    MOBILITY("Mobilité", ExerciseCategory.RECUPERATION),
    STRETCHING("Étirements", ExerciseCategory.RECUPERATION);
}

enum class Equipment(val label: String) {
    BALL("Ballon"), CONES("Plots"), GOAL("But"), WALL("Mur"), PARTNER("Partenaire"),
    LADDER("Échelle de rythme"), HURDLES("Mini-haies"), MAT("Tapis"), ELASTIC("Élastique"),
}

enum class Intensity(val label: String) { LOW("Faible"), MODERATE("Modérée"), HIGH("Élevée") }

data class Exercise(
    val id: String,
    val name: String,
    val objective: String,
    val skills: List<Skill>,
    val category: ExerciseCategory,
    val description: String,
    val steps: List<String>,
    val durationMin: Int,
    val reps: String,
    val rest: String,
    val equipment: Set<Equipment>,
    /** 1 = accessible, 2 = intermédiaire, 3 = avancé. */
    val difficulty: Int,
    val tips: List<String>,
    val mistakes: List<String>,
    val evaluation: String,
    val intensity: Intensity,
    /** Vide = adapté à tous les postes. */
    val positions: Set<PositionGroup> = emptySet(),
) {
    val difficultyLabel: String get() = when (difficulty) { 1 -> "Accessible"; 2 -> "Intermédiaire"; else -> "Avancé" }
    fun suitsPosition(g: PositionGroup) = positions.isEmpty() || g in positions
}
