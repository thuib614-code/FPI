package com.fpi.engine.nutrition

import com.fpi.engine.util.normalizeText

enum class Allergen(val label: String) {
    PEANUTS("Arachides"), TREE_NUTS("Fruits à coque"), MILK("Lait et protéines de lait"), LACTOSE("Lactose"),
    EGGS("Œufs"), GLUTEN("Gluten"), WHEAT("Blé"), SOY("Soja"), FISH("Poissons"), CRUSTACEANS("Crustacés"),
    MOLLUSCS("Mollusques"), SESAME("Sésame"), MUSTARD("Moutarde"), CELERY("Céleri"), LUPIN("Lupin"), SULPHITES("Sulfites");
}

enum class ReactionType(val label: String) { ALLERGY("Allergie"), INTOLERANCE("Intolérance") }

enum class AllergySeverity(val label: String) { MILD("Légère"), MODERATE("Modérée"), SEVERE("Sévère") }

/** Déclaration manuelle du joueur. [allergen] null => allergène personnalisé décrit par [customName]. */
data class AllergyDeclaration(
    val allergen: Allergen?,
    val customName: String?,
    val type: ReactionType,
    val severity: AllergySeverity,
    val comment: String? = null,
) {
    val displayName: String get() = allergen?.label ?: customName.orEmpty()
}

data class Ingredient(
    val name: String,
    val quantity: String,
    val contains: Set<Allergen> = emptySet(),
    /** Risque de traces / contamination croisée fréquemment signalé pour ce type de produit. */
    val mayContain: Set<Allergen> = emptySet(),
    /** Composition variable selon la marque ou la recette : nécessite une vérification d'étiquette. */
    val compositionVaries: Boolean = false,
)

enum class SafetyStatus(val label: String) {
    EXCLUDED("Exclu"),
    CAUTION("Prudence"),
    NO_DECLARED_ALLERGEN_DETECTED("Aucun allergène déclaré détecté"),
    NO_DECLARATION("Aucune allergie déclarée"),
}

data class SafetyResult(val status: SafetyStatus, val reasons: List<String>) {
    val recommendable: Boolean get() = status != SafetyStatus.EXCLUDED
}

/**
 * Logique de sécurité allergènes, indépendante de toute suggestion d'IA.
 * Règles (docs/METHODOLOGIE.md §6) :
 *  1. Un ingrédient contenant un allergène déclaré exclut le repas (allergie OU intolérance).
 *  2. Les traces possibles excluent le repas si l'allergie est sévère, sinon avertissement.
 *  3. Un ingrédient à composition variable déclenche un avertissement dès qu'une allergie est déclarée.
 *  4. Allergènes personnalisés : recherche par nom dans les ingrédients (exclusion) + avertissement de méthode.
 *  5. Jamais de garantie « sans allergène » : le meilleur statut est « aucun allergène déclaré détecté ».
 */
object AllergenGuard {
    const val LABEL_DISCLAIMER = "Vérifie toujours la liste d'ingrédients et les mentions « peut contenir » des produits que tu achètes."

    fun check(ingredients: List<Ingredient>, declarations: List<AllergyDeclaration>): SafetyResult {
        if (declarations.isEmpty()) return SafetyResult(SafetyStatus.NO_DECLARATION, listOf(LABEL_DISCLAIMER))
        val excluded = mutableListOf<String>()
        val caution = mutableListOf<String>()
        for (d in declarations) {
            val a = d.allergen
            if (a != null) {
                val hits = ingredients.filter { a in it.contains || (a == Allergen.GLUTEN && Allergen.WHEAT in it.contains) }
                if (hits.isNotEmpty()) excluded += "Contient ${a.label.lowercase()} (${hits.joinToString { it.name }}) — ${d.type.label.lowercase()} déclarée."
                val traces = ingredients.filter { a in it.mayContain && it !in hits }
                if (traces.isNotEmpty()) {
                    val msg = "Risque de traces de ${a.label.lowercase()} (${traces.joinToString { it.name }})"
                    if (d.severity == AllergySeverity.SEVERE && d.type == ReactionType.ALLERGY) excluded += "$msg — exclu car allergie sévère."
                    else caution += "$msg : contamination croisée possible."
                }
            } else {
                val key = normalizeText(d.customName.orEmpty())
                if (key.length >= 3) {
                    val hits = ingredients.filter { normalizeText(it.name).contains(key) }
                    if (hits.isNotEmpty()) excluded += "Contient « ${d.customName} » (${hits.joinToString { it.name }})."
                    else caution += "« ${d.customName} » : allergène personnalisé détecté uniquement par le nom des ingrédients, la présence cachée n'est pas vérifiable."
                }
            }
        }
        val variable = ingredients.filter { it.compositionVaries }
        if (variable.isNotEmpty()) caution += "Composition variable selon le produit (${variable.joinToString { it.name }}) : vérifie l'étiquette."
        if (declarations.any { it.severity == AllergySeverity.SEVERE }) caution += "Allergie sévère déclarée : en cas de doute, ne consomme pas le produit et suis le protocole établi avec ton médecin."
        return when {
            excluded.isNotEmpty() -> SafetyResult(SafetyStatus.EXCLUDED, excluded + caution)
            caution.isNotEmpty() -> SafetyResult(SafetyStatus.CAUTION, caution + LABEL_DISCLAIMER)
            else -> SafetyResult(SafetyStatus.NO_DECLARED_ALLERGEN_DETECTED,
                listOf("Aucun de tes allergènes déclarés n'a été détecté dans les ingrédients listés.", LABEL_DISCLAIMER))
        }
    }
}
