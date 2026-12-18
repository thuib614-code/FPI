package com.fpi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.Codec
import com.fpi.app.data.db.AllergyEntity
import com.fpi.app.data.nutritionProfile
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.nutrition.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun NutritionScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val allergies by container.repo.allergies.collectAsStateWithLifecycle(emptyList())
    val days by container.repo.programDays.collectAsStateWithLifecycle(emptyList())
    val s = snap ?: return
    val scope = rememberCoroutineScope()
    val profile = s.profile.nutritionProfile(allergies.map { it.declaration })
    var dayOffset by remember { mutableIntStateOf(0) }
    var browse by remember { mutableStateOf<MealType?>(null) }
    val date = LocalDate.now().plusDays(dayOffset.toLong())
    val dayType = days.firstOrNull { it.day == date.dayOfWeek.name }?.type
    val matchDay = dayType == "MATCH" || (dayType == null && s.profile.matchDay == date.dayOfWeek.name)
    val trainingDay = dayType != null && dayType !in listOf("REPOS", "MATCH", "RECUPERATION")
    val estimate = remember(profile) { NutritionPlanner.estimate(profile) }
    val menu = remember(profile, dayOffset, matchDay, trainingDay) { NutritionPlanner.dayMenu(profile, date.dayOfYear, trainingDay, matchDay) }

    Scaffold(topBar = { FpiTopBar("Nutrition", onBack = { nav.popBackStack() }) { IconButton(onClick = { nav.navigate(Routes.ALLERGENS) }) { Icon(Icons.Default.NoFood, "Allergènes") } } }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FpiCard(onClick = { nav.navigate(Routes.ALLERGENS) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Shield, if (allergies.any { it.declaration.severity == AllergySeverity.SEVERE }) FpiColors.Negative else FpiColors.Primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Profil allergènes consulté avant chaque suggestion", style = MaterialTheme.typography.titleSmall)
                        Text(if (allergies.isEmpty()) "Aucune allergie ni intolérance déclarée" else allergies.joinToString { it.declaration.displayName + " (" + it.declaration.severity.label.lowercase() + ")" },
                            style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                    }
                }
            }
            if (profile.isMinor) InfoBanner("Joueur mineur : recommandations prudentes, aucune restriction calorique. Pour tout besoin spécifique, consulte un médecin ou un diététicien du sport.", BannerKind.WARNING)
            SectionTitle("Besoins estimés")
            FpiCard {
                if (estimate == null) Text("Renseigne ton âge, ta taille et ton poids dans ton profil pour obtenir une estimation.", color = FpiColors.Muted)
                else {
                    Row {
                        Column(Modifier.weight(1f)) { Text("Énergie", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted); Text("${estimate.kcalLow}–${estimate.kcalHigh} kcal", style = MaterialTheme.typography.titleLarge, color = FpiColors.Deep) }
                        Column(Modifier.weight(1f)) { Text("Hydratation", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted); Text("≈ ${com.fpi.engine.util.fmt(estimate.hydrationMl / 1000.0)} L / jour", style = MaterialTheme.typography.titleLarge, color = FpiColors.Deep) }
                    }
                    StatLine("Protéines", "${estimate.proteinG.first}–${estimate.proteinG.last} g / jour")
                    StatLine("Glucides", "${estimate.carbsG.first}–${estimate.carbsG.last} g / jour")
                    estimate.explanation.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted) }
                }
                Spacer(Modifier.height(8.dp))
                Text("Objectif nutritionnel", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(NutritionGoal.entries.filter { !profile.isMinor || it.minorsAllowed }, profile.goal, { it.label }) { g ->
                    scope.launch { container.repo.saveProfile(s.profile.copy(nutritionGoal = g.name)) }
                }
                Text("Préférences alimentaires", style = MaterialTheme.typography.labelMedium)
                MultiChips(Diet.entries, profile.diets, { it.label }) { d ->
                    val set = if (d in profile.diets) profile.diets - d else profile.diets + d
                    scope.launch { container.repo.saveProfile(s.profile.copy(diets = Codec.encodeSet(set))) }
                }
                var dislikes by remember { mutableStateOf(s.profile.dislikes) }
                OutlinedTextField(dislikes, { dislikes = it.take(120) }, label = { Text("Aliments que tu n'aimes pas (séparés par des virgules)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { scope.launch { container.repo.saveProfile(s.profile.copy(dislikes = dislikes)) } }) { Text("Enregistrer les habitudes") }
                LabeledSlider("Intensité moyenne de tes séances", s.profile.sessionIntensity.toFloat(), { v -> v?.let { scope.launch { container.repo.saveProfile(s.profile.copy(sessionIntensity = it.toInt())) } } }, 1f..10f, steps = 8, format = { "${it.toInt()}/10" }, allowClear = false)
            }
            SectionTitle("Menu du jour")
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (dayOffset > 0) dayOffset-- }) { Icon(Icons.Default.ChevronLeft, "Jour précédent") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (dayOffset == 0) "Aujourd'hui" else date.dayOfWeek.fr(), style = MaterialTheme.typography.titleSmall)
                    Text(if (matchDay) "Jour de match" else if (trainingDay) "Jour d'entraînement" else "Jour de repos / récupération", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                }
                IconButton(onClick = { if (dayOffset < 6) dayOffset++ }) { Icon(Icons.Default.ChevronRight, "Jour suivant") }
            }
            menu.warnings.forEach { InfoBanner(it, BannerKind.WARNING) }
            menu.items.forEach { (type, sug) -> if (sug != null) MealCard(type, sug) }
            SectionTitle("Explorer par type de repas")
            ChoiceChips(MealType.entries, browse, { it.label }) { browse = if (browse == it) null else it }
            browse?.let { t ->
                val list = NutritionPlanner.suggestions(profile, t)
                if (list.isEmpty()) InfoBanner("Aucun repas de ce type ne respecte toutes tes contraintes.", BannerKind.WARNING)
                list.forEach { MealCard(t, it) }
            }
            SectionTitle("Hydratation")
            FpiCard { NutritionPlanner.HYDRATION_TIPS.forEach { Bullet(it) } }
            Text("Recommandations générales et indicatives, sans régime extrême. Elles ne remplacent pas l'avis d'un professionnel de santé.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun MealCard(type: MealType, s: MealSuggestion) {
    var open by remember { mutableStateOf(false) }
    val m = s.meal
    val (color, label) = when (s.safety.status) {
        SafetyStatus.CAUTION -> FpiColors.Warning to "Prudence"
        SafetyStatus.NO_DECLARED_ALLERGEN_DETECTED -> FpiColors.Positive to "Aucun de tes allergènes détecté"
        SafetyStatus.NO_DECLARATION -> FpiColors.Neutral to "Aucune allergie déclarée"
        SafetyStatus.EXCLUDED -> FpiColors.Negative to "Exclu"
    }
    FpiCard(padding = 12.dp) {
        Row(Modifier.clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(type.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = FpiColors.Primary)
                Text(m.name, style = MaterialTheme.typography.titleSmall)
                Text("≈ ${m.kcal} kcal · P ${m.proteinG} g · G ${m.carbsG} g · L ${m.fatG} g (estimations)", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(4.dp))
                Pill(label, color)
            }
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp)) {
                Text("Intérêt sportif : " + m.sportInterest, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text("Ingrédients (quantités indicatives)", style = MaterialTheme.typography.labelMedium)
                m.ingredients.forEach { i ->
                    val allergens = (i.contains.map { it.label } + i.mayContain.map { "traces : " + it.label.lowercase() }).joinToString()
                    Text("• ${i.name} — ${i.quantity}" + if (allergens.isNotBlank()) "  [$allergens]" else "", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("Préparation", style = MaterialTheme.typography.labelMedium)
                m.preparation.forEachIndexed { idx, p -> Text("${idx + 1}. $p", style = MaterialTheme.typography.bodySmall) }
                val allergensAll = m.ingredients.flatMap { it.contains }.toSet()
                Spacer(Modifier.height(6.dp))
                Text("Allergènes potentiels : " + (allergensAll.joinToString { it.label.lowercase() }.ifBlank { "aucun allergène majeur dans les ingrédients listés" }), style = MaterialTheme.typography.bodySmall)
                s.safety.reasons.forEach { r -> Text("⚠ $r", style = MaterialTheme.typography.bodySmall, color = if (s.safety.status == SafetyStatus.CAUTION) Color(0xFF7A4B00) else FpiColors.Muted) }
            }
        }
    }
}

// ---------------------------------------------------------------- Allergènes

@Composable
fun AllergensScreen(container: AppContainer, nav: NavHostController) {
    val allergies by container.repo.allergies.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Allergen?>(null) }
    var custom by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ReactionType.ALLERGY) }
    var severity by remember { mutableStateOf(AllergySeverity.MODERATE) }
    var comment by remember { mutableStateOf("") }
    val declared = allergies.mapNotNull { it.declaration.allergen }.toSet()
    Scaffold(topBar = { FpiTopBar("Allergènes", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Ces informations sont consultées par une logique de sécurité indépendante avant chaque recommandation nutritionnelle. FPI ne garantit jamais qu'un produit est sans allergène : vérifie toujours les étiquettes.", BannerKind.WARNING)
            if (allergies.any { it.declaration.severity == AllergySeverity.SEVERE })
                InfoBanner("Allergie sévère déclarée : les repas présentant un risque de traces sont automatiquement exclus. Suis le protocole d'urgence défini avec ton médecin.", BannerKind.DANGER)
            SectionTitle("Mes déclarations (${allergies.size})")
            if (allergies.isEmpty()) FpiCard { Text("Aucune allergie ni intolérance déclarée.", color = FpiColors.Muted) }
            allergies.forEach { a ->
                FpiCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, null, tint = when (a.declaration.severity) { AllergySeverity.SEVERE -> FpiColors.Negative; AllergySeverity.MODERATE -> FpiColors.Warning; else -> FpiColors.Neutral })
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.declaration.displayName, style = MaterialTheme.typography.titleSmall)
                            Text("${a.declaration.type.label} · gravité ${a.declaration.severity.label.lowercase()}${if (a.declaration.allergen == null) " · personnalisé" else ""}", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                            a.declaration.comment?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        IconButton(onClick = { scope.launch { container.repo.deleteAllergy(a.entity) } }) { Icon(Icons.Default.Delete, "Supprimer") }
                    }
                }
            }
            SectionTitle("Ajouter")
            FpiCard {
                Text("Allergène réglementaire", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(Allergen.entries.filter { it !in declared }, selected, { it.label }) { selected = if (selected == it) null else it; custom = "" }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(custom, { custom = it.take(40); if (it.isNotBlank()) selected = null }, label = { Text("…ou allergène personnalisé (ex. kiwi)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text("Type", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(ReactionType.entries, type, { it.label }) { type = it }
                Text("Gravité déclarée", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(AllergySeverity.entries, severity, { it.label }) { severity = it }
                OutlinedTextField(comment, { comment = it.take(120) }, label = { Text("Commentaire (facultatif)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    scope.launch {
                        container.repo.addAllergy(AllergyEntity(allergen = selected?.name, customName = custom.trim().ifBlank { null }?.takeIf { selected == null },
                            type = type.name, severity = severity.name, comment = comment.trim().ifBlank { null }))
                        selected = null; custom = ""; comment = ""; severity = AllergySeverity.MODERATE; type = ReactionType.ALLERGY
                    }
                }, enabled = selected != null || custom.trim().length >= 3, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer") }
                if (custom.isNotBlank()) Text("Les allergènes personnalisés sont détectés par le nom des ingrédients uniquement : une présence cachée (additif, sauce) ne peut pas être vérifiée.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
        }
    }
}
