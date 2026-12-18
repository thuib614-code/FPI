package com.fpi.engine.nutrition

import com.fpi.engine.util.round1
import kotlin.math.roundToInt

enum class NutritionGoal(val label: String, val energyFactor: Double, val minorsAllowed: Boolean) {
    MAINTAIN("Maintien et performance", 1.0, true),
    MUSCLE_GAIN("Prise de masse musculaire progressive", 1.10, true),
    LEANER("Affinement progressif", 0.90, false),
}

enum class Sex(val label: String) { MALE("Homme"), FEMALE("Femme"), UNSPECIFIED("Non précisé") }

data class NutritionProfile(
    val ageYears: Int?,
    val heightCm: Int?,
    val weightKg: Double?,
    val sex: Sex = Sex.UNSPECIFIED,
    val trainingsPerWeek: Int,
    val matchesPerWeek: Int,
    /** Intensité moyenne déclarée des séances, 1 à 10. */
    val sessionIntensity: Int = 6,
    val goal: NutritionGoal = NutritionGoal.MAINTAIN,
    val diets: Set<Diet> = emptySet(),
    val dislikes: List<String> = emptyList(),
    val allergies: List<AllergyDeclaration> = emptyList(),
) {
    val isMinor get() = ageYears != null && ageYears < 18
}

data class EnergyEstimate(
    val kcalLow: Int,
    val kcalHigh: Int,
    val proteinG: IntRange,
    val carbsG: IntRange,
    val hydrationMl: Int,
    val explanation: List<String>,
)

data class MealSuggestion(val meal: Meal, val safety: SafetyResult)

data class DayMenu(val items: Map<MealType, MealSuggestion?>, val warnings: List<String>)

/**
 * Recommandations nutritionnelles indicatives. Chaque suggestion passe OBLIGATOIREMENT par [AllergenGuard].
 */
object NutritionPlanner {

    fun estimate(p: NutritionProfile): EnergyEstimate? {
        val w = p.weightKg ?: return null
        val h = p.heightCm ?: return null
        val a = p.ageYears ?: return null
        val sexTerm = when (p.sex) { Sex.MALE -> 5.0; Sex.FEMALE -> -161.0; Sex.UNSPECIFIED -> -78.0 }
        val bmr = 10 * w + 6.25 * h - 5 * a + sexTerm
        val activity = (1.4 + 0.05 * p.trainingsPerWeek + 0.03 * p.matchesPerWeek + 0.01 * (p.sessionIntensity - 5)).coerceIn(1.3, 1.95)
        val goal = if (p.isMinor && !p.goal.minorsAllowed) NutritionGoal.MAINTAIN else p.goal
        val center = bmr * activity * goal.energyFactor
        val protein = if (p.isMinor) (1.2 * w).roundToInt()..(1.5 * w).roundToInt() else (1.4 * w).roundToInt()..(1.8 * w).roundToInt()
        val carbs = (4.0 * w).roundToInt()..(if (p.trainingsPerWeek >= 4) 7.0 * w else 6.0 * w).roundToInt()
        val hydration = (35 * w + 500 * (p.trainingsPerWeek + p.matchesPerWeek) / 7.0 * 1.5).roundToInt()
        val expl = buildList {
            add("Métabolisme de base estimé (Mifflin-St Jeor${if (p.sex == Sex.UNSPECIFIED) ", sexe non précisé : moyenne des deux équations" else ""}) : ${bmr.roundToInt()} kcal.")
            add("Facteur d'activité : ${com.fpi.engine.util.fmt(activity, 2)} (séances, matchs et intensité déclarés).")
            if (goal != NutritionGoal.MAINTAIN) add("Objectif « ${goal.label} » : ${if (goal.energyFactor > 1) "+" else ""}${((goal.energyFactor - 1) * 100).roundToInt()} % — ajustement modéré, aucun régime extrême.")
            if (p.isMinor && p.goal == NutritionGoal.LEANER) add("Joueur mineur : l'objectif d'affinement n'est pas appliqué. Les besoins d'un jeune en croissance doivent être couverts.")
            if (p.isMinor) add("Estimation indicative pour un joueur en croissance : en cas de doute, demande conseil à un médecin ou un diététicien du sport.")
            add("Hydratation : ≈ 35 ml/kg/jour + compensation des séances (boire avant, pendant et après l'effort).")
        }
        val spread = if (p.isMinor) 0.10 else 0.06
        return EnergyEstimate((center * (1 - spread)).roundToInt(), (center * (1 + spread)).roundToInt(), protein, carbs, hydration, expl)
    }

    fun suggestions(p: NutritionProfile, type: MealType): List<MealSuggestion> =
        MealCatalog.ALL.filter { it.type == type }
            .filter { meal -> p.diets.all { it in meal.diets } }
            .filter { meal -> p.dislikes.none { d -> meal.ingredients.any { com.fpi.engine.util.normalizeText(it.name).contains(com.fpi.engine.util.normalizeText(d)) } } }
            .map { MealSuggestion(it, AllergenGuard.check(it.ingredients, p.allergies)) }
            .filter { it.safety.recommendable }
            .sortedBy { if (it.safety.status == SafetyStatus.CAUTION) 1 else 0 }

    /** Menu du jour déterministe : rotation selon [dayIndex]. Les repas exclus ne sont jamais proposés. */
    fun dayMenu(p: NutritionProfile, dayIndex: Int, trainingDay: Boolean, matchDay: Boolean): DayMenu {
        val types = buildList {
            add(MealType.BREAKFAST)
            if (matchDay) { add(MealType.PRE_MATCH); add(MealType.POST_MATCH) } else { add(MealType.LUNCH) }
            if (trainingDay && !matchDay) { add(MealType.PRE_TRAINING); add(MealType.POST_TRAINING) }
            add(MealType.DINNER)
        }
        val warnings = mutableListOf<String>()
        val items = types.associateWith { t ->
            val list = suggestions(p, t)
            if (list.isEmpty()) { warnings += "Aucun ${t.label.lowercase()} du catalogue ne respecte toutes tes contraintes : demande conseil à un professionnel."; null }
            else list[Math.floorMod(dayIndex, list.size)]
        }
        return DayMenu(items, warnings)
    }

    val HYDRATION_TIPS = listOf(
        "Bois régulièrement dans la journée, sans attendre la soif.",
        "Avant l'entraînement : environ 400 à 600 ml dans les 2 heures précédentes.",
        "Pendant l'effort : quelques gorgées toutes les 15 à 20 minutes.",
        "Après : compense progressivement les pertes ; une urine claire est un bon repère.",
        "Par forte chaleur ou effort > 1 h 15, une boisson contenant sodium et glucides peut être utile.",
    )
}
