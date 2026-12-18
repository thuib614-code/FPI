package com.fpi.engine.nutrition

import com.fpi.engine.nutrition.Allergen.*

enum class MealType(val label: String) {
    BREAKFAST("Petit-déjeuner"), LUNCH("Déjeuner"), DINNER("Dîner"),
    PRE_TRAINING("Collation avant entraînement"), POST_TRAINING("Collation après entraînement"),
    PRE_MATCH("Repas avant match"), POST_MATCH("Repas après match");
}

enum class Diet(val label: String) { VEGETARIAN("Végétarien"), VEGAN("Végétalien"), NO_PORK("Sans porc"), NO_FISH("Sans poisson") }

data class Meal(
    val id: String,
    val name: String,
    val type: MealType,
    val ingredients: List<Ingredient>,
    val preparation: List<String>,
    /** Valeurs nutritionnelles ESTIMÉES pour une portion adulte. */
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val sportInterest: String,
    val diets: Set<Diet>,
)

/** Ingrédients de base, avec allergènes déclarés et risques de traces usuels. */
private object I {
    fun oats(q: String) = Ingredient("Flocons d'avoine", q, setOf(GLUTEN), mayContain = setOf(WHEAT))
    fun milk(q: String) = Ingredient("Lait demi-écrémé", q, setOf(MILK, LACTOSE))
    fun yogurt(q: String) = Ingredient("Yaourt nature", q, setOf(MILK, LACTOSE))
    fun skyr(q: String) = Ingredient("Fromage blanc / skyr", q, setOf(MILK, LACTOSE))
    fun banana(q: String) = Ingredient("Banane", q)
    fun berries(q: String) = Ingredient("Fruits rouges", q)
    fun honey(q: String) = Ingredient("Miel", q)
    fun eggs(q: String) = Ingredient("Œufs", q, setOf(EGGS))
    fun bread(q: String) = Ingredient("Pain complet", q, setOf(WHEAT, GLUTEN), mayContain = setOf(SESAME, SOY), compositionVaries = true)
    fun pasta(q: String) = Ingredient("Pâtes complètes", q, setOf(WHEAT, GLUTEN), mayContain = setOf(EGGS))
    fun rice(q: String) = Ingredient("Riz basmati", q)
    fun quinoa(q: String) = Ingredient("Quinoa", q)
    fun sweetPotato(q: String) = Ingredient("Patate douce", q)
    fun potato(q: String) = Ingredient("Pommes de terre", q)
    fun chicken(q: String) = Ingredient("Blanc de poulet", q)
    fun turkey(q: String) = Ingredient("Escalope de dinde", q)
    fun beef(q: String) = Ingredient("Bœuf haché 5 %", q)
    fun salmon(q: String) = Ingredient("Saumon", q, setOf(FISH))
    fun tuna(q: String) = Ingredient("Thon au naturel", q, setOf(FISH))
    fun shrimp(q: String) = Ingredient("Crevettes", q, setOf(CRUSTACEANS))
    fun lentils(q: String) = Ingredient("Lentilles", q)
    fun chickpeas(q: String) = Ingredient("Pois chiches", q)
    fun tofu(q: String) = Ingredient("Tofu", q, setOf(SOY))
    fun veg(name: String, q: String) = Ingredient(name, q)
    fun oliveOil(q: String) = Ingredient("Huile d'olive", q)
    fun peanutButter(q: String) = Ingredient("Beurre de cacahuète", q, setOf(PEANUTS), mayContain = setOf(TREE_NUTS))
    fun almonds(q: String) = Ingredient("Amandes", q, setOf(TREE_NUTS), mayContain = setOf(PEANUTS))
    fun cheese(q: String) = Ingredient("Fromage râpé", q, setOf(MILK, LACTOSE))
    fun mustard(q: String) = Ingredient("Moutarde", q, setOf(MUSTARD, SULPHITES))
    fun soySauce(q: String) = Ingredient("Sauce soja", q, setOf(SOY, WHEAT, GLUTEN), compositionVaries = true)
    fun hummus(q: String) = Ingredient("Houmous", q, setOf(SESAME), compositionVaries = true)
    fun tomatoSauce(q: String) = Ingredient("Sauce tomate", q, mayContain = setOf(CELERY), compositionVaries = true)
    fun stock(q: String) = Ingredient("Bouillon de légumes", q, setOf(CELERY), compositionVaries = true)
    fun driedFruit(q: String) = Ingredient("Fruits secs (abricots)", q, setOf(SULPHITES), mayContain = setOf(TREE_NUTS, PEANUTS))
    fun cerealBar(q: String) = Ingredient("Barre de céréales", q, setOf(GLUTEN, WHEAT), mayContain = setOf(PEANUTS, TREE_NUTS, MILK, SOY, SESAME), compositionVaries = true)
    fun ricecakes(q: String) = Ingredient("Galettes de riz", q, mayContain = setOf(SESAME))
    fun plantMilk(q: String) = Ingredient("Boisson à l'avoine", q, setOf(GLUTEN), compositionVaries = true)
    fun soyYogurt(q: String) = Ingredient("Dessert au soja nature", q, setOf(SOY))
    fun seeds(q: String) = Ingredient("Graines de courge", q)
    fun lupinFlour(q: String) = Ingredient("Farine de lupin", q, setOf(LUPIN))
}

object MealCatalog {
    private val V = Diet.VEGETARIAN; private val VG = Diet.VEGAN; private val NP = Diet.NO_PORK; private val NF = Diet.NO_FISH

    val ALL: List<Meal> = listOf(
        Meal("bf_porridge", "Porridge banane et fruits rouges", MealType.BREAKFAST,
            listOf(I.oats("60 g"), I.milk("250 ml"), I.banana("1"), I.berries("80 g"), I.honey("1 c. à café")),
            listOf("Chauffer le lait avec les flocons 4-5 min en remuant", "Ajouter la banane en rondelles et les fruits rouges", "Sucrer légèrement au miel"),
            480, 17, 82, 9, "Glucides complexes à libération progressive : énergie stable pour la matinée et l'entraînement.", setOf(V, NP, NF)),
        Meal("bf_eggs_toast", "Œufs brouillés et pain complet", MealType.BREAKFAST,
            listOf(I.eggs("3"), I.bread("2 tranches"), I.veg("Tomates cerises", "100 g"), I.veg("Orange", "1")),
            listOf("Battre les œufs et les cuire doucement à la poêle", "Toaster le pain", "Servir avec tomates et une orange pressée ou entière"),
            520, 28, 52, 20, "Protéines de haute qualité pour la récupération musculaire + vitamine C.", setOf(V, NP, NF)),
        Meal("bf_skyr_bowl", "Bol skyr, flocons et fruits", MealType.BREAKFAST,
            listOf(I.skyr("200 g"), I.oats("40 g"), I.berries("100 g"), I.seeds("15 g")),
            listOf("Verser le skyr dans un bol", "Ajouter flocons, fruits et graines"),
            430, 30, 52, 10, "Riche en protéines et en fibres, rassasiant sans lourdeur.", setOf(V, NP, NF)),
        Meal("bf_vegan_bowl", "Bol végétal soja, avoine et fruits", MealType.BREAKFAST,
            listOf(I.soyYogurt("200 g"), I.oats("50 g"), I.banana("1"), I.seeds("15 g")),
            listOf("Mélanger le dessert au soja et les flocons", "Ajouter banane et graines"),
            450, 18, 68, 12, "Alternative végétale équilibrée, protéines de soja.", setOf(V, VG, NP, NF)),
        Meal("bf_rice_pudding", "Riz au lait végétal sans gluten ajouté", MealType.BREAKFAST,
            listOf(I.rice("70 g (cru)"), I.veg("Boisson de riz", "300 ml"), I.berries("100 g"), I.honey("1 c. à café")),
            listOf("Cuire le riz dans la boisson de riz 25 min à feu doux", "Servir tiède avec les fruits"),
            430, 8, 90, 5, "Option sans lait, sans œuf et sans blé dans la recette (vérifier les étiquettes).", setOf(V, NP, NF)),

        Meal("lu_chicken_rice", "Poulet, riz basmati et légumes", MealType.LUNCH,
            listOf(I.chicken("150 g"), I.rice("90 g (cru)"), I.veg("Courgettes", "150 g"), I.veg("Carottes", "100 g"), I.oliveOil("1 c. à soupe")),
            listOf("Cuire le riz", "Saisir le poulet en lamelles", "Faire sauter les légumes à l'huile d'olive", "Assembler"),
            680, 45, 85, 15, "Assiette de référence du footballeur : protéines maigres + glucides + légumes.", setOf(NP, NF)),
        Meal("lu_salmon_quinoa", "Saumon, quinoa et brocolis", MealType.LUNCH,
            listOf(I.salmon("140 g"), I.quinoa("80 g (cru)"), I.veg("Brocolis", "150 g"), I.veg("Citron", "½")),
            listOf("Cuire le quinoa 12 min", "Cuire le saumon au four 15 min à 180 °C", "Brocolis vapeur", "Arroser de citron"),
            690, 42, 62, 28, "Oméga-3 (récupération, anti-inflammatoire) et protéines complètes.", setOf(NP)),
        Meal("lu_lentil_bowl", "Bowl lentilles, patate douce et légumes", MealType.LUNCH,
            listOf(I.lentils("80 g (cru)"), I.sweetPotato("200 g"), I.veg("Épinards", "80 g"), I.oliveOil("1 c. à soupe"), I.seeds("15 g")),
            listOf("Cuire les lentilles 20 min", "Rôtir la patate douce en cubes 25 min", "Assembler avec épinards et graines"),
            640, 28, 90, 18, "Fer et protéines végétales, glucides complexes.", setOf(V, VG, NP, NF)),
        Meal("lu_beef_pasta", "Pâtes complètes bolognaise maison", MealType.LUNCH,
            listOf(I.pasta("100 g (cru)"), I.beef("120 g"), I.tomatoSauce("150 g"), I.veg("Oignon", "½"), I.cheese("15 g")),
            listOf("Cuire les pâtes", "Faire revenir oignon et bœuf", "Ajouter la sauce tomate 10 min", "Servir avec un peu de fromage"),
            760, 45, 95, 20, "Fer héminique et glucides : idéal les jours de charge.", setOf(NP, NF)),
        Meal("lu_tofu_wok", "Wok de tofu, riz et légumes", MealType.LUNCH,
            listOf(I.tofu("150 g"), I.rice("80 g (cru)"), I.veg("Poivrons", "150 g"), I.soySauce("1 c. à soupe"), I.oliveOil("1 c. à soupe")),
            listOf("Cuire le riz", "Dorer le tofu en cubes", "Sauter les légumes", "Assaisonner à la sauce soja"),
            640, 28, 80, 20, "Repas végétalien riche en protéines.", setOf(V, VG, NP, NF)),

        Meal("di_turkey_potatoes", "Dinde, pommes de terre et haricots verts", MealType.DINNER,
            listOf(I.turkey("130 g"), I.potato("250 g"), I.veg("Haricots verts", "150 g"), I.oliveOil("1 c. à soupe")),
            listOf("Cuire les pommes de terre vapeur", "Poêler la dinde", "Haricots vapeur, filet d'huile d'olive"),
            560, 40, 55, 15, "Dîner digeste favorisant la récupération et le sommeil.", setOf(NP, NF)),
        Meal("di_omelette", "Omelette aux légumes et pain complet", MealType.DINNER,
            listOf(I.eggs("3"), I.veg("Champignons", "100 g"), I.veg("Épinards", "80 g"), I.bread("1 tranche"), I.cheese("20 g")),
            listOf("Faire revenir les légumes", "Ajouter les œufs battus", "Servir avec le pain"),
            500, 32, 30, 26, "Protéines et micronutriments, rapide à préparer.", setOf(V, NP, NF)),
        Meal("di_chickpea_curry", "Curry de pois chiches et riz", MealType.DINNER,
            listOf(I.chickpeas("200 g (cuits)"), I.rice("70 g (cru)"), I.veg("Lait de coco léger", "100 ml"), I.veg("Tomates concassées", "150 g"), I.veg("Épices curry", "1 c. à café")),
            listOf("Faire revenir les épices", "Ajouter tomates, coco et pois chiches 15 min", "Servir avec le riz"),
            620, 20, 90, 18, "Repas végétal riche en fibres et glucides pour reconstituer les réserves.", setOf(V, VG, NP, NF)),
        Meal("di_shrimp_rice", "Crevettes sautées, riz et légumes", MealType.DINNER,
            listOf(I.shrimp("150 g"), I.rice("80 g (cru)"), I.veg("Petits pois", "100 g"), I.oliveOil("1 c. à soupe")),
            listOf("Cuire le riz", "Sauter les crevettes 3 min", "Ajouter les légumes"),
            560, 36, 75, 11, "Protéines maigres, faible en graisses.", setOf(NP)),
        Meal("di_soup_tuna", "Velouté de légumes et salade de thon", MealType.DINNER,
            listOf(I.stock("300 ml"), I.veg("Légumes de saison", "300 g"), I.tuna("100 g"), I.potato("150 g"), I.mustard("1 c. à café")),
            listOf("Cuire les légumes dans le bouillon et mixer", "Salade pommes de terre-thon avec vinaigrette moutarde"),
            480, 32, 50, 14, "Hydratation et minéraux, léger le soir.", setOf(NP)),

        Meal("pre_banana_ricecakes", "Banane et galettes de riz", MealType.PRE_TRAINING,
            listOf(I.banana("1"), I.ricecakes("2"), I.honey("1 c. à café")),
            listOf("À consommer 60 à 90 min avant la séance"),
            230, 3, 52, 1, "Glucides rapidement disponibles, très digestes.", setOf(V, NP, NF)),
        Meal("pre_yogurt_oats", "Yaourt, flocons et miel", MealType.PRE_TRAINING,
            listOf(I.yogurt("125 g"), I.oats("30 g"), I.honey("1 c. à café")),
            listOf("Mélanger, à consommer 1 h 30 avant la séance"),
            260, 10, 42, 5, "Énergie progressive et petite dose de protéines.", setOf(V, NP, NF)),
        Meal("pre_dried_fruit", "Fruits secs et compote", MealType.PRE_TRAINING,
            listOf(I.driedFruit("30 g"), I.veg("Compote sans sucre ajouté", "1 gourde")),
            listOf("30 à 60 min avant la séance"),
            190, 2, 45, 0, "Glucides simples pratiques en déplacement.", setOf(V, VG, NP, NF)),
        Meal("pre_cereal_bar", "Barre de céréales et eau", MealType.PRE_TRAINING,
            listOf(I.cerealBar("1"), I.veg("Eau", "500 ml")),
            listOf("Option nomade, 45 min avant la séance"),
            200, 4, 30, 6, "Pratique, mais composition très variable : lis l'étiquette.", setOf(V, NP, NF)),

        Meal("post_skyr_fruit", "Skyr, banane et amandes", MealType.POST_TRAINING,
            listOf(I.skyr("170 g"), I.banana("1"), I.almonds("15 g")),
            listOf("Dans les 30 à 60 min après la séance"),
            340, 22, 40, 9, "Protéines + glucides pour amorcer la récupération musculaire.", setOf(V, NP, NF)),
        Meal("post_milk_choco", "Lait chocolaté et pain", MealType.POST_TRAINING,
            listOf(I.milk("300 ml"), I.veg("Cacao en poudre", "1 c. à soupe"), I.bread("1 tranche")),
            listOf("Juste après la séance"),
            360, 16, 55, 8, "Ratio glucides/protéines adapté à la récupération.", setOf(V, NP, NF)),
        Meal("post_pb_toast", "Tartine beurre de cacahuète et banane", MealType.POST_TRAINING,
            listOf(I.bread("2 tranches"), I.peanutButter("20 g"), I.banana("1")),
            listOf("Tartiner, ajouter la banane en rondelles"),
            420, 14, 62, 13, "Énergie et protéines végétales.", setOf(V, VG, NP, NF)),
        Meal("post_vegan_shake", "Smoothie soja, avoine et fruits", MealType.POST_TRAINING,
            listOf(I.soyYogurt("150 g"), I.plantMilk("200 ml"), I.berries("100 g"), I.oats("20 g")),
            listOf("Mixer tous les ingrédients"),
            330, 14, 50, 8, "Récupération végétale, hydratante.", setOf(V, VG, NP, NF)),

        Meal("pm_pasta_chicken", "Pâtes et poulet (J-match, 3 h avant)", MealType.PRE_MATCH,
            listOf(I.pasta("110 g (cru)"), I.chicken("100 g"), I.oliveOil("1 c. à café"), I.veg("Compote", "1")),
            listOf("Repas à prendre 3 à 4 h avant le coup d'envoi", "Éviter sauces grasses et aliments nouveaux"),
            650, 35, 100, 9, "Charge glucidique digeste, faible en graisses et en fibres avant l'effort.", setOf(NP, NF)),
        Meal("pm_rice_eggs", "Riz, œufs et carottes cuites", MealType.PRE_MATCH,
            listOf(I.rice("100 g (cru)"), I.eggs("2"), I.veg("Carottes cuites", "100 g")),
            listOf("3 à 4 h avant le match", "Cuisson simple, peu de matière grasse"),
            560, 22, 90, 11, "Option sans blé, digeste.", setOf(V, NP, NF)),
        Meal("pm_rice_fish_free_vegan", "Riz, patate douce et tofu", MealType.PRE_MATCH,
            listOf(I.rice("90 g (cru)"), I.sweetPotato("150 g"), I.tofu("100 g")),
            listOf("3 à 4 h avant le match"),
            590, 22, 100, 10, "Version végétalienne de l'assiette d'avant-match.", setOf(V, VG, NP, NF)),

        Meal("pom_recovery_plate", "Assiette de récupération après match", MealType.POST_MATCH,
            listOf(I.chicken("150 g"), I.rice("100 g (cru)"), I.veg("Légumes variés", "200 g"), I.veg("Fruit frais", "1"), I.veg("Eau ou eau gazeuse riche en bicarbonates", "500 ml")),
            listOf("Dans les 2 h après le match", "Bien s'hydrater dès la fin du match"),
            780, 48, 110, 12, "Reconstitue le glycogène et soutient la réparation musculaire.", setOf(NP, NF)),
        Meal("pom_lentil_plate", "Lentilles, riz et légumes (après match)", MealType.POST_MATCH,
            listOf(I.lentils("80 g (cru)"), I.rice("70 g (cru)"), I.veg("Légumes variés", "200 g"), I.oliveOil("1 c. à soupe")),
            listOf("Dans les 2 h après le match"),
            700, 30, 115, 14, "Récupération végétale : protéines complémentaires riz + légumineuses.", setOf(V, VG, NP, NF)),
        Meal("pom_lupin_pancakes", "Pancakes farine de lupin et fruits", MealType.POST_MATCH,
            listOf(I.lupinFlour("50 g"), I.eggs("2"), I.milk("150 ml"), I.berries("100 g")),
            listOf("Mélanger farine, œufs et lait", "Cuire à la poêle", "Servir avec les fruits"),
            520, 32, 40, 20, "Riche en protéines végétales (lupin).", setOf(V, NP, NF)),
    )

    fun byId(id: String) = ALL.firstOrNull { it.id == id }
}
