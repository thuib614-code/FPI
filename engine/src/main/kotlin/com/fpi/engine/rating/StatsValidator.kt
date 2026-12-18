package com.fpi.engine.rating

import com.fpi.engine.model.InputType
import com.fpi.engine.model.StatKey

enum class Severity { ERROR, WARNING }

data class ValidationIssue(val severity: Severity, val message: String, val keys: List<StatKey> = emptyList())

/**
 * Vérifications de cohérence des saisies. Les erreurs bloquent l'enregistrement,
 * les avertissements sont affichés mais n'empêchent pas la sauvegarde.
 */
object StatsValidator {

    fun validate(stats: Map<StatKey, Double>, minutes: Int?): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        fun v(k: StatKey) = stats[k]
        fun err(msg: String, vararg k: StatKey) = issues.add(ValidationIssue(Severity.ERROR, msg, k.toList()))
        fun warn(msg: String, vararg k: StatKey) = issues.add(ValidationIssue(Severity.WARNING, msg, k.toList()))

        if (minutes == null) warn("Durée de jeu non renseignée : les statistiques seront ramenées à 90 minutes.")
        else if (minutes <= 0) err("La durée de jeu doit être supérieure à 0 minute.")
        else if (minutes > 130) err("La durée de jeu ne peut pas dépasser 130 minutes (prolongations comprises).")

        for ((k, value) in stats) {
            if (value < 0) err("${k.label} ne peut pas être négatif.", k)
            if (value > k.max) err("${k.label} : valeur maximale autorisée ${k.max.toInt()}${k.unit.let { if (it.isBlank()) "" else " $it" }}.", k)
            if (k.input == InputType.COUNT && value != Math.rint(value)) err("${k.label} doit être un nombre entier.", k)
        }

        fun notAbove(small: StatKey, big: StatKey, msg: String) {
            val s = v(small); val b = v(big)
            if (s != null && b != null && s > b) err(msg, small, big)
        }
        notAbove(StatKey.PASSES_COMPLETED, StatKey.PASSES_ATTEMPTED, "Les passes réussies ne peuvent pas dépasser les passes tentées.")
        notAbove(StatKey.DRIBBLES_COMPLETED, StatKey.DRIBBLES_ATTEMPTED, "Les dribbles réussis ne peuvent pas dépasser les dribbles tentés.")
        notAbove(StatKey.LONG_PASSES_COMPLETED, StatKey.PASSES_COMPLETED, "Les passes longues réussies ne peuvent pas dépasser le total des passes réussies.")
        notAbove(StatKey.KEY_PASSES, StatKey.PASSES_ATTEMPTED, "Les passes clés ne peuvent pas dépasser les passes tentées.")
        notAbove(StatKey.HIGH_INTENSITY_KM, StatKey.DISTANCE_KM, "La distance à haute intensité ne peut pas dépasser la distance totale.")
        notAbove(StatKey.SAVES, StatKey.SHOTS_FACED_ON_TARGET, "Les arrêts ne peuvent pas dépasser les tirs cadrés subis.")

        val goals = v(StatKey.GOALS); val onT = v(StatKey.SHOTS_ON_TARGET)
        if (goals != null && onT != null && goals > onT)
            warn("Plus de buts que de tirs cadrés : vérifie la saisie (un but compte normalement comme tir cadré).", StatKey.GOALS, StatKey.SHOTS_ON_TARGET)
        val assists = v(StatKey.ASSISTS); val kp = v(StatKey.KEY_PASSES)
        if (assists != null && kp != null && assists > kp)
            warn("Plus de passes décisives que de passes clés : une passe décisive est généralement aussi une passe clé.", StatKey.ASSISTS, StatKey.KEY_PASSES)

        val speed = v(StatKey.MAX_SPEED_KMH)
        if (speed != null && speed > 36) warn("Vitesse maximale de ${com.fpi.engine.util.fmt(speed)} km/h : valeur exceptionnelle, vérifie la saisie.", StatKey.MAX_SPEED_KMH)

        val dist = v(StatKey.DISTANCE_KM)
        if (dist != null && minutes != null && minutes > 0) {
            val perMin = dist / minutes
            if (perMin > 0.2) err("Distance incohérente avec la durée de jeu (${"%.1f".format(dist)} km en $minutes min).", StatKey.DISTANCE_KM)
            else if (perMin > 0.15) warn("Distance très élevée pour la durée de jeu : vérifie la saisie.", StatKey.DISTANCE_KM)
        }
        return issues
    }

    fun hasBlockingErrors(issues: List<ValidationIssue>) = issues.any { it.severity == Severity.ERROR }
}
