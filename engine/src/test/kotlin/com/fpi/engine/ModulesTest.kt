package com.fpi.engine

import com.fpi.engine.assistant.AssistantContext
import com.fpi.engine.assistant.AssistantEngine
import com.fpi.engine.assistant.Intent
import com.fpi.engine.assistant.SectionKind
import com.fpi.engine.heatmap.HeatPhase
import com.fpi.engine.heatmap.HeatZone
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.heatmap.TacticalSituation
import com.fpi.engine.model.Level
import com.fpi.engine.model.Metric
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.model.Position
import com.fpi.engine.nutrition.*
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.readiness.ReadinessLevel
import com.fpi.engine.simulator.PerformanceSimulator
import com.fpi.engine.training.*
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek

class ModulesTest {

    // ---------------- Heatmap ----------------
    @Test fun heatmapDensityNormalized() {
        val g = HeatmapEngine.density(listOf(HeatZone(0.5, 0.5, 3)))
        val max = g.maxOf { it.max() }
        assertEquals(1.0, max, 1e-9)
        assertTrue(HeatmapEngine.density(emptyList()).all { row -> row.all { it == 0.0 } })
    }

    @Test fun leftWingPresetIsDetectedOnLeftLane() {
        val p = HeatmapEngine.PRESETS.first { it.position == Position.LEFT_WINGER }
        val a = HeatmapEngine.analyze(HeatmapConfig(1, p.title, p.position, p.situation, HeatPhase.FULL, p.zones))!!
        assertTrue(a.lanes.first > 50)
        assertTrue(a.observations.any { it.contains("couloir gauche") })
        assertTrue(a.roleComment.contains("cohérent"))
        assertEquals(100.0, a.thirds.first + a.thirds.second + a.thirds.third, 0.5)
    }

    @Test fun strikerPresetIsInBox() {
        val p = HeatmapEngine.PRESETS.first { it.position == Position.STRIKER }
        val a = HeatmapEngine.analyze(HeatmapConfig(1, p.title, p.position, p.situation, HeatPhase.FULL, p.zones))!!
        assertTrue(a.opponentBox >= 20)
    }

    @Test fun heatmapNeverJudgesAsBad() {
        val cfg = HeatmapConfig(1, "x", Position.STRIKER, TacticalSituation.BALANCED, HeatPhase.FULL, listOf(HeatZone(0.1, 0.5, 3)))
        val a = HeatmapEngine.analyze(cfg)!!
        assertTrue(a.roleComment.contains("pas forcément négatif"))
        assertFalse(a.observations.any { it.contains("mauvais") })
    }

    @Test fun heatmapComparison() {
        val a = HeatmapConfig(1, "a", Position.CENTRAL_MID, TacticalSituation.BALANCED, HeatPhase.FIRST_HALF, listOf(HeatZone(0.3, 0.5, 3)))
        val b = a.copy(id = 2, phase = HeatPhase.SECOND_HALF, zones = listOf(HeatZone(0.75, 0.5, 3)))
        val c = HeatmapEngine.compare(a, b)!!
        assertTrue(c.similarity < 50)
        assertTrue(c.lines.any { it.contains("avance") })
        assertEquals(100.0, HeatmapEngine.compare(a, a)!!.similarity, 0.1)
    }

    // ---------------- Allergènes ----------------
    private fun decl(a: Allergen, sev: AllergySeverity = AllergySeverity.MODERATE, t: ReactionType = ReactionType.ALLERGY) = AllergyDeclaration(a, null, t, sev)

    @Test fun peanutAllergyExcludesPeanutMeals() {
        val profile = NutritionProfile(25, 180, 75.0, trainingsPerWeek = 3, matchesPerWeek = 1, allergies = listOf(decl(Allergen.PEANUTS)))
        MealType.entries.forEach { t ->
            NutritionPlanner.suggestions(profile, t).forEach { s ->
                assertFalse("${s.meal.name} contient des arachides", s.meal.ingredients.any { Allergen.PEANUTS in it.contains })
            }
        }
        val pb = MealCatalog.byId("post_pb_toast")!!
        assertEquals(SafetyStatus.EXCLUDED, AllergenGuard.check(pb.ingredients, profile.allergies).status)
    }

    @Test fun tracesExcludeOnlyForSevereAllergy() {
        val almonds = MealCatalog.byId("post_skyr_fruit")!! // amandes : traces d'arachide
        val moderate = AllergenGuard.check(almonds.ingredients, listOf(decl(Allergen.PEANUTS)))
        assertEquals(SafetyStatus.CAUTION, moderate.status)
        assertTrue(moderate.reasons.any { it.contains("traces") })
        val severe = AllergenGuard.check(almonds.ingredients, listOf(decl(Allergen.PEANUTS, AllergySeverity.SEVERE)))
        assertEquals(SafetyStatus.EXCLUDED, severe.status)
    }

    @Test fun glutenDeclarationCatchesWheat() {
        val pasta = MealCatalog.byId("lu_beef_pasta")!!
        assertEquals(SafetyStatus.EXCLUDED, AllergenGuard.check(pasta.ingredients, listOf(decl(Allergen.GLUTEN, t = ReactionType.INTOLERANCE))).status)
    }

    @Test fun lactoseIntoleranceExcludesDairy() {
        val porridge = MealCatalog.byId("bf_porridge")!!
        assertEquals(SafetyStatus.EXCLUDED, AllergenGuard.check(porridge.ingredients, listOf(decl(Allergen.LACTOSE, t = ReactionType.INTOLERANCE))).status)
    }

    @Test fun customAllergenMatchedByName() {
        val d = AllergyDeclaration(null, "banane", ReactionType.ALLERGY, AllergySeverity.MODERATE)
        val porridge = MealCatalog.byId("bf_porridge")!!
        assertEquals(SafetyStatus.EXCLUDED, AllergenGuard.check(porridge.ingredients, listOf(d)).status)
        val eggs = MealCatalog.byId("pm_rice_eggs")!!
        val r = AllergenGuard.check(eggs.ingredients, listOf(d))
        assertEquals(SafetyStatus.CAUTION, r.status)
    }

    @Test fun neverClaimsAllergenFree() {
        val rice = MealCatalog.byId("pm_rice_eggs")!!
        val r = AllergenGuard.check(rice.ingredients, listOf(decl(Allergen.FISH)))
        assertEquals(SafetyStatus.NO_DECLARED_ALLERGEN_DETECTED, r.status)
        assertTrue(r.reasons.none { it.lowercase().contains("sans allergène") })
        assertTrue(r.reasons.contains(AllergenGuard.LABEL_DISCLAIMER))
    }

    @Test fun variableCompositionTriggersCaution() {
        val bar = MealCatalog.byId("pre_cereal_bar")!!
        val r = AllergenGuard.check(bar.ingredients, listOf(decl(Allergen.FISH)))
        assertEquals(SafetyStatus.CAUTION, r.status)
    }

    @Test fun dayMenuRespectsAllergiesAndDiet() {
        val p = NutritionProfile(25, 180, 75.0, trainingsPerWeek = 3, matchesPerWeek = 1, diets = setOf(Diet.VEGETARIAN),
            allergies = listOf(decl(Allergen.EGGS), decl(Allergen.MILK)))
        for (day in 0..10) {
            val menu = NutritionPlanner.dayMenu(p, day, trainingDay = true, matchDay = day % 7 == 5)
            menu.items.values.filterNotNull().forEach { s ->
                assertTrue(Diet.VEGETARIAN in s.meal.diets)
                assertTrue(s.meal.ingredients.none { Allergen.EGGS in it.contains || Allergen.MILK in it.contains })
            }
        }
    }

    @Test fun minorsNeverGetEnergyDeficit() {
        val minor = NutritionProfile(15, 170, 60.0, Sex.MALE, 4, 1, goal = NutritionGoal.LEANER)
        val same = minor.copy(goal = NutritionGoal.MAINTAIN)
        assertEquals(NutritionPlanner.estimate(same)!!.kcalLow, NutritionPlanner.estimate(minor)!!.kcalLow)
        assertTrue(NutritionPlanner.estimate(minor)!!.explanation.any { it.contains("mineur") })
        assertNull(NutritionPlanner.estimate(minor.copy(weightKg = null)))
    }

    @Test fun energyEstimateIsPlausible() {
        val e = NutritionPlanner.estimate(NutritionProfile(25, 180, 75.0, Sex.MALE, 4, 1))!!
        assertTrue(e.kcalLow in 2400..3300)
        assertTrue(e.kcalHigh > e.kcalLow)
    }

    // ---------------- Entraînement ----------------
    private val exercisesValid = ExerciseCatalog.ALL

    @Test fun everyExerciseSheetIsComplete() {
        assertTrue(exercisesValid.size >= 35)
        assertEquals(exercisesValid.size, exercisesValid.map { it.id }.toSet().size)
        exercisesValid.forEach {
            assertTrue(it.id, it.name.isNotBlank() && it.objective.isNotBlank() && it.description.isNotBlank())
            assertTrue(it.id, it.steps.isNotEmpty() && it.tips.isNotEmpty() && it.mistakes.isNotEmpty() && it.evaluation.isNotBlank())
            assertTrue(it.id, it.durationMin > 0 && it.difficulty in 1..3 && it.skills.isNotEmpty())
        }
        // Chaque compétence du cahier des charges a au moins un exercice.
        Skill.entries.forEach { s -> assertTrue("Aucun exercice pour ${s.label}", ExerciseCatalog.forSkill(s).isNotEmpty()) }
    }

    @Test fun programNeverHasConsecutiveHighDaysNorHeavyDayBeforeMatch() {
        val ctx = TestData.winger.copy(trainingsPerWeek = 6, level = Level.PRO)
        val rm = TestData.rated(TestData.wingerExample())
        val prog = ProgramGenerator.fromHistory(listOf(rm), ProgramRequest(ctx, emptyList()))
        val days = prog.days
        for (i in days.indices) {
            val a = days[i].type; val b = days[(i + 1) % 7].type
            assertFalse("${days[i].day} et suivant intenses", a.intensity == Intensity.HIGH && b.intensity == Intensity.HIGH && a != SessionType.MATCH && b != SessionType.MATCH)
            if (b == SessionType.MATCH) assertNotEquals(Intensity.HIGH, a.intensity)
        }
        assertEquals(SessionType.RECUPERATION, days.first { it.day == DayOfWeek.SUNDAY }.type)
        assertTrue(prog.focus.isNotEmpty())
        // Les exercices planifiés ciblent les lacunes et sont justifiés.
        assertTrue(days.flatMap { it.exercises }.any { it.why.startsWith("Recommandé car") })
    }

    @Test fun programRespectsVolumeLimitsForMinors() {
        val ctx = PlayerContext(Position.CENTRAL_MID, level = Level.SEMI_PRO, ageYears = 13, trainingsPerWeek = 6)
        val prog = ProgramGenerator.generate(ProgramRequest(ctx, emptyList()))
        val sessions = prog.days.count { it.type != SessionType.REPOS && it.type != SessionType.MATCH && it.type != SessionType.RECUPERATION }
        assertTrue(sessions <= 3)
        assertTrue(prog.days.all { it.totalMinutes <= ProgramGenerator.sessionMinutes(ctx) + 15 })
        assertTrue(prog.notes.any { it.contains("mineur") })
    }

    @Test fun sessionsAreSpreadAcrossTheWeek() {
        val ctx = TestData.midfielder.copy(trainingsPerWeek = 2)
        val prog = ProgramGenerator.generate(ProgramRequest(ctx, emptyList(), matchDay = DayOfWeek.SATURDAY))
        val trainingDays = prog.days.filter { it.type !in setOf(SessionType.REPOS, SessionType.MATCH, SessionType.RECUPERATION) }.map { it.day }
        assertEquals(2, trainingDays.size)
        // Jamais deux jours consécutifs quand la semaine laisse de la place.
        assertTrue(trainingDays[1].value - trainingDays[0].value >= 2)
    }

    @Test fun lowReadinessReplacesTodaySession() {
        val ctx = TestData.midfielder
        val prog = ProgramGenerator.generate(ProgramRequest(ctx, emptyList(), ReadinessLevel.ALERT, today = DayOfWeek.MONDAY))
        assertEquals(SessionType.REPOS, prog.days.first { it.day == DayOfWeek.MONDAY }.type)
    }

    @Test fun beginnerOnlyGetsAccessibleExercises() {
        val ctx = TestData.midfielder.copy(level = Level.BEGINNER)
        val prog = ProgramGenerator.fromHistory(listOf(TestData.rated(TestData.fullMatch(1, TestData.TODAY, quality = 0.5), Level.BEGINNER)), ProgramRequest(ctx, emptyList()))
        prog.days.flatMap { it.exercises }.forEach { assertEquals(1, ExerciseCatalog.byId(it.exerciseId)!!.difficulty) }
    }

    @Test fun equipmentFilter() {
        val ctx = TestData.midfielder
        val prog = ProgramGenerator.generate(ProgramRequest(ctx, emptyList(), equipment = setOf(Equipment.BALL, Equipment.CONES)))
        prog.days.flatMap { it.exercises }.forEach { pe ->
            val ex = ExerciseCatalog.byId(pe.exerciseId)!!
            if (pe.exerciseId != "warmup_dynamic" && pe.exerciseId != "cooldown_stretch")
                assertTrue(ex.equipment.all { it in setOf(Equipment.BALL, Equipment.CONES) })
        }
    }

    // ---------------- Simulateur ----------------
    @Test fun simulatorImprovesRatingWhenTargetsImprove() {
        val h = listOf(TestData.rated(TestData.wingerExample()))
        val base = PerformanceSimulator.baseline(h)
        val res = PerformanceSimulator.simulate(base, mapOf(Metric.PASS_ACCURACY to 80.0, Metric.DRIBBLE_SUCCESS to 60.0), Position.LEFT_WINGER, Level.CONFIRMED)
        assertTrue(res.overallDelta!! > 0)
        assertTrue(res.categoryDelta[com.fpi.engine.model.Category.TECHNIQUE]!! > 0)
        assertEquals(65.0, res.changes.first { it.metric == Metric.PASS_ACCURACY }.current!!, 0.01)
        assertTrue(res.hypotheses.any { it.contains("n'est pas une progression acquise") })
    }

    @Test fun simulatorNoChangeNoDelta() {
        val h = listOf(TestData.rated(TestData.fullMatch(1, TestData.TODAY)))
        val base = PerformanceSimulator.baseline(h)
        val res = PerformanceSimulator.simulate(base, emptyMap(), Position.CENTRAL_MID, Level.CONFIRMED)
        assertEquals(0.0, res.overallDelta!!, 0.001)
    }

    // ---------------- Assistant ----------------
    private fun assistantCtx(): AssistantContext {
        val h = (0 until 5).map { TestData.rated(TestData.wingerExample(it + 1L, TestData.TODAY.minusDays(7L * (4 - it)))) }
        val pr = ProgressIndexEngine.report(h, Position.LEFT_WINGER, emptyList(), TestData.TODAY)
        return AssistantContext(TestData.winger, h, pr, null, null)
    }

    @Test fun intentDetection() {
        assertEquals(Intent.CATEGORY_WHY, AssistantEngine.detectIntent("Pourquoi ma note technique est-elle faible ?").first)
        assertEquals(Intent.TOP_FLAWS, AssistantEngine.detectIntent("Quels sont mes trois principaux défauts ?").first)
        assertEquals(Intent.THIS_WEEK, AssistantEngine.detectIntent("Que dois-je travailler cette semaine ?").first)
        assertEquals(Intent.FINISHING, AssistantEngine.detectIntent("Comment améliorer mon efficacité devant le but ?").first)
        assertEquals(Intent.STAGNATION, AssistantEngine.detectIntent("Pourquoi mon indice de progression stagne-t-il ?").first)
        assertEquals(Intent.PRE_MATCH, AssistantEngine.detectIntent("Quel programme me recommandes-tu avant mon prochain match simulé ?").first)
        assertEquals(Intent.POSITION, AssistantEngine.detectIntent("Comment améliorer mes performances sur mon poste ?").first)
    }

    @Test fun everyExampleQuestionGetsStructuredAnswer() {
        val c = assistantCtx()
        AssistantEngine.EXAMPLES.forEach { q ->
            val a = AssistantEngine.answer(q, c)
            assertTrue(q, a.sections.isNotEmpty())
            assertTrue(q, a.sections.any { it.kind == SectionKind.STATS || it.kind == SectionKind.RECOMMENDATION })
        }
    }

    @Test fun assistantWithoutDataDoesNotInvent() {
        val a = AssistantEngine.answer("Quels sont mes défauts ?", AssistantContext(TestData.winger, emptyList(), null, null, null))
        assertTrue(a.asText().contains("Aucune simulation"))
    }

    @Test fun answerSeparatesFactsFromInterpretation() {
        val a = AssistantEngine.answer("Quels sont mes défauts ?", assistantCtx())
        assertTrue(a.sections.any { it.kind == SectionKind.STATS && it.lines.isNotEmpty() })
        assertTrue(a.sections.any { it.kind == SectionKind.INTERPRETATION })
    }

    @Test fun weeklyObjective() {
        assertNotNull(AssistantEngine.weeklyObjective(assistantCtx()))
    }
}
