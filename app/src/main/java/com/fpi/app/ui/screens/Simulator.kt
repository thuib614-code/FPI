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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.Codec
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Category
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.simulator.PerformanceSimulator
import com.fpi.engine.util.fmt
import com.fpi.engine.util.round1
import com.fpi.engine.util.signed
import kotlinx.coroutines.launch

@Composable
fun SimulatorScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val scenarios by container.repo.scenarios.collectAsStateWithLifecycle(emptyList())
    val s = snap ?: return
    val scope = rememberCoroutineScope()
    val base = remember(s.history) { PerformanceSimulator.baseline(s.history) }
    val targets = remember { mutableStateMapOf<Metric, Double>() }
    var scenarioName by remember { mutableStateOf("Objectif dans un mois") }
    val adjustable = PerformanceSimulator.adjustable(s.ctx.position).sortedByDescending { it.relevanceFor(s.ctx.position.group) }
    var shown by remember { mutableStateOf(adjustable.filter { it in base }.take(6).ifEmpty { adjustable.take(6) }) }
    val result = remember(targets.toMap(), base) { PerformanceSimulator.simulate(base, targets.toMap(), s.ctx.position, s.ctx.level) }

    Scaffold(topBar = { FpiTopBar("Simulateur de performance", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Projection THÉORIQUE : elle montre l'effet d'une amélioration sur tes notes FPI, ce n'est ni une prédiction garantie ni une progression acquise.", BannerKind.WARNING)
            if (base.isEmpty()) InfoBanner("Aucune simulation de match : les valeurs actuelles sont vides. Simule d'abord un match pour une projection pertinente.")
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("ACTUEL", color = FpiColors.Light, style = MaterialTheme.typography.labelSmall)
                        ScoreRing(result.before.overall, size = 96.dp, textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f), outOf10 = true)
                    }
                    Icon(Icons.Default.ArrowForward, null, tint = Color.White)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("SIMULÉ", color = FpiColors.Light, style = MaterialTheme.typography.labelSmall)
                        ScoreRing(result.after.overall, size = 96.dp, textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f), color = FpiColors.Grass, outOf10 = true)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Text("Impact estimé  ", color = Color.White); DeltaChip(result.overallDelta ?: 0.0, onDark = true, outOf10 = true) }
            }
            SectionTitle("Indicateurs à simuler")
            FpiCard {
                shown.forEach { m ->
                    val cur = base[m]
                    val range = PerformanceSimulator.range(m, s.ctx.position, s.ctx.level)
                    val v = targets[m] ?: cur
                    Text(m.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                    Row {
                        Text("Actuel : ${cur?.let { InsightEngine.valueText(m, it) } ?: "non renseigné"}", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, modifier = Modifier.weight(1f))
                        Text("Simulé : ${v?.let { InsightEngine.valueText(m, it) } ?: "—"}", style = MaterialTheme.typography.bodySmall, color = FpiColors.Primary)
                        val d = if (targets[m] != null && cur != null) targets[m]!! - cur else null
                        if (d != null) Text("  (${if (m.kind == com.fpi.engine.model.MetricKind.SCALE10) com.fpi.engine.util.signed10(d) else signed(d)})", style = MaterialTheme.typography.bodySmall, color = FpiColors.forDelta(if (m.inverted) -d else d))
                    }
                    Slider(
                        value = (v ?: range.start).toFloat().coerceIn(range.start.toFloat(), range.endInclusive.toFloat()),
                        onValueChange = { targets[m] = round1(it.toDouble()) },
                        valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
                    )
                }
                Dropdown("Ajouter un indicateur", adjustable.filter { it !in shown }, null, { it.label }, { m -> m?.let { shown = shown + it } })
                TextButton(onClick = { targets.clear() }) { Text("Réinitialiser") }
            }
            SectionTitle("Impact par catégorie")
            FpiCard {
                CompareBars(Category.MATCH.map { Triple(it.label, result.before.categoryScore(it), result.after.categoryScore(it)) }, "Actuel", "Simulé")
                Spacer(Modifier.height(8.dp))
                result.changes.forEach { ch ->
                    StatLine(ch.metric.label, "${ch.scoreBefore?.let { com.fpi.engine.util.rating10(it) } ?: "—"} → ${com.fpi.engine.util.n10(ch.scoreAfter)}")
                }
            }
            SectionTitle("Hypothèses utilisées")
            FpiCard { result.hypotheses.forEach { Bullet(it, FpiColors.Neutral) } }
            SectionTitle("Scénarios sauvegardés")
            FpiCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(scenarioName, { scenarioName = it.take(40) }, label = { Text("Nom du scénario") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { scope.launch { container.repo.saveScenario(scenarioName, targets.toMap()) } }, enabled = targets.isNotEmpty()) { Text("Sauver") }
                }
                Text("Exemples : performance actuelle, objectif dans un mois, objectif dans trois mois, progression avancée.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                scenarios.forEach { sc ->
                    val t = Codec.decodeTargets(sc.targets)
                    val r = PerformanceSimulator.simulate(base, t, s.ctx.position, s.ctx.level)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sc.name, style = MaterialTheme.typography.titleSmall)
                            Text(t.entries.joinToString { "${it.key.label} ${InsightEngine.valueText(it.key, it.value)}" }, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, maxLines = 2)
                        }
                        DeltaChip(r.overallDelta, outOf10 = true)
                        IconButton(onClick = { targets.clear(); targets.putAll(t); shown = (shown + t.keys).distinct() }) { Icon(Icons.Default.Upload, "Charger") }
                        IconButton(onClick = { scope.launch { container.repo.deleteScenario(sc.id) } }) { Icon(Icons.Default.Delete, "Supprimer") }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
