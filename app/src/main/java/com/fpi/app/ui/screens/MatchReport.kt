package com.fpi.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.toConfig
import com.fpi.app.data.simulatedHeatmap
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.Insight
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.model.Category
import com.fpi.engine.model.StatGroup
import com.fpi.engine.model.StatKey
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.training.ExerciseCatalog
import com.fpi.engine.util.fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun sharePdf(context: Context, uri: Uri, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun MatchReportScreen(container: AppContainer, nav: NavHostController, id: Long) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val matches by container.repo.matches.collectAsStateWithLifecycle(null)
    val s = snap ?: return
    val ui = matches?.firstOrNull { it.entity.id == id }
    if (matches != null && ui == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    if (ui == null) return
    val rated = ui.rated
    val analysis = remember(ui, s.history) { InsightEngine.analyze(rated, s.history, s.ctx) }
    var linkedHeatmap by remember { mutableStateOf<HeatmapConfig?>(null) }
    LaunchedEffect(ui.entity.heatmapId) { linkedHeatmap = ui.entity.heatmapId?.let { container.repo.getHeatmap(it)?.toConfig() } }
    var movement by remember { mutableStateOf<HeatmapConfig?>(null) }
    LaunchedEffect(ui.entity) { movement = withContext(Dispatchers.Default) { ui.entity.simulatedHeatmap() } }
    val movementAnalysis = remember(movement) { movement?.let { HeatmapEngine.analyze(it) } }
    val heatmap = linkedHeatmap
    val regularity = remember(s.history, id) {
        MatchRatingEngine.regularity(s.history.filter { !it.date.isAfter(rated.date) }.takeLast(5).mapNotNull { it.rating.overall })
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val r = rated.rating

    Scaffold(
        topBar = {
            FpiTopBar("Rapport de match", onBack = { nav.popBackStack() }) {
                IconButton(onClick = { nav.navigate(Routes.matchEdit(id)) }) { Icon(Icons.Default.Edit, "Modifier") }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Supprimer") }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SimulatedBadge()
                        Spacer(Modifier.height(6.dp))
                        Text(ui.entity.name, color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text("${rated.date.format(DATE_FR)} · ${rated.match.position.label}${ui.entity.opponent?.let { " · vs $it" } ?: ""}", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
                        Text("${ui.entity.minutes ?: "?"} min · difficulté ${rated.match.difficulty.label.lowercase()}", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Row { DeltaChip(analysis.overallEvolution, onDark = true, outOf10 = true) }
                    }
                    ScoreRing(r.overall, size = 112.dp, label = "FPI MATCH RATING", textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f), outOf10 = true)
                }
                Spacer(Modifier.height(10.dp))
                Text(analysis.summary, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    exporting = true
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { container.pdf.matchReport(ui, analysis, heatmap, s, regularity) }
                        exporting = false
                        sharePdf(context, uri, "Rapport de match FPI")
                    }
                }, enabled = !exporting, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text(if (exporting) "Génération…" else "Exporter en PDF")
                }
                OutlinedButton(onClick = { nav.navigate(Routes.PROGRESS) }, modifier = Modifier.weight(1f)) { Text("Comparer") }
            }
            SectionTitle("Notes par catégorie")
            FpiCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadarChart(Category.MATCH.map { it.label }, Category.MATCH.map { r.categoryScore(it) }, size = 220.dp, modifier = Modifier.weight(1f))
                }
                Text("Chaque catégorie a une note sur 10. La note du match les combine, mais elles ne comptent pas toutes autant : " +
                    "le pourcentage indique l'importance de la catégorie pour le poste de ${rated.match.position.label.lowercase()}.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(6.dp))
                Category.MATCH.forEach { c ->
                    val cs = r.categories[c]
                    val evo = analysis.evolution[c]
                    ScoreBar(
                        "${c.label} · compte pour ${fmt(MatchRatingEngine.categoryWeight(rated.match.position, c) * 100, 0)} %",
                        cs?.score,
                        trailing = cs?.score?.let { com.fpi.engine.util.rating10(it) + (evo?.let { e -> " (${com.fpi.engine.util.signed10(e)})" } ?: "") } ?: "non évalué",
                    )
                }
                val parts = Category.MATCH.mapNotNull { c ->
                    val sc = r.categories[c]?.score ?: return@mapNotNull null
                    val w = MatchRatingEngine.categoryWeight(rated.match.position, c)
                    if (w > 0) "${com.fpi.engine.util.rating10(sc)} × ${fmt(w * 100, 0)} %" else null
                }
                if (parts.isNotEmpty() && r.overall != null) {
                    Text("Calcul : ${parts.joinToString(" + ")} ≈ ${com.fpi.engine.util.n10(r.overall!!)}",
                        style = MaterialTheme.typography.labelMedium, color = FpiColors.Primary, modifier = Modifier.padding(vertical = 4.dp))
                }
                ScoreBar("Régularité (5 dernières simulations)", regularity, trailing = regularity?.let { com.fpi.engine.util.rating10(it) } ?: "≥ 3 matchs requis")
                Spacer(Modifier.height(6.dp))
                StatLine("Fiabilité de l'analyse", "${r.reliabilityLevel.label} · ${fmt(r.reliability, 0)} %", FpiColors.forScore(r.reliability))
            }
            if (analysis.strengths.isNotEmpty()) {
                SectionTitle("Points forts")
                analysis.strengths.forEach { InsightCard(it, true, nav) }
            }
            if (analysis.weaknesses.isNotEmpty()) {
                SectionTitle("Points faibles et recommandations")
                analysis.weaknesses.forEach { InsightCard(it, false, nav) }
            }
            if (analysis.goalChecks.isNotEmpty()) {
                SectionTitle("Comparaison aux objectifs")
                FpiCard {
                    analysis.goalChecks.forEach { g ->
                        StatLine("${g.goal.metric.label} (cible ${InsightEngine.valueText(g.goal.metric, g.goal.target)})",
                            g.value?.let { InsightEngine.valueText(g.goal.metric, it) + if (g.achieved == true) " ✓" else " ✗" } ?: "non renseigné",
                            if (g.achieved == true) FpiColors.Positive else if (g.achieved == false) FpiColors.Negative else FpiColors.Neutral)
                    }
                }
            }
            SectionTitle("Heatmap du match")
            FpiCard {
                val m = movement
                if (m == null) {
                    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    PitchHeatmap(m.zones, showMarkers = false)
                    Spacer(Modifier.height(6.dp))
                    Text("Déplacements simulés pendant le match · ${rated.match.position.label} · ${ui.entity.minutes ?: 90} min", style = MaterialTheme.typography.labelMedium)
                    Text("Trajectoire fictive calculée à partir du poste, de la difficulté et des statistiques du match (aucun GPS ni capteur).",
                        style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                    movementAnalysis?.let { an ->
                        Spacer(Modifier.height(6.dp))
                        StatLine("Tiers défensif / médian / offensif", "${fmt(an.thirds.first, 0)} / ${fmt(an.thirds.second, 0)} / ${fmt(an.thirds.third, 0)} %")
                        StatLine("Couloir gauche / axe / droit", "${fmt(an.lanes.first, 0)} / ${fmt(an.lanes.second, 0)} / ${fmt(an.lanes.third, 0)} %")
                        an.observations.forEach { Bullet(it) }
                        Bullet(an.roleComment)
                    }
                }
            }
            linkedHeatmap?.let { h ->
                SectionTitle("Heatmap associée")
                FpiCard {
                    PitchHeatmap(h.zones, showMarkers = false)
                    Spacer(Modifier.height(6.dp))
                    Text(h.name + " · " + h.phase.label, style = MaterialTheme.typography.labelMedium)
                    HeatmapEngine.analyze(h)?.observations?.forEach { Bullet(it) }
                }
            }
            SectionTitle("Statistiques saisies")
            FpiCard {
                StatGroup.entries.forEach { g ->
                    val keys = StatKey.byGroup(g).filter { it in rated.match.stats }
                    if (keys.isNotEmpty()) {
                        Text(g.label, style = MaterialTheme.typography.labelMedium, color = FpiColors.Primary, modifier = Modifier.padding(top = 6.dp))
                        keys.forEach { k -> StatLine(k.label, fmt(rated.match.stats.getValue(k), if (k.input == com.fpi.engine.model.InputType.DECIMAL) 2 else 0) + if (k.unit.isNotBlank()) " ${k.unit}" else "") }
                    }
                }
                if (r.missingStats.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    InfoBanner("Non renseigné (non pénalisé) : " + r.missingStats.joinToString { it.label.lowercase() }, BannerKind.WARNING)
                }
            }
            SectionTitle("Détail du calcul")
            FpiCard {
                r.metrics.forEach { m ->
                    StatLine("${m.metric.label} = ${InsightEngine.valueText(m.metric, m.value)}", "${com.fpi.engine.util.n10(m.score)} · ×${m.relevance}", FpiColors.forScore(m.score))
                }
                TextButton(onClick = { nav.navigate(Routes.METHODOLOGY) }) { Text("Voir la méthodologie de calcul") }
            }
            SectionTitle("Limites de l'analyse")
            FpiCard { analysis.limits.forEach { Bullet(it, FpiColors.Neutral) } }
            ui.entity.comment?.let { SectionTitle("Commentaire personnel"); FpiCard { Text(it) } }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Supprimer cette simulation ?") },
        text = { Text("La simulation et son analyse seront définitivement supprimées. Tes indices seront recalculés.") },
        confirmButton = { TextButton(onClick = { scope.launch { container.repo.deleteMatch(id) }; confirmDelete = false; nav.popBackStack() }) { Text("Supprimer", color = FpiColors.Negative) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
    )
}

@Composable
fun InsightCard(i: Insight, strength: Boolean, nav: NavHostController) {
    FpiCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (strength) Icons.Default.Star else Icons.Default.TrackChanges, null, tint = if (strength) FpiColors.Positive else FpiColors.Warning)
            Spacer(Modifier.width(8.dp))
            Text(i.metric.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${com.fpi.engine.util.n10(i.score)}", color = FpiColors.forScore(i.score), style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(4.dp))
        Text("Statistique : " + i.statement, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
        Text("Interprétation : " + i.interpretation, style = MaterialTheme.typography.bodyMedium)
        if (i.linkedToGoal) Pill("Lié à un de tes objectifs", FpiColors.Primary)
        if (!strength && i.exerciseIds.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Exercices recommandés (${i.skills.joinToString { it.label.lowercase() }}) :", style = MaterialTheme.typography.labelMedium, color = FpiColors.Primary)
            i.exerciseIds.mapNotNull { ExerciseCatalog.byId(it) }.forEach { e ->
                TextButton(onClick = { nav.navigate(Routes.exercise(e.id)) }, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Default.PlayCircle, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("${e.name} · ${e.durationMin} min")
                }
            }
        }
    }
}
