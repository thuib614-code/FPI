package com.fpi.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.NotificationCategory
import com.fpi.app.data.ageAt
import com.fpi.app.notifications.Reminders
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Metric
import com.fpi.engine.model.MetricKind
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.util.fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ProfileHubScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val s = snap
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(FpiColors.HeroGradient).statusBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfilePhoto(s?.profile?.photoPath, 88.dp, s?.profile?.displayName.orEmpty())
            Spacer(Modifier.height(10.dp))
            Text(s?.profile?.displayName ?: "", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(s?.let { "${it.ctx.position.label} · ${it.ctx.level.label}${it.age?.let { a -> " · $a ans" } ?: ""}" } ?: "", color = FpiColors.Light)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { nav.navigate(Routes.PROFILE_EDIT) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                Icon(Icons.Default.Edit, null); Spacer(Modifier.width(6.dp)); Text("Modifier mon profil")
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("Indices FPI")
            MenuRow(Icons.Default.Insights, "FPI Progress Index", "Progression globale sur le long terme") { nav.navigate(Routes.PROGRESS_INDEX) }
            MenuRow(Icons.Default.MonitorHeart, "FPI Physical Readiness", "Disponibilité physique du jour") { nav.navigate(Routes.READINESS) }
            MenuRow(Icons.Default.GridOn, "FPI Player Heatmap", "Cartographie thermique simulée") { nav.navigate(Routes.HEATMAPS) }
            MenuRow(Icons.Default.Badge, "FPI Player Passport", "Ton dossier sportif et export PDF") { nav.navigate(Routes.PASSPORT) }
            SectionTitle("Performance")
            MenuRow(Icons.Default.ShowChart, "Progression", "Historique, filtres et comparaison de simulations") { nav.navigate(Routes.PROGRESS) }
            MenuRow(Icons.Default.Tune, "Simulateur de performance", "Projections théoriques d'amélioration") { nav.navigate(Routes.SIMULATOR) }
            MenuRow(Icons.Default.Flag, "Objectifs", "Objectifs chiffrés personnels") { nav.navigate(Routes.GOALS) }
            MenuRow(Icons.Default.MenuBook, "Bibliothèque d'exercices", "Fiches détaillées, favoris") { nav.navigate(Routes.LIBRARY) }
            SectionTitle("Santé et hygiène de vie")
            MenuRow(Icons.Default.Restaurant, "Nutrition", "Repas adaptés à tes objectifs") { nav.navigate(Routes.NUTRITION) }
            MenuRow(Icons.Default.NoFood, "Allergènes", "Allergies et intolérances déclarées") { nav.navigate(Routes.ALLERGENS) }
            MenuRow(Icons.Default.Spa, "Récupération", "Sommeil, fatigue, mobilité, repos") { nav.navigate(Routes.RECOVERY) }
            SectionTitle("Application")
            MenuRow(Icons.Default.Palette, "Couleurs de l'application", "Thèmes et personnalisation de chaque couleur") { nav.navigate(Routes.APPEARANCE) }
            MenuRow(Icons.Default.Settings, "Paramètres", "Notifications, IA, données personnelles") { nav.navigate(Routes.SETTINGS) }
            MenuRow(Icons.Default.Functions, "Méthodologie des calculs", "Formules transparentes et documentées") { nav.navigate(Routes.METHODOLOGY) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    FpiCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            Icon(Icons.Default.ChevronRight, null, tint = FpiColors.Muted)
        }
    }
}

// ---------------------------------------------------------------- Objectifs

@Composable
fun GoalsScreen(container: AppContainer, nav: NavHostController) {
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val scope = rememberCoroutineScope()
    var metric by remember { mutableStateOf<Metric?>(null) }
    var target by remember { mutableStateOf("") }
    val statuses = remember(s) { ProgressIndexEngine.evaluateGoals(s.ctx.goals, s.history) }
    val metrics = Metric.entries.filter { it.relevanceFor(s.ctx.position.group) > 0 }
    Scaffold(topBar = { FpiTopBar("Objectifs", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Un objectif est atteint quand la moyenne de tes 3 dernières simulations renseignant l'indicateur atteint la cible. Les objectifs pèsent 10 % du FPI Progress Index, selon leur taux d'atteinte (100 % si atteint, 0 % si tu es à 70 % de la cible ou moins).")
            s.profile.objectives?.let { FpiCard { Text("Tes objectifs déclarés", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted); Text(it) } }
            statuses.forEach { st ->
                FpiCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (st.achieved) Icons.Default.CheckCircle else Icons.Default.Flag, null, tint = if (st.achieved) FpiColors.Positive else FpiColors.Warning)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.goal.metric.label, style = MaterialTheme.typography.titleSmall)
                            Text("Cible ${if (st.goal.metric.inverted) "≤" else "≥"} ${InsightEngine.valueText(st.goal.metric, st.goal.target)} · actuel ${st.current?.let { InsightEngine.valueText(st.goal.metric, it) } ?: "non renseigné"} (${st.samples} simulation(s))",
                                style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                        }
                        IconButton(onClick = { scope.launch { container.repo.deleteGoal(st.goal.id) } }) { Icon(Icons.Default.Delete, "Supprimer l'objectif") }
                    }
                }
            }
            SectionTitle("Nouvel objectif")
            FpiCard {
                Dropdown("Indicateur", metrics, metric, { it.label }, { metric = it })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(target, { target = it.replace(',', '.').filter { c -> c.isDigit() || c == '.' }.take(6) },
                    label = { Text("Valeur cible" + (metric?.let { m -> if (m.kind == MetricKind.RATIO) " (%)" else if (m.kind == MetricKind.SCALE10) " (/10)" else if (m.unit.isNotBlank()) " (${m.unit})" else "" } ?: "")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    val m = metric; val t = target.toDoubleOrNull()
                    // Les évaluations /10 sont stockées sur 100 en interne (7 → 70).
                    if (m != null && t != null) scope.launch { container.repo.addGoal(m, if (m.kind == MetricKind.SCALE10) (t * 10).coerceAtMost(100.0) else t, null); target = ""; metric = null }
                }, enabled = metric != null && target.toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth()) { Text("Ajouter l'objectif") }
            }
        }
    }
}

// ---------------------------------------------------------------- Paramètres

@Composable
fun SettingsScreen(container: AppContainer, nav: NavHostController) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val st = settings ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    Scaffold(topBar = { FpiTopBar("Paramètres", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Apparence")
            MenuRow(Icons.Default.Palette, "Couleurs de l'application", "Thèmes prêts à l'emploi ou chaque couleur au choix") { nav.navigate(Routes.APPEARANCE) }
            SectionTitle("Notifications intelligentes")
            FpiCard {
                Text("Au maximum une notification par jour, uniquement pour les catégories activées.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                NotificationCategory.entries.forEach { cat ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(cat.label, style = MaterialTheme.typography.titleSmall); Text(cat.description, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted) }
                        Switch(st.notifications[cat] == true, { v ->
                            if (v && android.os.Build.VERSION.SDK_INT >= 33) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            scope.launch { container.settings.setNotification(cat, v) }
                        })
                    }
                }
                TextButton(onClick = { Reminders.runNow(context) }) { Text("Tester un rappel maintenant") }
            }
            SectionTitle("Intelligence artificielle")
            FpiCard {
                Text("L'assistant FPI fonctionne entièrement sur ton appareil, sans connexion Internet ni serveur : aucune donnée ne quitte le téléphone. Il interprète uniquement les valeurs calculées par le moteur FPI à partir de tes saisies et simulations.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            SectionTitle("Données personnelles (RGPD)")
            FpiCard {
                Text("Tes données sont stockées uniquement sur cet appareil, exclues des sauvegardes cloud, et ne sont jamais transmises à un club ou un entraîneur.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    scope.launch {
                        val json = container.repo.exportJson()
                        val uri = withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                            val f = File(dir, "FPI_export_donnees.json"); f.writeText(json)
                            androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
                        }
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, "Exporter mes données"))
                    }
                }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp)); Text("Exporter toutes mes données (JSON)") }
                Spacer(Modifier.height(6.dp))
                Button(onClick = { confirmDelete = true }, colors = ButtonDefaults.buttonColors(containerColor = FpiColors.Negative), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.DeleteForever, null); Spacer(Modifier.width(6.dp)); Text("Supprimer mon compte et mes données")
                }
            }
            SectionTitle("À propos")
            FpiCard {
                StatLine("Version", "1.0.0")
                Text("FPI fonctionne exclusivement à partir de statistiques saisies manuellement et de simulations. Aucune fonctionnalité de GPS, géolocalisation, vidéo, caméra, capteur ou montre connectée n'est utilisée ni prévue.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Text("Les indicateurs physiques et de disponibilité sont informatifs : ils ne constituent ni un diagnostic médical ni une certification d'aptitude.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, modifier = Modifier.padding(top = 6.dp))
                TextButton(onClick = { nav.navigate(Routes.METHODOLOGY) }) { Text("Méthodologie des calculs") }
            }
            if (com.fpi.app.BuildConfig.DEBUG) {
                SectionTitle("Développement (debug uniquement)")
                FpiCard {
                    OutlinedButton(onClick = { scope.launch { com.fpi.app.data.DemoData.seed(container.repo) } }, modifier = Modifier.fillMaxWidth()) { Text("Charger un jeu de démonstration") }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Tout supprimer ?") },
        text = { Text("Profil, simulations, allergies, récupération, heatmaps, programmes et conversation seront définitivement effacés de cet appareil. Cette action est irréversible.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    withContext(Dispatchers.IO) { container.repo.deleteEverything(container.settings) }
                    nav.navigate(Routes.WELCOME) { popUpTo(0) }
                }
            }) { Text("Supprimer définitivement", color = FpiColors.Negative) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
    )
}

// ---------------------------------------------------------------- Méthodologie

@Composable
fun MethodologyScreen(nav: NavHostController) {
    Scaffold(topBar = { FpiTopBar("Méthodologie FPI", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Tous les calculs sont déterministes et réalisés par le moteur statistique FPI. L'IA interprète ces résultats, elle ne les calcule pas.")
            Method("FPI Match Rating (note sur 10)", listOf(
                "1. Indicateurs dérivés : ratios (passes, dribbles, duels, tirs, arrêts) et volumes ramenés à 90 minutes (plancher de 30 minutes pour éviter les extrapolations).",
                "2. Sous-note de chaque indicateur = 10 × (valeur − référentiel faible) / (référentiel excellent − référentiel faible), bornée entre 0 et 10. Indicateurs inversés pour les ballons perdus et les erreurs.",
                "3. Référentiels propres à chaque famille de postes, ajustés au niveau (débutant ×0,60 … professionnel ×1,30) et à la difficulté déclarée du match.",
                "4. Note de catégorie = moyenne pondérée des sous-notes disponibles (pertinence 1 à 3 selon le poste).",
                "5. Note générale = moyenne des catégories disponibles pondérées selon le poste (ex. avant-centre : offensif 45 %, défenseur central : défensif 40 %).",
                "5 bis. Toutes les notes et tous les indices FPI sont exprimés sur 10, avec une décimale.",
                "6. Statistique manquante = ignorée, jamais remplacée par zéro. Elle réduit la fiabilité, pas la note.",
                "7. Fiabilité = part des indicateurs pertinents renseignés × facteur temps de jeu (1 si ≥ 45 min, 0,85 si ≥ 30 min, 0,7 sinon).",
                "8. Régularité = 10 − 2,5 × écart-type des notes générales récentes sur 10 (minimum 3 simulations).",
            ))
            Method("FPI Progress Index (sur 10)", listOf(
                "Niveau lissé par catégorie : moyenne exponentielle des notes (demi-vie 5 simulations), pondérée par la fiabilité de chaque simulation.",
                "Tendance Δ = niveau actuel − niveau d'il y a 30 jours. Composante = niveau + 0,5 × Δ (bornée 0-10) : un joueur stable conserve son niveau, une progression ajoute un bonus.",
                "Indice = moyenne pondérée des composantes disponibles : catégories (pondérations du poste, 80 %), régularité (10 %), taux d'atteinte moyen des objectifs (10 % ; linéaire de 70 % à 100 % de la cible, mêmes objectifs évalués à toutes les dates pour que l'ajout d'un objectif ne fasse pas chuter l'indice).",
                "Fiabilité = min(1, simulations / 8) × fiabilité moyenne des 8 dernières simulations.",
                "Compétences : comparaison des sous-notes moyennes entre deux périodes de même durée (au moins 2 simulations de chaque côté) ; amélioration si > +0,5/10, régression si < −0,5/10.",
            ))
            Method("FPI Physical Readiness (sur 10)", listOf(
                "Composantes normalisées de 0 à 10 : durée du sommeil (cible 8 h, 9 h pour un mineur) 15 %, qualité du sommeil 15 %, fatigue 20 %, douleurs 15 %, motivation 5 %, récupération ressentie 15 %, charge récente 10 %, intensité récente 5 %.",
                "Score = moyenne pondérée des réponses fournies (au moins 30 % du poids requis).",
                "Ajustements : −0,4 pour 1 match sur 72 h, −1 pour 2 matchs ou plus ; fatigue inhabituelle → plafond 4,9/10 ; douleur ≥ 7/10 → plafond 3,9/10 et avis médical.",
                "Niveaux : ≥ 7,5/10 disponibilité élevée · 5,5 à 7,4 modérée · 4 à 5,4 récupération à privilégier · < 4 signaux de fatigue importants.",
                "Comparaison à ta moyenne des 14 derniers jours (au moins 3 saisies). Indicateur informatif, jamais un diagnostic.",
            ))
            Method("FPI Player Heatmap", listOf(
                "Zones saisies sur le terrain (intensité 1 à 3) diffusées par un noyau gaussien sur une grille 60 × 40, normalisée.",
                "Analyse : répartition par tiers et par couloir, présence dans les surfaces, centre de gravité, dispersion (entropie sur 9 zones).",
                "Le centre de gravité est comparé à un repère indicatif du poste ; un profil atypique n'est jamais jugé négatif.",
                "Comparaison de deux configurations : similarité cosinus des grilles et écarts par zone.",
            ))
            Method("Sécurité allergènes", listOf(
                "Contrôle indépendant de l'IA, appliqué avant chaque suggestion de repas.",
                "Ingrédient contenant un allergène déclaré → repas exclu. Traces possibles → exclu si allergie sévère, sinon avertissement.",
                "Composition variable selon le produit → avertissement. Aucun produit n'est jamais présenté comme « sans allergène ».",
            ))
        }
    }
}

@Composable
private fun Method(title: String, lines: List<String>) {
    SectionTitle(title)
    FpiCard { lines.forEach { Bullet(it) } }
}
