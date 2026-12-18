package com.fpi.engine.readiness

import com.fpi.engine.util.clamp
import com.fpi.engine.util.round1
import java.time.LocalDate

/**
 * Déclaration quotidienne. Toutes les valeurs sont facultatives (null = non renseignée).
 * Échelles : sommeil en heures ; qualité 1-5 ; fatigue, douleurs, charge, intensité 0/1-10 (10 = maximal) ;
 * motivation et récupération 1-10 (10 = excellent) ; matchs = nombre sur 72 h (passés ou prévus).
 */
data class ReadinessInput(
    val date: LocalDate,
    val sleepHours: Double? = null,
    val sleepQuality: Int? = null,
    val fatigue: Int? = null,
    val soreness: Int? = null,
    val motivation: Int? = null,
    val recovery: Int? = null,
    val recentLoad: Int? = null,
    val recentIntensity: Int? = null,
    val matches72h: Int? = null,
    val unusualFatigue: Boolean? = null,
)

enum class ReadinessLevel(val label: String, val advice: String) {
    HIGH("Disponibilité élevée", "Tes indicateurs de récupération sont favorables. Tu peux envisager une séance adaptée à ton programme."),
    MODERATE("Disponibilité modérée", "Récupération correcte mais incomplète : privilégie une séance d'intensité modérée et soigne l'échauffement."),
    RECOVERY("Récupération à privilégier", "Tes indicateurs suggèrent une récupération incomplète. Privilégie une séance légère ou une récupération active plutôt qu'un entraînement physique intense."),
    ALERT("Signaux de fatigue importants", "Plusieurs signaux de fatigue sont présents : repos ou récupération douce aujourd'hui. Si une douleur importante persiste, consulte un professionnel de santé.");

    companion object {
        fun of(score: Double) = when {
            score >= 75 -> HIGH
            score >= 55 -> MODERATE
            score >= 40 -> RECOVERY
            else -> ALERT
        }
    }
}

data class ReadinessResult(
    val date: LocalDate,
    val score: Double?,
    val level: ReadinessLevel?,
    val components: Map<String, Double>,
    /** Part (0..100) du poids des réponses renseignées. */
    val reliability: Double,
    val baseline14d: Double?,
    val deviationFromBaseline: Double?,
    val medicalAdvice: Boolean,
    val flags: List<String>,
    val recommendations: List<String>,
)

/**
 * FPI PHYSICAL READINESS — voir docs/METHODOLOGIE.md §4. Indicateur informatif, jamais un diagnostic.
 */
object ReadinessEngine {
    val WEIGHTS = linkedMapOf(
        "Durée du sommeil" to 0.15, "Qualité du sommeil" to 0.15, "Fatigue" to 0.20, "Douleurs musculaires" to 0.15,
        "Motivation" to 0.05, "Récupération ressentie" to 0.15, "Charge récente" to 0.10, "Intensité récente" to 0.05,
    )

    /** Besoin de sommeil cible : 9 h pour un mineur, 8 h pour un adulte. */
    fun sleepTarget(age: Int?) = if (age != null && age < 18) 9.0 else 8.0

    fun compute(input: ReadinessInput, ageYears: Int?, history: List<ReadinessInput> = emptyList()): ReadinessResult {
        val comps = linkedMapOf<String, Double>()
        val target = sleepTarget(ageYears)
        input.sleepHours?.let { comps["Durée du sommeil"] = clamp((it - 4.0) / (target - 4.0), 0.0, 1.0) * 100 }
        input.sleepQuality?.let { comps["Qualité du sommeil"] = (clamp(it.toDouble(), 1.0, 5.0) - 1) / 4 * 100 }
        input.fatigue?.let { comps["Fatigue"] = (10 - clamp(it.toDouble(), 1.0, 10.0)) / 9 * 100 }
        input.soreness?.let { comps["Douleurs musculaires"] = (10 - clamp(it.toDouble(), 0.0, 10.0)) / 10 * 100 }
        input.motivation?.let { comps["Motivation"] = (clamp(it.toDouble(), 1.0, 10.0) - 1) / 9 * 100 }
        input.recovery?.let { comps["Récupération ressentie"] = (clamp(it.toDouble(), 1.0, 10.0) - 1) / 9 * 100 }
        input.recentLoad?.let { comps["Charge récente"] = (10 - clamp(it.toDouble(), 1.0, 10.0)) / 9 * 100 }
        input.recentIntensity?.let { comps["Intensité récente"] = (10 - clamp(it.toDouble(), 1.0, 10.0)) / 9 * 100 }

        val availW = comps.keys.sumOf { WEIGHTS.getValue(it) }
        val reliability = round1(availW / WEIGHTS.values.sum() * 100)
        val flags = mutableListOf<String>()
        var medical = false

        var score: Double? = if (availW >= 0.30) comps.entries.sumOf { it.value * WEIGHTS.getValue(it.key) } / availW else null
        if (score != null) {
            val m = input.matches72h ?: 0
            if (m >= 2) { score -= 10; flags += "$m matchs sur 72 h : charge de compétition élevée (−10)." }
            else if (m == 1) { score -= 4; flags += "1 match sur 72 h (−4)." }
            if (input.unusualFatigue == true) {
                score = minOf(score, 49.0); flags += "Fatigue inhabituelle déclarée : indice plafonné à 49."
            }
            val pain = input.soreness ?: 0
            if (pain >= 7) {
                score = minOf(score, 39.0); medical = true
                flags += "Douleur importante déclarée ($pain/10) : indice plafonné à 39."
            }
            score = round1(clamp(score, 0.0, 100.0))
        }
        // Douleur persistante : au moins 3 déclarations ≥ 5 sur les 5 derniers jours.
        val recentPain = (history.filter { it.date.isBefore(input.date) && !it.date.isBefore(input.date.minusDays(5)) } + input)
            .count { (it.soreness ?: 0) >= 5 }
        if (recentPain >= 3) { medical = true; flags += "Douleurs ≥ 5/10 déclarées sur plusieurs jours consécutifs." }

        val past = history.filter { it.date.isBefore(input.date) && !it.date.isBefore(input.date.minusDays(14)) }
            .mapNotNull { compute(it, ageYears, emptyList()).score }
        val baseline = if (past.size >= 3) round1(past.average()) else null
        val deviation = if (baseline != null && score != null) round1(score - baseline) else null
        if (deviation != null && deviation <= -15) flags += "Score inférieur de ${-deviation.toInt()} points à ta moyenne des 14 derniers jours."

        val level = score?.let { ReadinessLevel.of(it) }
        val recos = buildList {
            if (medical) add("Douleur importante ou persistante : demande l'avis d'un médecin ou d'un kinésithérapeute avant toute reprise intensive. Ne t'entraîne pas malgré la douleur.")
            level?.let { add(it.advice) }
            if ((input.sleepHours ?: target) < target - 1) add("Sommeil inférieur à ton besoin estimé (${target.toInt()} h) : vise un coucher plus tôt et une routine sans écran 30 min avant.")
            if ((input.sleepQuality ?: 5) <= 2) add("Qualité de sommeil faible : chambre fraîche, sombre, horaires réguliers.")
            if ((input.soreness ?: 0) in 4..6) add("Courbatures modérées : mobilité douce, hydratation et étirements légers.")
            if ((input.motivation ?: 10) <= 3) add("Motivation basse : une séance courte et ludique (jeu réduit, technique libre) peut aider.")
            if (score == null) add("Renseigne au moins le sommeil et la fatigue pour obtenir un indice.")
        }
        return ReadinessResult(
            input.date, score, level, comps.mapValues { round1(it.value) }, reliability,
            baseline, deviation, medical, flags, recos,
        )
    }
}
