package com.fpi.app.ui.screens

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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.db.ReadinessEntity
import com.fpi.app.data.toInput
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.readiness.ReadinessEngine
import com.fpi.engine.readiness.ReadinessLevel
import com.fpi.engine.training.ExerciseCatalog
import com.fpi.engine.training.ExerciseCategory
import com.fpi.engine.util.fmt
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class ReadinessViewModel(private val c: AppContainer) : ViewModel() {
    var form by mutableStateOf(ReadinessEntity(LocalDate.now().toEpochDay())); private set
    var saved by mutableStateOf(false); private set

    init { viewModelScope.launch { c.repo.getReadiness(LocalDate.now())?.let { form = it; saved = true } } }

    fun update(f: (ReadinessEntity) -> ReadinessEntity) { form = f(form); saved = false }
    fun save() = viewModelScope.launch { c.repo.saveReadiness(form); saved = true }
}

@Composable
fun ReadinessScreen(container: AppContainer, nav: NavHostController) {
    val vm = fpiViewModel { ReadinessViewModel(container) }
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val f = vm.form
    val entries by container.repo.readinessEntries.collectAsStateWithLifecycle(emptyList())
    // Même calcul que l'indice enregistré : aperçu en direct pendant la saisie.
    val result = remember(f, entries, s.age) { ReadinessEngine.compute(f.toInput(), s.age, entries.map { it.toInput() }) }
    val last7 = s.readinessHistory.filter { it.date.isAfter(LocalDate.now().minusDays(7)) }
    Scaffold(topBar = { FpiTopBar("FPI Physical Readiness", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(result.score, size = 132.dp, label = "READINESS", textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f),
                        color = when (result.level) { ReadinessLevel.HIGH -> FpiColors.Grass; ReadinessLevel.MODERATE -> FpiColors.Medium; ReadinessLevel.RECOVERY -> FpiColors.Warning; ReadinessLevel.ALERT -> FpiColors.Negative; null -> FpiColors.Neutral })
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(result.level?.label ?: "Saisie incomplète", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text(if (vm.saved) "Saisie du jour enregistrée" else "Aperçu — pense à enregistrer", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
                        Text("Fiabilité des réponses : ${fmt(result.reliability, 0)} %", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
                        result.deviationFromBaseline?.let { Row(verticalAlignment = Alignment.CenterVertically) { DeltaChip(it, onDark = true); Text("  vs ta moyenne 14 j", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall) } }
                    }
                }
            }
            if (result.medicalAdvice) InfoBanner("Douleur importante ou persistante déclarée : consulte un médecin ou un kinésithérapeute. Ne t'entraîne pas malgré une douleur importante.", BannerKind.DANGER)
            SectionTitle("Recommandations du jour")
            FpiCard { result.recommendations.forEach { Bullet(it) }; result.flags.forEach { Bullet(it, FpiColors.Warning) } }
            if (result.level == ReadinessLevel.RECOVERY || result.level == ReadinessLevel.ALERT) {
                FpiCard(onClick = { nav.navigate(Routes.RECOVERY) }) { Text("Voir les séances de récupération active et de mobilité →", color = FpiColors.Primary, style = MaterialTheme.typography.titleSmall) }
            }
            SectionTitle("Saisie quotidienne rapide")
            FpiCard {
                LabeledSlider("Durée du sommeil", f.sleepHours?.toFloat(), { v -> vm.update { it.copy(sleepHours = v?.let { x -> Math.round(x * 2) / 2.0 }) } }, 3f..12f, steps = 17, format = { "${fmt(it.toDouble())} h" })
                LabeledSlider("Qualité du sommeil", f.sleepQuality?.toFloat(), { v -> vm.update { it.copy(sleepQuality = v?.let { x -> Math.round(x) }) } }, 1f..5f, steps = 3, format = { listOf("Très mauvaise", "Mauvaise", "Correcte", "Bonne", "Excellente")[Math.round(it) - 1] })
                LabeledSlider("Fatigue ressentie (10 = épuisé)", f.fatigue?.toFloat(), { v -> vm.update { it.copy(fatigue = v?.let { x -> Math.round(x) }) } }, 1f..10f, steps = 8, format = { "${Math.round(it)}/10" })
                LabeledSlider("Douleurs musculaires (0 = aucune)", f.soreness?.toFloat(), { v -> vm.update { it.copy(soreness = v?.let { x -> Math.round(x) }) } }, 0f..10f, steps = 9, format = { "${Math.round(it)}/10" })
                LabeledSlider("Motivation", f.motivation?.toFloat(), { v -> vm.update { it.copy(motivation = v?.let { x -> Math.round(x) }) } }, 1f..10f, steps = 8, format = { "${Math.round(it)}/10" })
                LabeledSlider("Récupération ressentie", f.recovery?.toFloat(), { v -> vm.update { it.copy(recovery = v?.let { x -> Math.round(x) }) } }, 1f..10f, steps = 8, format = { "${Math.round(it)}/10" })
                LabeledSlider("Charge d'entraînement récente", f.recentLoad?.toFloat(), { v -> vm.update { it.copy(recentLoad = v?.let { x -> Math.round(x) }) } }, 1f..10f, steps = 8, format = { "${Math.round(it)}/10" })
                LabeledSlider("Intensité des dernières séances", f.recentIntensity?.toFloat(), { v -> vm.update { it.copy(recentIntensity = v?.let { x -> Math.round(x) }) } }, 1f..10f, steps = 8, format = { "${Math.round(it)}/10" })
                Stepper("Matchs simulés ou prévus sur 72 h", f.matches72h, { v -> vm.update { it.copy(matches72h = v?.coerceAtMost(3)) } }, max = 3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sensation de fatigue inhabituelle", modifier = Modifier.weight(1f))
                    Switch(f.unusualFatigue == true, { v -> vm.update { it.copy(unusualFatigue = v) } })
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = vm::save, enabled = !vm.saved, modifier = Modifier.fillMaxWidth()) { Text(if (vm.saved) "Enregistré pour aujourd'hui" else "Enregistrer ma saisie du jour") }
            }
            SectionTitle("Évolution sur 7 jours")
            FpiCard {
                LineChart(listOf(Series("Readiness", last7.mapNotNull { r -> r.score?.let { ChartPoint(r.date.format(DateTimeFormatter.ofPattern("dd/MM")), it) } }, FpiColors.Grass)), height = 150.dp)
                val sleep = last7.mapNotNull { it.components["Qualité du sommeil"] }
                val fat = last7.mapNotNull { it.components["Fatigue"] }
                val load = last7.mapNotNull { it.components["Charge récente"] }
                ScoreBar("Qualité du sommeil (moy. 7 j)", sleep.takeIf { it.isNotEmpty() }?.average())
                ScoreBar("Fraîcheur (inverse de la fatigue)", fat.takeIf { it.isNotEmpty() }?.average())
                ScoreBar("Charge récente (10 = faible)", load.takeIf { it.isNotEmpty() }?.average())
            }
            Text("Indicateur informatif fondé uniquement sur tes déclarations. Il ne constitue ni un diagnostic médical ni une certification d'aptitude sportive.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun RecoveryScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val r = s.readinessToday
    val exercises = ExerciseCatalog.ALL.filter { it.category == ExerciseCategory.RECUPERATION }
    Scaffold(topBar = { FpiTopBar("Récupération", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FpiCard(onClick = { nav.navigate(Routes.READINESS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(r?.score, size = 70.dp, stroke = 7.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("État déclaré aujourd'hui", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted)
                        Text(r?.level?.label ?: "Pas encore de saisie aujourd'hui", style = MaterialTheme.typography.titleSmall)
                        Text("Sommeil, fatigue, douleurs, motivation, charge ressentie", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                    }
                    Icon(Icons.Default.ChevronRight, null)
                }
            }
            r?.components?.let { comps ->
                SectionTitle("Suivi déclaré")
                FpiCard { comps.forEach { (k, v) -> ScoreBar(k, v) } }
            }
            SectionTitle("Séances de récupération et mobilité")
            exercises.forEach { e ->
                FpiCard(onClick = { nav.navigate(Routes.exercise(e.id)) }, padding = 12.dp) {
                    Text(e.name, style = MaterialTheme.typography.titleSmall)
                    Text("${e.objective} · ${e.durationMin} min", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                }
            }
            SectionTitle("Étirements adaptés")
            FpiCard {
                listOf(
                    "Après l'effort uniquement, en douceur : ischio-jambiers, quadriceps, adducteurs, mollets, fléchisseurs de hanche (2 × 30 s).",
                    "Avant l'effort, privilégie la mobilité dynamique plutôt que les étirements statiques longs.",
                    "Un étirement ne doit jamais être douloureux.",
                ).forEach { Bullet(it) }
            }
            SectionTitle("Conseils de sommeil")
            FpiCard {
                listOf(
                    "Vise ${fmt(ReadinessEngine.sleepTarget(s.age))} h de sommeil par nuit${if ((s.age ?: 18) < 18) " (joueur en croissance)" else ""}.",
                    "Horaires réguliers, y compris le week-end.",
                    "Écrans coupés 30 minutes avant le coucher, chambre fraîche et sombre.",
                    "Après un match en soirée, prévois un retour au calme (douche tiède, collation légère) avant de dormir.",
                ).forEach { Bullet(it) }
            }
            SectionTitle("Jours de repos")
            FpiCard {
                Bullet("Au moins un jour de repos complet par semaine, et le lendemain de match en récupération active.")
                Bullet("Ton programme FPI place automatiquement ces jours ; tu peux les modifier dans l'onglet Entraînement.")
            }
            InfoBanner("Le module de récupération fonctionne uniquement avec tes déclarations et ne pose aucun diagnostic. En cas de douleur importante ou persistante, consulte un professionnel de santé.", BannerKind.WARNING)
            Spacer(Modifier.height(16.dp))
        }
    }
}
