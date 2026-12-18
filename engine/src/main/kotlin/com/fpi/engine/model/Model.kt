package com.fpi.engine.model

import java.time.LocalDate

/** Postes disponibles. [group] sert à choisir les référentiels et pondérations. */
enum class Position(val label: String, val short: String, val group: PositionGroup) {
    GOALKEEPER("Gardien", "GB", PositionGroup.GK),
    CENTER_BACK("Défenseur central", "DC", PositionGroup.CB),
    RIGHT_BACK("Latéral droit", "LD", PositionGroup.FB),
    LEFT_BACK("Latéral gauche", "LG", PositionGroup.FB),
    DEFENSIVE_MID("Milieu défensif", "MDC", PositionGroup.DM),
    CENTRAL_MID("Milieu central", "MC", PositionGroup.CM),
    ATTACKING_MID("Milieu offensif", "MOC", PositionGroup.AM),
    RIGHT_WINGER("Ailier droit", "AD", PositionGroup.W),
    LEFT_WINGER("Ailier gauche", "AG", PositionGroup.W),
    STRIKER("Avant-centre", "BU", PositionGroup.ST);
}

/** Familles de postes : l'ordre est utilisé par les tableaux de pertinence [GK, CB, FB, DM, CM, AM, W, ST]. */
enum class PositionGroup { GK, CB, FB, DM, CM, AM, W, ST }

/** Niveau de pratique. [factor] module les référentiels de volume (documenté dans METHODOLOGIE.md). */
enum class Level(val label: String, val factor: Double) {
    BEGINNER("Débutant", 0.60),
    AMATEUR("Amateur", 0.80),
    CONFIRMED("Confirmé", 1.00),
    SEMI_PRO("Semi-professionnel", 1.15),
    PRO("Professionnel", 1.30);
}

enum class Foot(val label: String) { RIGHT("Droit"), LEFT("Gauche"), BOTH("Les deux") }

/** Difficulté déclarée du match simulé : un adversaire plus fort abaisse légèrement les référentiels. */
enum class MatchDifficulty(val label: String, val factor: Double) {
    EASY("Facile", 1.05),
    BALANCED("Équilibré", 1.00),
    HARD("Difficile", 0.93),
    VERY_HARD("Très difficile", 0.87);
}

enum class Category(val label: String) {
    TECHNIQUE("Technique"),
    PHYSIQUE("Physique"),
    TACTIQUE("Tactique"),
    DEFENSIF("Défensif"),
    OFFENSIF("Offensif"),
    REGULARITE("Régularité");

    companion object {
        /** Catégories qui composent la note d'un match (la régularité dépend de l'historique). */
        val MATCH = listOf(TECHNIQUE, PHYSIQUE, TACTIQUE, DEFENSIF, OFFENSIF)
    }
}

enum class StatGroup(val label: String) {
    TECHNIQUE("Statistiques techniques"),
    PHYSIQUE("Statistiques physiques simulées"),
    DEFENSIF("Statistiques défensives"),
    TACTIQUE("Statistiques tactiques (0 à 10)"),
    GARDIEN("Statistiques gardien");
}

enum class InputType { COUNT, DECIMAL, SCALE10 }

/**
 * Toutes les statistiques saisissables. Une statistique absente de la map n'a PAS été renseignée :
 * elle n'est jamais remplacée par une valeur inventée.
 */
enum class StatKey(
    val label: String,
    val unit: String,
    val group: StatGroup,
    val input: InputType,
    val max: Double,
) {
    PASSES_COMPLETED("Passes réussies", "", StatGroup.TECHNIQUE, InputType.COUNT, 200.0),
    PASSES_ATTEMPTED("Passes tentées", "", StatGroup.TECHNIQUE, InputType.COUNT, 220.0),
    KEY_PASSES("Passes clés", "", StatGroup.TECHNIQUE, InputType.COUNT, 30.0),
    LONG_PASSES_COMPLETED("Passes longues réussies", "", StatGroup.TECHNIQUE, InputType.COUNT, 60.0),
    CROSSES_COMPLETED("Centres réussis", "", StatGroup.TECHNIQUE, InputType.COUNT, 30.0),
    DRIBBLES_COMPLETED("Dribbles réussis", "", StatGroup.TECHNIQUE, InputType.COUNT, 40.0),
    DRIBBLES_ATTEMPTED("Dribbles tentés", "", StatGroup.TECHNIQUE, InputType.COUNT, 50.0),
    DUELS_WON("Duels gagnés", "", StatGroup.TECHNIQUE, InputType.COUNT, 60.0),
    DUELS_LOST("Duels perdus", "", StatGroup.TECHNIQUE, InputType.COUNT, 60.0),
    CONTROLS_SUCCESSFUL("Contrôles réussis", "", StatGroup.TECHNIQUE, InputType.COUNT, 150.0),
    BALLS_LOST("Ballons perdus", "", StatGroup.TECHNIQUE, InputType.COUNT, 60.0),
    BALLS_RECOVERED("Ballons récupérés", "", StatGroup.DEFENSIF, InputType.COUNT, 40.0),
    SHOTS_ON_TARGET("Tirs cadrés", "", StatGroup.TECHNIQUE, InputType.COUNT, 20.0),
    SHOTS_OFF_TARGET("Tirs non cadrés", "", StatGroup.TECHNIQUE, InputType.COUNT, 20.0),
    GOALS("Buts", "", StatGroup.TECHNIQUE, InputType.COUNT, 10.0),
    ASSISTS("Passes décisives", "", StatGroup.TECHNIQUE, InputType.COUNT, 10.0),
    CHANCES_CREATED("Occasions créées", "", StatGroup.TECHNIQUE, InputType.COUNT, 20.0),

    DISTANCE_KM("Distance totale", "km", StatGroup.PHYSIQUE, InputType.DECIMAL, 16.0),
    HIGH_INTENSITY_KM("Distance haute intensité", "km", StatGroup.PHYSIQUE, InputType.DECIMAL, 4.0),
    SPRINTS("Nombre de sprints", "", StatGroup.PHYSIQUE, InputType.COUNT, 80.0),
    MAX_SPEED_KMH("Vitesse maximale", "km/h", StatGroup.PHYSIQUE, InputType.DECIMAL, 40.0),
    ACCELERATIONS("Accélérations", "", StatGroup.PHYSIQUE, InputType.COUNT, 120.0),
    DECELERATIONS("Décélérations", "", StatGroup.PHYSIQUE, InputType.COUNT, 120.0),
    FATIGUE("Fatigue ressentie", "/10", StatGroup.PHYSIQUE, InputType.SCALE10, 10.0),

    TACKLES_WON("Tacles réussis", "", StatGroup.DEFENSIF, InputType.COUNT, 20.0),
    INTERCEPTIONS("Interceptions", "", StatGroup.DEFENSIF, InputType.COUNT, 20.0),
    CLEARANCES("Dégagements", "", StatGroup.DEFENSIF, InputType.COUNT, 30.0),
    AERIAL_DUELS_WON("Duels aériens gagnés", "", StatGroup.DEFENSIF, InputType.COUNT, 25.0),
    DEFENSIVE_ERRORS("Erreurs défensives", "", StatGroup.DEFENSIF, InputType.COUNT, 10.0),

    SAVES("Arrêts", "", StatGroup.GARDIEN, InputType.COUNT, 20.0),
    SHOTS_FACED_ON_TARGET("Tirs cadrés subis", "", StatGroup.GARDIEN, InputType.COUNT, 25.0),

    POSITIONING("Qualité du positionnement", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    INVOLVEMENT("Participation au jeu", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    INSTRUCTIONS("Respect des consignes", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    DECISION_MAKING("Prise de décision", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    AVAILABILITY("Disponibilité à la réception", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    OFF_BALL_MOVEMENT("Déplacements sans ballon", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0),
    SPACE_OCCUPATION("Occupation des espaces", "/10", StatGroup.TACTIQUE, InputType.SCALE10, 10.0);

    companion object {
        fun byGroup(group: StatGroup) = entries.filter { it.group == group }
        fun fromName(name: String): StatKey? = entries.firstOrNull { it.name == name }
    }
}

/** Objectif personnel structuré : une métrique et une valeur cible. */
data class Goal(
    val id: Long,
    val metric: Metric,
    val target: Double,
    val createdOn: LocalDate,
    val deadline: LocalDate? = null,
)

/** Contexte joueur transmis au moteur : uniquement ce qui sert aux calculs. */
data class PlayerContext(
    val position: Position,
    val secondaryPosition: Position? = null,
    val level: Level = Level.AMATEUR,
    val ageYears: Int? = null,
    val heightCm: Int? = null,
    val weightKg: Double? = null,
    val trainingsPerWeek: Int = 2,
    val matchesPerWeek: Int = 1,
    val goals: List<Goal> = emptyList(),
) {
    val isMinor: Boolean get() = ageYears != null && ageYears < 18
}

/** Un match simulé tel que saisi. [stats] ne contient que les valeurs réellement renseignées. */
data class MatchInput(
    val id: Long,
    val date: LocalDate,
    val position: Position,
    val minutes: Int?,
    val difficulty: MatchDifficulty = MatchDifficulty.BALANCED,
    val stats: Map<StatKey, Double>,
)
