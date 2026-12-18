package com.fpi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.Snapshot
import com.fpi.app.pdf.PassportExtras
import com.fpi.app.pdf.PassportSection
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.app.data.cumulativeMovementHeatmap
import com.fpi.engine.model.Category
import com.fpi.engine.model.Foot
import com.fpi.engine.model.Metric
import com.fpi.engine.model.Position
import com.fpi.engine.progress.Trend
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.util.fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Indicateur « mental » déclaratif : consignes + prise de décision (auto-évaluations) + régularité. */
fun mentalScore(s: Snapshot): Double? {
    val recent = s.history.takeLast(5)
    val parts = listOfNotNull(
        recent.mapNotNull { it.rating.metricScore(Metric.T_INSTRUCTIONS)?.score }.takeIf { it.isNotEmpty() }?.average(),
        recent.mapNotNull { it.rating.metricScore(Metric.T_DECISION)?.score }.takeIf { it.isNotEmpty() }?.average(),
        MatchRatingEngine.regularity(s.history.takeLast(8).mapNotNull { it.rating.overall }),
    )
    return parts.takeIf { it.isNotEmpty() }?.average()
}

fun bestStats(s: Snapshot): List<String> =
    s.history.flatMap { rm -> rm.rating.metrics.filter { it.relevance >= 2 }.map { it to rm.date } }
        .groupBy { it.first.metric }.mapNotNull { (_, l) -> l.maxByOrNull { it.first.score } }
        .sortedByDescending { it.first.score }.take(4)
        .map { (ms, d) -> "${ms.metric.label} : ${InsightEngine.valueText(ms.metric, ms.value)} (${com.fpi.engine.util.n10(ms.score)}, le ${d.format(DATE_FR)})" }

fun passportSummary(s: Snapshot): List<Pair<String, List<String>>> {
    val a = s.latestAnalysis
    val recent = s.history.takeLast(5)
    val cats = Category.MATCH.mapNotNull { c -> recent.mapNotNull { it.rating.categoryScore(c) }.takeIf { it.isNotEmpty() }?.average()?.let { c to it } }
    val profile = buildList {
        add("${s.ctx.position.label}, niveau ${s.ctx.level.label.lowercase()}${s.age?.let { ", $it ans" } ?: ""}, ${s.history.size} simulation(s) enregistrée(s).")
        cats.maxByOrNull { it.second }?.let { add("Catégorie la plus forte : ${it.first.label.lowercase()} (${com.fpi.engine.util.n10(it.second)} en moyenne récente).") }
        cats.minByOrNull { it.second }?.let { add("Catégorie la moins développée : ${it.first.label.lowercase()} (${com.fpi.engine.util.n10(it.second)}).") }
    }
    val progress = buildList {
        s.progress.current?.let { add("FPI Progress Index : ${com.fpi.engine.util.n10(it.index)}${s.progress.delta30?.let { d -> " (${com.fpi.engine.util.signed10(d)} sur 30 jours)" } ?: ""}.") }
        s.progress.skills.filter { it.trend == Trend.IMPROVING }.take(2).forEach { add("En progrès : ${it.metric.label.lowercase()}.") }
        if (isEmpty()) add("Pas encore assez d'historique pour mesurer une progression.")
    }
    return listOf(
        "Profil général" to profile,
        "Points forts" to (a?.strengths?.map { it.statement } ?: emptyList()).ifEmpty { listOf("Aucun indicateur ≥ 7/10 sur la dernière simulation.") },
        "Axes d'amélioration" to (a?.weaknesses?.map { it.metric.label + " — " + it.interpretation } ?: emptyList()).ifEmpty { listOf("Aucun axe prioritaire identifié.") },
        "Progression récente" to progress,
        "Recommandations prioritaires" to (a?.weaknesses?.take(2)?.map { "Travail ciblé : " + it.skills.first().label.lowercase() } ?: emptyList()).ifEmpty { listOf("Continuer à simuler des matchs complets pour affiner le profil.") },
    )
}

@Composable
fun PassportScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val log by container.repo.exerciseLog.collectAsStateWithLifecycle(emptyList())
    val s = snap ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sections by remember { mutableStateOf(PassportSection.entries.toSet()) }
    var exporting by remember { mutableStateOf(false) }
    // Déplacements simulés cumulés des 5 derniers matchs ; à défaut, une heatmap créée manuellement.
    val heatmap = remember(s.history) { s.history.cumulativeMovementHeatmap() }
        ?: s.heatmaps.firstOrNull { it.position == s.ctx.position } ?: s.heatmaps.firstOrNull()
    val mental = remember(s) { mentalScore(s) }
    val summary = remember(s) { passportSummary(s) }
    val recent = s.history.takeLast(5)
    val p = s.profile

    Scaffold(topBar = { FpiTopBar("FPI Player Passport", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfilePhoto(p.photoPath, 76.dp, p.displayName)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.displayName.uppercase(), color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text(s.ctx.position.label.uppercase() + (p.secondaryPosition?.let { " · " + (Position.entries.firstOrNull { e -> e.name == it }?.short ?: "") } ?: ""), color = FpiColors.Grass, style = MaterialTheme.typography.labelMedium)
                        Text(listOfNotNull(s.age?.let { "$it ans" }, p.heightCm?.let { "$it cm" }, p.weightKg?.let { "${fmt(it)} kg" }, "Pied " + (Foot.entries.firstOrNull { it.name == p.foot }?.label?.lowercase() ?: "")).joinToString(" · "),
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                        Text(listOfNotNull(s.ctx.level.label, p.club, p.country).joinToString(" · "), color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
                        Text("Créé le ${LocalDate.ofEpochDay(p.createdAtEpochDay).format(DATE_FR)} · mis à jour automatiquement", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PassportStat("MATCH RATING", s.latest?.rating?.overall, outOf10 = true)
                    PassportStat("PROGRESS INDEX", s.progress.current?.index)
                    PassportStat("READINESS", s.readinessToday?.score ?: s.readinessHistory.lastOrNull()?.score)
                    PassportStat("MOYENNE", s.history.mapNotNull { it.rating.overall }.takeIf { it.isNotEmpty() }?.average(), outOf10 = true)
                }
            }
            SectionTitle("Compétences")
            FpiCard {
                RadarChart(Category.MATCH.map { it.label } + "Mental",
                    Category.MATCH.map { c -> recent.mapNotNull { it.rating.categoryScore(c) }.takeIf { it.isNotEmpty() }?.average() } + mental,
                    modifier = Modifier.align(Alignment.CenterHorizontally), size = 260.dp)
                Spacer(Modifier.height(20.dp))
                Text("Moyenne des 5 dernières simulations. « Mental » est un indicateur déclaratif (consignes, décisions, régularité).", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            SectionTitle("Indicateurs")
            FpiCard {
                StatLine("Simulations", s.history.size.toString())
                StatLine("Entraînements enregistrés", log.size.toString())
                StatLine("Régularité", MatchRatingEngine.regularity(s.history.takeLast(8).mapNotNull { it.rating.overall })?.let { com.fpi.engine.util.n10(it) } ?: "≥ 3 simulations")
                StatLine("Objectifs atteints", "${s.progress.goals.count { it.achieved }} / ${s.progress.goals.size}")
                bestStats(s).forEach { Bullet(it) }
            }
            SectionTitle("Progression")
            FpiCard { LineChart(listOf(Series("Progress Index", s.progress.series.map { ChartPoint(it.date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM")), it.index) }, FpiColors.Grass)), height = 150.dp) }
            heatmap?.let { h ->
                SectionTitle("Heatmap simulée")
                FpiCard { PitchHeatmap(h.zones, showMarkers = false); Text(h.name, style = MaterialTheme.typography.labelMedium); HeatmapEngine.analyze(h)?.roleComment?.let { Text(it, style = MaterialTheme.typography.bodySmall) } }
            }
            SectionTitle("Bilan IA")
            FpiCard {
                summary.forEach { (t, lines) ->
                    Text(t, style = MaterialTheme.typography.titleSmall, color = FpiColors.Deep, modifier = Modifier.padding(top = 6.dp))
                    lines.forEach { Bullet(it) }
                }
                Text("Synthèse générée exclusivement à partir de tes données enregistrées.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            SectionTitle("Export PDF")
            FpiCard {
                Text("Choisis les informations à inclure :", style = MaterialTheme.typography.bodySmall)
                MultiChips(PassportSection.entries, sections, { it.label }) { sec -> sections = if (sec in sections) sections - sec else sections + sec }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    exporting = true
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { container.pdf.passport(s, sections, heatmap, PassportExtras(log.size, mental, bestStats(s)), summary) }
                        exporting = false
                        sharePdf(context, uri, "Passeport sportif FPI")
                    }
                }, enabled = !exporting && sections.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text(if (exporting) "Génération en cours…" else "Générer et partager le PDF")
                }
                Text("Tu restes propriétaire de ton passeport : rien n'est transmis automatiquement à un club ou un entraîneur. Le partage se fait uniquement à ton initiative.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PassportStat(label: String, value: Double?, outOf10: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(MaterialTheme.shapes.small).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(value?.let { if (outOf10) com.fpi.engine.util.rating10(it) else fmt(it, 0) } ?: "—", color = if (value == null) Color.White else FpiColors.forScore(value).let { if (value >= 50) FpiColors.Light else it }, style = MaterialTheme.typography.headlineSmall)
        }
        Text(label, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
    }
}
