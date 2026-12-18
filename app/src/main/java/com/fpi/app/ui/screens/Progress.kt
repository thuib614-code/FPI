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
import com.fpi.app.data.MatchUi
import com.fpi.app.data.position
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Category
import com.fpi.engine.progress.Period
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.progress.Trend
import com.fpi.engine.util.fmt
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DM = DateTimeFormatter.ofPattern("dd/MM")

@Composable
fun ProgressScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val matches by container.repo.matches.collectAsStateWithLifecycle(emptyList())
    val s = snap ?: return
    var period by remember { mutableStateOf(Period.QUARTER) }
    val today = LocalDate.now()
    val inPeriod = s.history.filter { period.days == null || it.date.isAfter(today.minusDays(period.days!!)) }
    val report = remember(s, period) { ProgressIndexEngine.report(s.history, s.profile.position(), s.ctx.goals, today, period) }
    var a by remember { mutableStateOf<MatchUi?>(null) }
    var b by remember { mutableStateOf<MatchUi?>(null) }
    LaunchedEffect(matches) { if (a == null && matches.size >= 2) { a = matches[1]; b = matches[0] } }

    Scaffold(topBar = { FpiTopBar("Suivi de la progression", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChoiceChips(Period.entries, period, { it.label }) { period = it }
            if (s.history.isEmpty()) { EmptyState(Icons.Default.ShowChart, "Pas encore d'historique", "Tes courbes apparaîtront après tes premières simulations."); return@Column }
            SectionTitle("Scores de match (${inPeriod.size})")
            FpiCard { LineChart(listOf(Series("Note", inPeriod.mapNotNull { m -> m.rating.overall?.let { ChartPoint(m.date.format(DM), it) } }, FpiColors.Primary))) }
            SectionTitle("Évolution par catégorie")
            FpiCard {
                val colors = listOf(FpiColors.Primary, FpiColors.Warning, Color(0xFF3D7BD9), FpiColors.Deep, FpiColors.Negative)
                var cats by remember { mutableStateOf(setOf(Category.TECHNIQUE, Category.PHYSIQUE, Category.TACTIQUE)) }
                MultiChips(Category.MATCH, cats, { it.label }) { c -> cats = if (c in cats) cats - c else cats + c }
                LineChart(Category.MATCH.filter { it in cats }.map { c ->
                    Series(c.label, inPeriod.mapNotNull { m -> m.rating.categoryScore(c)?.let { ChartPoint(m.date.format(DM), it) } }, colors[Category.MATCH.indexOf(c)])
                }, fill = false)
            }
            SectionTitle("Indices FPI")
            FpiCard {
                LineChart(listOf(
                    Series("Progress Index", report.series.map { ChartPoint(it.date.format(DM), it.index) }, FpiColors.Grass),
                    Series("Readiness", s.readinessHistory.filter { period.days == null || it.date.isAfter(today.minusDays(period.days!!)) }.mapNotNull { r -> r.score?.let { ChartPoint(r.date.format(DM), it) } }, Color(0xFF3D7BD9)),
                ), fill = false)
            }
            SectionTitle("Moyennes de la période")
            FpiCard {
                Category.MATCH.forEach { c -> ScoreBar(c.label, inPeriod.mapNotNull { it.rating.categoryScore(c) }.takeIf { it.isNotEmpty() }?.average()) }
                StatLine("Simulations sur la période", inPeriod.size.toString())
                StatLine("Note moyenne", inPeriod.mapNotNull { it.rating.overall }.takeIf { it.isNotEmpty() }?.average()?.let { com.fpi.engine.util.rating10(it) + "/10" } ?: "—")
            }
            if (matches.size >= 2) {
                SectionTitle("Comparer deux simulations")
                FpiCard {
                    Dropdown("Simulation A", matches, a, { "${it.entity.name} (${LocalDate.ofEpochDay(it.entity.dateEpochDay).format(DM)})" }, { a = it })
                    Spacer(Modifier.height(6.dp))
                    Dropdown("Simulation B", matches, b, { "${it.entity.name} (${LocalDate.ofEpochDay(it.entity.dateEpochDay).format(DM)})" }, { b = it })
                    val aa = a; val bb = b
                    if (aa != null && bb != null) {
                        if (aa.rated.match.position.group != bb.rated.match.position.group)
                            InfoBanner("Postes différents (${aa.rated.match.position.label} / ${bb.rated.match.position.label}) : seules les notes de catégorie, normalisées par poste, sont comparables.", BannerKind.WARNING, Modifier.padding(top = 8.dp))
                        Spacer(Modifier.height(8.dp))
                        RadarChart(Category.MATCH.map { it.label }, Category.MATCH.map { bb.rated.rating.categoryScore(it) }, compare = Category.MATCH.map { aa.rated.rating.categoryScore(it) },
                            modifier = Modifier.align(Alignment.CenterHorizontally), size = 230.dp)
                        CompareBars(listOf(Triple("Note générale", aa.rated.rating.overall, bb.rated.rating.overall)) +
                            Category.MATCH.map { Triple(it.label, aa.rated.rating.categoryScore(it), bb.rated.rating.categoryScore(it)) }, "A", "B")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun ProgressIndexScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    var period by remember { mutableStateOf(Period.MONTH) }
    val today = LocalDate.now()
    val report = remember(s, period) { ProgressIndexEngine.report(s.history, s.profile.position(), s.ctx.goals, today, period) }
    val periodLabel = when (period) {
        Period.WEEK -> "les 7 derniers jours"; Period.MONTH -> "les 30 derniers jours"; Period.QUARTER -> "les 3 derniers mois"
        Period.HALF_YEAR -> "les 6 derniers mois"; Period.YEAR -> "les 12 derniers mois"; Period.ALL -> "l'ensemble de ton historique"
    }
    val cur = report.current
    Scaffold(topBar = { FpiTopBar("FPI Progress Index", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(cur?.index, size = 140.dp, stroke = 13.dp, label = "PROGRESS INDEX", textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f), color = FpiColors.Grass)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Score précédent", color = FpiColors.Light, style = MaterialTheme.typography.labelMedium)
                        Text(report.previous?.index?.let { com.fpi.engine.util.rating10(it) } ?: "—", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text("Sur 30 jours", color = FpiColors.Light, style = MaterialTheme.typography.labelMedium); DeltaChip(report.delta30, onDark = true)
                        Spacer(Modifier.height(4.dp))
                        Text("Sur 3 mois", color = FpiColors.Light, style = MaterialTheme.typography.labelMedium); DeltaChip(report.delta90, onDark = true)
                        if (report.delta30 == null && report.delta90 == null) Text("Historique insuffisant", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Fiabilité ${cur?.reliability?.let { fmt(it, 0) } ?: "—"} % · ${cur?.matchCount ?: 0} simulation(s)", color = FpiColors.Light, style = MaterialTheme.typography.bodySmall)
            }
            ChoiceChips(Period.entries, period, { it.label }) { period = it }
            SectionTitle("Courbe de progression")
            FpiCard { LineChart(listOf(Series("Indice", report.series.map { ChartPoint(it.date.format(DM), it.index) }, FpiColors.Grass))) }
            SectionTitle("Interprétation IA")
            FpiCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.AutoAwesome, null, tint = FpiColors.Primary); Spacer(Modifier.width(8.dp))
                    Text(InsightEngine.progressNarrative(report, periodLabel))
                }
                report.notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted) }
            }
            SectionTitle("Composantes de l'indice")
            FpiCard {
                cur?.components?.forEach { (k, v) ->
                    val label = Category.entries.firstOrNull { it.name == k }?.label ?: if (k == ProgressIndexEngine.GOALS_KEY) "Atteinte des objectifs" else k
                    ScoreBar(label, v)
                } ?: Text("Aucune donnée.")
            }
            listOf(Trend.IMPROVING to "Compétences en amélioration", Trend.STAGNANT to "Compétences stagnantes", Trend.REGRESSING to "Compétences en régression").forEach { (t, title) ->
                val list = report.skills.filter { it.trend == t }
                SectionTitle("$title (${list.size})")
                FpiCard {
                    if (list.isEmpty()) Text(if (report.skills.isEmpty()) "Au moins 2 simulations par période sont nécessaires pour comparer." else "Aucune.", color = FpiColors.Muted, style = MaterialTheme.typography.bodySmall)
                    list.forEach { st ->
                        StatLine(st.metric.label, "${com.fpi.engine.util.rating10(st.before)} → ${com.fpi.engine.util.rating10(st.after)} (${com.fpi.engine.util.signed10(st.delta)})",
                            when (t) { Trend.IMPROVING -> FpiColors.Positive; Trend.REGRESSING -> FpiColors.Negative; else -> FpiColors.Neutral })
                    }
                }
            }
            TextButton(onClick = { nav.navigate(Routes.METHODOLOGY) }) { Text("Comment l'indice est-il calculé ?") }
            Spacer(Modifier.height(16.dp))
        }
    }
}
