package com.fpi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.goTab
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.assistant.AssistantContext
import com.fpi.engine.assistant.AssistantEngine
import com.fpi.engine.training.ExerciseCatalog
import com.fpi.engine.training.SessionType
import com.fpi.engine.util.fmt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

fun DayOfWeek.fr(): String = getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.uppercase() }

@Composable
fun DashboardScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val days by container.repo.programDays.collectAsStateWithLifecycle(emptyList())
    val items by container.repo.programItems.collectAsStateWithLifecycle(emptyList())
    val s = snap
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // En-tête
        Column(Modifier.fillMaxWidth().background(FpiColors.HeroGradient).statusBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FpiLogo(size = 40.dp)
                Spacer(Modifier.width(10.dp))
                FpiWordmark(modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                if (s != null) Box(Modifier.clickable { nav.goTab(Routes.PROFILE) }) { ProfilePhoto(s.profile.photoPath, 40.dp, s.profile.displayName) }
            }
            Spacer(Modifier.height(18.dp))
            val hello = when (LocalTime.now().hour) { in 5..11 -> "Bonjour"; in 12..17 -> "Bon après-midi"; else -> "Bonsoir" }
            Text("$hello ${s?.profile?.displayName?.substringBefore(' ') ?: ""} 👋", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Text(s?.let { "${it.ctx.position.label} · ${it.ctx.level.label}" } ?: "", color = FpiColors.Light, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IndexTile("FPI PROGRESS INDEX", s?.progress?.current?.index, s?.progress?.delta30, "30 j", Modifier.weight(1f)) { nav.navigate(Routes.PROGRESS_INDEX) }
                IndexTile("FPI PHYSICAL READINESS", s?.readinessToday?.score, s?.readinessToday?.deviationFromBaseline, "vs 14 j", Modifier.weight(1f),
                    emptyText = "Saisie du jour") { nav.navigate(Routes.READINESS) }
            }
            Spacer(Modifier.height(6.dp))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s == null) return@Column
            val last = s.latest
            if (last == null) {
                FpiCard {
                    EmptyState(Icons.Default.SportsSoccer, "Simule ton premier match", "Renseigne tes statistiques : FPI calcule ta note, identifie tes lacunes et te propose un programme.",
                        "Créer un match simulé") { nav.navigate(Routes.matchEdit()) }
                }
            } else {
                FpiCard(onClick = { nav.navigate(Routes.matchReport(last.match.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreRing(last.rating.overall, size = 84.dp, stroke = 9.dp, label = "FPI RATING", outOf10 = true)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Dernier match simulé", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Spacer(Modifier.width(6.dp)); SimulatedBadge("Simulé")
                            }
                            Text("${last.match.position.label} · ${last.date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(s.latestAnalysis?.summary?.substringBefore(". ") ?: "", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, maxLines = 2)
                            Spacer(Modifier.height(4.dp))
                            DeltaChip(s.latestAnalysis?.overallEvolution, outOf10 = true)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = FpiColors.Muted)
                    }
                }
                s.latestAnalysis?.let { a ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MiniInsight("Point fort", a.strengths.firstOrNull()?.metric?.label ?: "—", Icons.Default.TrendingUp, FpiColors.Positive, Modifier.weight(1f))
                        MiniInsight("Axe d'amélioration", a.weaknesses.firstOrNull()?.metric?.label ?: "—", Icons.Default.TrackChanges, FpiColors.Warning, Modifier.weight(1f))
                    }
                    FpiCard(onClick = { nav.goTab(Routes.ANALYSIS) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = FpiColors.Primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Dernière analyse IA", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Pill("Fiabilité ${last.rating.reliabilityLevel.label.lowercase()}")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(a.summary, style = MaterialTheme.typography.bodyMedium, color = FpiColors.Anthracite)
                    }
                }
            }
            // Prochain entraînement
            val today = LocalDate.now().dayOfWeek
            val next = (0..6).map { today.plus(it.toLong()) }.firstNotNullOfOrNull { d ->
                days.firstOrNull { it.day == d.name }?.takeIf { it.type !in listOf(SessionType.REPOS.name, SessionType.MATCH.name) }?.let { d to it }
            }
            FpiCard(onClick = { nav.goTab(Routes.TRAINING) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.EventAvailable)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Prochain entraînement", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted)
                        if (next == null) Text("Aucun programme : génère ton programme personnalisé", style = MaterialTheme.typography.titleSmall)
                        else {
                            val (d, pd) = next
                            val type = SessionType.entries.firstOrNull { it.name == pd.type }
                            Text("${if (d == today) "Aujourd'hui" else d.fr()} · ${type?.label ?: ""}", style = MaterialTheme.typography.titleSmall)
                            val ex = items.filter { it.day == d.name }.mapNotNull { ExerciseCatalog.byId(it.exerciseId) }
                            Text("${ex.size} exercice(s) · ${ex.sumOf { it.durationMin }} min", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                        }
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = FpiColors.Muted)
                }
            }
            // Objectif hebdomadaire
            val objective = remember(s) { AssistantEngine.weeklyObjective(AssistantContext(s.ctx, s.history, s.progress, s.readinessToday, null)) }
            FpiCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Default.Flag)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Objectif de la semaine", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted)
                        Text(objective ?: "Simule un match pour obtenir un objectif hebdomadaire personnalisé.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SectionTitle("Accès rapides")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Nouveau match", Icons.Default.AddCircle, Modifier.weight(1f)) { nav.navigate(Routes.matchEdit()) }
                QuickTile("Nutrition", Icons.Default.Restaurant, Modifier.weight(1f)) { nav.navigate(Routes.NUTRITION) }
                QuickTile("Heatmap", Icons.Default.GridOn, Modifier.weight(1f)) { nav.navigate(Routes.HEATMAPS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Simulateur", Icons.Default.Tune, Modifier.weight(1f)) { nav.navigate(Routes.SIMULATOR) }
                QuickTile("Passeport", Icons.Default.Badge, Modifier.weight(1f)) { nav.navigate(Routes.PASSPORT) }
                QuickTile("Progression", Icons.Default.ShowChart, Modifier.weight(1f)) { nav.navigate(Routes.PROGRESS) }
            }
            Text("Toutes les données FPI sont saisies manuellement ou simulées. Aucune performance réelle n'est mesurée.",
                style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
        }
    }
}

@Composable
private fun IndexTile(title: String, value: Double?, delta: Double?, deltaLabel: String, modifier: Modifier, emptyText: String = "Pas de donnée", onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = FpiColors.Light, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        ScoreRing(value, size = 104.dp, stroke = 10.dp, textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f),
            color = if (value == null) FpiColors.Neutral else FpiColors.Grass, label = if (value == null) emptyText else null)
        Spacer(Modifier.height(6.dp))
        if (delta != null) Row(verticalAlignment = Alignment.CenterVertically) { DeltaChip(delta, onDark = true); Spacer(Modifier.width(4.dp)); Text(deltaLabel, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall) }
        else Text(" ", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MiniInsight(title: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    FpiCard(modifier, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2)
    }
}

@Composable
fun IconBadge(icon: ImageVector, color: Color = FpiColors.Primary) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color) }
}

@Composable
fun QuickTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(FpiColors.Surface).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(FpiColors.GrassGradient), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, color = FpiColors.Deep)
    }
}
