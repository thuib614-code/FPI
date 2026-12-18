package com.fpi.engine.model

enum class MetricKind { RATIO, PER90, ABSOLUTE, SCALE10 }

/**
 * Indicateurs dérivés des statistiques saisies. Chaque indicateur est transformé en sous-note 0-100 par
 * interpolation linéaire entre un référentiel « faible » ([poor]) et « excellent » ([good]),
 * exprimés pour un joueur de niveau Confirmé face à un adversaire Équilibré.
 * Si poor > good, l'indicateur est « inversé » (moins = mieux : ballons perdus, erreurs).
 *
 * [relevance] : importance 0..3 de l'indicateur pour chaque famille de postes,
 * dans l'ordre [GK, CB, FB, DM, CM, AM, W, ST]. 0 = ignoré pour ce poste.
 */
enum class Metric(
    val label: String,
    val category: Category,
    val unit: String,
    val kind: MetricKind,
    val poor: Double,
    val good: Double,
    private val relevance: IntArray,
    val minSample: Double = 0.0,
    private val overrides: Map<PositionGroup, Pair<Double, Double>> = emptyMap(),
) {
    PASS_ACCURACY("Précision des passes", Category.TECHNIQUE, "%", MetricKind.RATIO, 60.0, 90.0,
        intArrayOf(2, 3, 2, 3, 3, 2, 2, 1), minSample = 5.0,
        overrides = mapOf(PositionGroup.GK to (50.0 to 85.0), PositionGroup.W to (55.0 to 85.0), PositionGroup.ST to (55.0 to 82.0))),
    LONG_PASSES("Passes longues réussies /90", Category.TECHNIQUE, "", MetricKind.PER90, 0.5, 6.0,
        intArrayOf(2, 2, 1, 2, 2, 1, 0, 0)),
    CROSSES("Centres réussis /90", Category.TECHNIQUE, "", MetricKind.PER90, 0.0, 3.0,
        intArrayOf(0, 0, 3, 0, 1, 1, 3, 0)),
    DRIBBLE_SUCCESS("Réussite des dribbles", Category.TECHNIQUE, "%", MetricKind.RATIO, 30.0, 70.0,
        intArrayOf(0, 1, 2, 1, 2, 3, 3, 2), minSample = 2.0),
    DUEL_SUCCESS("Duels gagnés", Category.TECHNIQUE, "%", MetricKind.RATIO, 35.0, 70.0,
        intArrayOf(0, 3, 2, 3, 2, 1, 2, 2), minSample = 3.0),
    CONTROLS("Contrôles réussis /90", Category.TECHNIQUE, "", MetricKind.PER90, 10.0, 45.0,
        intArrayOf(1, 1, 1, 2, 2, 2, 2, 1)),
    BALLS_LOST("Ballons perdus /90", Category.TECHNIQUE, "", MetricKind.PER90, 18.0, 4.0,
        intArrayOf(1, 2, 2, 3, 3, 2, 2, 1),
        overrides = mapOf(PositionGroup.W to (22.0 to 7.0), PositionGroup.AM to (20.0 to 6.0), PositionGroup.ST to (20.0 to 6.0))),

    RECOVERIES("Ballons récupérés /90", Category.DEFENSIF, "", MetricKind.PER90, 2.0, 10.0,
        intArrayOf(0, 3, 3, 3, 2, 1, 1, 1)),
    TACKLES("Tacles réussis /90", Category.DEFENSIF, "", MetricKind.PER90, 0.5, 4.0,
        intArrayOf(0, 3, 3, 3, 2, 1, 1, 0)),
    INTERCEPTIONS("Interceptions /90", Category.DEFENSIF, "", MetricKind.PER90, 0.5, 4.0,
        intArrayOf(0, 3, 2, 3, 2, 1, 0, 0)),
    CLEARANCES("Dégagements /90", Category.DEFENSIF, "", MetricKind.PER90, 1.0, 8.0,
        intArrayOf(1, 3, 2, 1, 0, 0, 0, 0)),
    AERIALS("Duels aériens gagnés /90", Category.DEFENSIF, "", MetricKind.PER90, 0.5, 5.0,
        intArrayOf(0, 3, 1, 2, 1, 0, 0, 2)),
    DEF_ERRORS("Erreurs défensives /90", Category.DEFENSIF, "", MetricKind.PER90, 2.0, 0.0,
        intArrayOf(3, 3, 3, 3, 2, 1, 1, 1)),
    SAVE_PCT("Pourcentage d'arrêts", Category.DEFENSIF, "%", MetricKind.RATIO, 50.0, 85.0,
        intArrayOf(3, 0, 0, 0, 0, 0, 0, 0), minSample = 2.0),
    SAVES("Arrêts /90", Category.DEFENSIF, "", MetricKind.PER90, 1.0, 6.0,
        intArrayOf(2, 0, 0, 0, 0, 0, 0, 0)),

    KEY_PASSES("Passes clés /90", Category.OFFENSIF, "", MetricKind.PER90, 0.0, 3.0,
        intArrayOf(0, 0, 1, 1, 2, 3, 3, 2)),
    CHANCES("Occasions créées /90", Category.OFFENSIF, "", MetricKind.PER90, 0.0, 4.0,
        intArrayOf(0, 0, 1, 1, 2, 3, 3, 2)),
    SHOT_ACCURACY("Tirs cadrés", Category.OFFENSIF, "%", MetricKind.RATIO, 25.0, 65.0,
        intArrayOf(0, 0, 0, 0, 1, 2, 2, 3), minSample = 2.0),
    GOALS("Buts /90", Category.OFFENSIF, "", MetricKind.PER90, 0.0, 0.8,
        intArrayOf(0, 1, 1, 0, 1, 2, 2, 3),
        overrides = mapOf(PositionGroup.ST to (0.0 to 1.0), PositionGroup.CB to (0.0 to 0.3), PositionGroup.FB to (0.0 to 0.3))),
    ASSISTS("Passes décisives /90", Category.OFFENSIF, "", MetricKind.PER90, 0.0, 0.6,
        intArrayOf(0, 0, 1, 1, 2, 3, 3, 2)),

    DISTANCE("Distance /90", Category.PHYSIQUE, "km", MetricKind.PER90, 6.0, 11.0,
        intArrayOf(1, 2, 3, 3, 3, 2, 2, 2),
        overrides = mapOf(PositionGroup.GK to (3.0 to 6.0), PositionGroup.CB to (5.5 to 10.0))),
    HI_DISTANCE("Haute intensité /90", Category.PHYSIQUE, "km", MetricKind.PER90, 0.3, 1.5,
        intArrayOf(0, 2, 3, 2, 3, 3, 3, 3)),
    SPRINTS("Sprints /90", Category.PHYSIQUE, "", MetricKind.PER90, 3.0, 20.0,
        intArrayOf(0, 2, 3, 2, 2, 2, 3, 3)),
    MAX_SPEED("Vitesse maximale", Category.PHYSIQUE, "km/h", MetricKind.ABSOLUTE, 22.0, 32.0,
        intArrayOf(1, 2, 3, 1, 1, 2, 3, 3)),
    ACCELERATIONS("Accélérations /90", Category.PHYSIQUE, "", MetricKind.PER90, 5.0, 30.0,
        intArrayOf(1, 2, 2, 2, 2, 2, 2, 2)),
    DECELERATIONS("Décélérations /90", Category.PHYSIQUE, "", MetricKind.PER90, 5.0, 30.0,
        intArrayOf(1, 1, 2, 2, 2, 1, 1, 1)),

    T_POSITIONING("Positionnement", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(3, 3, 3, 3, 3, 2, 2, 2)),
    T_INVOLVEMENT("Participation au jeu", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(1, 2, 2, 3, 3, 3, 2, 2)),
    T_INSTRUCTIONS("Respect des consignes", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(2, 3, 3, 3, 3, 2, 2, 2)),
    T_DECISION("Prise de décision", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(3, 3, 3, 3, 3, 3, 3, 3)),
    T_AVAILABILITY("Disponibilité", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(1, 1, 2, 3, 3, 3, 3, 2)),
    T_OFF_BALL("Déplacements sans ballon", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(0, 1, 2, 2, 3, 3, 3, 3)),
    T_SPACE("Occupation des espaces", Category.TACTIQUE, "/10", MetricKind.SCALE10, 0.0, 100.0,
        intArrayOf(2, 2, 2, 3, 3, 2, 2, 2));

    fun relevanceFor(group: PositionGroup): Int = relevance[group.ordinal]

    fun baseBenchmark(group: PositionGroup): Pair<Double, Double> = overrides[group] ?: (poor to good)

    val inverted: Boolean get() = poor > good

    /** Statistiques sources nécessaires (sert à lister les données manquantes). */
    val sources: List<StatKey>
        get() = when (this) {
            PASS_ACCURACY -> listOf(StatKey.PASSES_COMPLETED, StatKey.PASSES_ATTEMPTED)
            LONG_PASSES -> listOf(StatKey.LONG_PASSES_COMPLETED)
            CROSSES -> listOf(StatKey.CROSSES_COMPLETED)
            DRIBBLE_SUCCESS -> listOf(StatKey.DRIBBLES_COMPLETED, StatKey.DRIBBLES_ATTEMPTED)
            DUEL_SUCCESS -> listOf(StatKey.DUELS_WON, StatKey.DUELS_LOST)
            CONTROLS -> listOf(StatKey.CONTROLS_SUCCESSFUL)
            BALLS_LOST -> listOf(StatKey.BALLS_LOST)
            RECOVERIES -> listOf(StatKey.BALLS_RECOVERED)
            TACKLES -> listOf(StatKey.TACKLES_WON)
            INTERCEPTIONS -> listOf(StatKey.INTERCEPTIONS)
            CLEARANCES -> listOf(StatKey.CLEARANCES)
            AERIALS -> listOf(StatKey.AERIAL_DUELS_WON)
            DEF_ERRORS -> listOf(StatKey.DEFENSIVE_ERRORS)
            SAVE_PCT -> listOf(StatKey.SAVES, StatKey.SHOTS_FACED_ON_TARGET)
            SAVES -> listOf(StatKey.SAVES)
            KEY_PASSES -> listOf(StatKey.KEY_PASSES)
            CHANCES -> listOf(StatKey.CHANCES_CREATED)
            SHOT_ACCURACY -> listOf(StatKey.SHOTS_ON_TARGET, StatKey.SHOTS_OFF_TARGET)
            GOALS -> listOf(StatKey.GOALS)
            ASSISTS -> listOf(StatKey.ASSISTS)
            DISTANCE -> listOf(StatKey.DISTANCE_KM)
            HI_DISTANCE -> listOf(StatKey.HIGH_INTENSITY_KM)
            SPRINTS -> listOf(StatKey.SPRINTS)
            MAX_SPEED -> listOf(StatKey.MAX_SPEED_KMH)
            ACCELERATIONS -> listOf(StatKey.ACCELERATIONS)
            DECELERATIONS -> listOf(StatKey.DECELERATIONS)
            T_POSITIONING -> listOf(StatKey.POSITIONING)
            T_INVOLVEMENT -> listOf(StatKey.INVOLVEMENT)
            T_INSTRUCTIONS -> listOf(StatKey.INSTRUCTIONS)
            T_DECISION -> listOf(StatKey.DECISION_MAKING)
            T_AVAILABILITY -> listOf(StatKey.AVAILABILITY)
            T_OFF_BALL -> listOf(StatKey.OFF_BALL_MOVEMENT)
            T_SPACE -> listOf(StatKey.SPACE_OCCUPATION)
        }

    companion object {
        fun fromName(name: String): Metric? = entries.firstOrNull { it.name == name }
    }
}
