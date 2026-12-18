package com.fpi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.Codec
import com.fpi.app.data.MatchUi
import com.fpi.app.data.db.MatchEntity
import com.fpi.app.data.position
import com.fpi.app.data.levelEnum
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.model.*
import com.fpi.engine.rating.Severity
import com.fpi.engine.rating.StatsValidator
import com.fpi.engine.util.fmt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

val DATE_FR: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

// ---------------------------------------------------------------- Liste « Mes matchs »

/** Génération de plusieurs matchs simulés d'un coup (statistiques cohérentes + heatmap de déplacements). */
class BatchSimulationViewModel(private val c: AppContainer) : ViewModel() {
    var running by mutableStateOf(false); private set
    var progress by mutableStateOf(0); private set
    var lastCount by mutableStateOf<Int?>(null)

    /** [difficulty] null = difficulté variée d'un match à l'autre. Le dernier match est daté d'aujourd'hui. */
    fun run(count: Int, position: Position, difficulty: MatchDifficulty?, minutes: Int, spacingDays: Int) = viewModelScope.launch {
        if (running) return@launch
        running = true; progress = 0
        val level = c.repo.getProfile()?.levelEnum() ?: Level.AMATEUR
        val rnd = kotlin.random.Random(System.nanoTime())
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        for (i in 0 until count) {
            val date = today.minusDays(spacingDays.toLong() * (count - 1 - i))
            val diff = difficulty ?: rnd.nextDouble().let { r ->
                when { r < 0.25 -> MatchDifficulty.EASY; r < 0.65 -> MatchDifficulty.BALANCED; r < 0.9 -> MatchDifficulty.HARD; else -> MatchDifficulty.VERY_HARD }
            }
            val stats = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.fpi.engine.simulator.MatchStatsGenerator.generate(position, level, diff, minutes, rnd.nextLong())
            }
            c.repo.saveMatch(MatchEntity(
                name = "Simulation auto — ${date.format(DATE_FR)}", dateEpochDay = date.toEpochDay(), opponent = "Adversaire fictif",
                position = position.name, minutes = minutes, difficulty = diff.name, tacticalContext = null,
                comment = "Match généré automatiquement (données simulées).", stats = Codec.encodeStats(stats), heatmapId = null,
                createdAtMillis = now + i,
            ))
            progress = i + 1
        }
        lastCount = count
        running = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchSimulationDialog(container: AppContainer, vm: BatchSimulationViewModel, onDismiss: () -> Unit) {
    val profile by container.repo.profile.collectAsStateWithLifecycle(null)
    var count by remember { mutableStateOf(5) }
    var position by remember(profile) { mutableStateOf(profile?.position() ?: Position.CENTRAL_MID) }
    var difficulty by remember { mutableStateOf<MatchDifficulty?>(null) }
    var minutes by remember { mutableStateOf(90) }
    var spacing by remember { mutableStateOf(7) }
    AlertDialog(
        onDismissRequest = { if (!vm.running) onDismiss() },
        icon = { Icon(Icons.Default.DynamicFeed, null) },
        title = { Text("Simuler plusieurs matchs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (vm.running) {
                    Text("Simulation en cours : ${vm.progress} / $count", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { vm.progress / count.toFloat() }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text("Chaque match reçoit des statistiques fictives cohérentes et sa heatmap de déplacements simulés, selon ton niveau.",
                        style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                    Spacer(Modifier.height(8.dp))
                    Stepper("Nombre de matchs", count, { count = (it ?: 1).coerceIn(1, 30) }, max = 30)
                    Spacer(Modifier.height(6.dp))
                    Dropdown("Poste occupé", Position.entries, position, { it.label }, { p -> p?.let { position = it } })
                    Spacer(Modifier.height(8.dp))
                    Text("Difficulté", style = MaterialTheme.typography.labelMedium)
                    ChoiceChips(listOf<MatchDifficulty?>(null) + MatchDifficulty.entries, difficulty, { it?.label ?: "Variée" }) { difficulty = it }
                    Spacer(Modifier.height(6.dp))
                    Stepper("Durée de jeu (min)", minutes, { minutes = (it ?: 90).coerceIn(10, 120) }, max = 120)
                    Stepper("Jours entre deux matchs", spacing, { spacing = (it ?: 7).coerceIn(1, 30) }, max = 30)
                    Text("Le dernier match est daté d'aujourd'hui, les précédents tous les $spacing jour(s) avant.",
                        style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                }
            }
        },
        confirmButton = {
            if (!vm.running) Button(onClick = { vm.run(count, position, difficulty, minutes, spacing) }) {
                Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Simuler $count match${if (count > 1) "s" else ""}")
            }
        },
        dismissButton = { if (!vm.running) TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
fun MatchesScreen(container: AppContainer, nav: NavHostController) {
    val matches by container.repo.matches.collectAsStateWithLifecycle(emptyList())
    val batch = fpiViewModel { BatchSimulationViewModel(container) }
    var showBatch by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(batch.lastCount) {
        batch.lastCount?.let { n ->
            showBatch = false
            snackbar.showSnackbar("$n match${if (n > 1) "s" else ""} simulé${if (n > 1) "s" else ""} et analysé${if (n > 1) "s" else ""}.")
            batch.lastCount = null
        }
    }
    Scaffold(
        topBar = { FpiTopBar("Mes matchs") },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExtendedFloatingActionButton(onClick = { showBatch = true }, containerColor = FpiColors.Light, contentColor = FpiColors.Deep,
                    icon = { Icon(Icons.Default.DynamicFeed, null) }, text = { Text("Simuler plusieurs matchs") })
                ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.matchEdit()) }, containerColor = FpiColors.Primary, contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, null) }, text = { Text("Nouveau match simulé") })
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        if (showBatch) BatchSimulationDialog(container, batch) { showBatch = false }
        if (matches.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.SportsSoccer, "Aucun match simulé", "Crée un match fictif et renseigne les statistiques que tu souhaites analyser, ou simule plusieurs matchs d'un coup.",
                    "Créer mon premier match") { nav.navigate(Routes.matchEdit()) }
            }
        } else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 170.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                InfoBanner("${matches.size} simulation(s). Chaque note est recalculée avec la même méthode pour garantir des comparaisons cohérentes.")
            }
            items(matches, key = { it.entity.id }) { m -> MatchRow(m) { nav.navigate(Routes.matchReport(m.entity.id)) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchRow(m: MatchUi, onClick: () -> Unit) {
    val r = m.rated.rating
    FpiCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(r.overall, size = 58.dp, stroke = 6.dp, outOf10 = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.entity.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text("${LocalDate.ofEpochDay(m.entity.dateEpochDay).format(DATE_FR)} · ${m.rated.match.position.short}${m.entity.opponent?.let { " · vs $it" } ?: ""} · ${m.entity.minutes ?: "?"} min",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SimulatedBadge("Simulé")
                    Pill("Fiabilité ${fmt(r.reliability, 0)} %", FpiColors.forScore(r.reliability))
                }
            }
            Icon(Icons.Default.ChevronRight, null, tint = FpiColors.Muted)
        }
    }
}

// ---------------------------------------------------------------- Éditeur de match

class MatchEditorViewModel(private val c: AppContainer, private val id: Long?) : ViewModel() {
    var name by mutableStateOf("")
    var date by mutableStateOf(LocalDate.now())
    var opponent by mutableStateOf("")
    var position by mutableStateOf(Position.CENTRAL_MID)
    var minutes by mutableStateOf<Int?>(90)
    var difficulty by mutableStateOf(MatchDifficulty.BALANCED)
    var tactical by mutableStateOf("")
    var comment by mutableStateOf("")
    var heatmapId by mutableStateOf<Long?>(null)
    val stats = mutableStateMapOf<StatKey, Double>()
    var loaded by mutableStateOf(false); private set
    private var createdAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            val existing = id?.let { c.repo.getMatch(it) }
            if (existing != null) {
                name = existing.name; date = LocalDate.ofEpochDay(existing.dateEpochDay); opponent = existing.opponent.orEmpty()
                position = Codec.enumOr(existing.position, Position.CENTRAL_MID); minutes = existing.minutes
                difficulty = Codec.enumOr(existing.difficulty, MatchDifficulty.BALANCED); tactical = existing.tacticalContext.orEmpty()
                comment = existing.comment.orEmpty(); heatmapId = existing.heatmapId; stats.putAll(Codec.decodeStats(existing.stats))
                createdAt = existing.createdAtMillis
            } else {
                c.repo.getProfile()?.let { position = it.position() }
                name = "Simulation du ${LocalDate.now().format(DATE_FR)}"
            }
            loaded = true
        }
    }

    fun set(k: StatKey, v: Double?) { if (v == null) stats.remove(k) else stats[k] = v }

    /** Incrémenté à chaque génération automatique pour rafraîchir les champs texte. */
    var generation by mutableStateOf(0); private set
    val autoGenerated get() = generation > 0

    /** Remplit toutes les statistiques du poste avec un match fictif cohérent (niveau du profil, difficulté et durée choisies). */
    fun autoFill() = viewModelScope.launch {
        val level = c.repo.getProfile()?.levelEnum() ?: com.fpi.engine.model.Level.AMATEUR
        val generated = com.fpi.engine.simulator.MatchStatsGenerator.generate(position, level, difficulty, minutes)
        stats.clear(); stats.putAll(generated)
        generation++
    }

    val issues get() = StatsValidator.validate(stats.toMap(), minutes)

    fun save(onSaved: (Long) -> Unit) = viewModelScope.launch {
        if (StatsValidator.hasBlockingErrors(issues) || name.isBlank()) return@launch
        val e = MatchEntity(
            id = id ?: 0, name = name.trim(), dateEpochDay = date.toEpochDay(), opponent = opponent.trim().ifBlank { null },
            position = position.name, minutes = minutes, difficulty = difficulty.name, tacticalContext = tactical.trim().ifBlank { null },
            comment = comment.trim().ifBlank { null }, stats = Codec.encodeStats(stats.toMap()), heatmapId = heatmapId, createdAtMillis = createdAt,
        )
        onSaved(c.repo.saveMatch(e))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchEditorScreen(container: AppContainer, nav: NavHostController, id: Long?) {
    val vm = fpiViewModel(key = "match-$id") { MatchEditorViewModel(container, id) }
    if (!vm.loaded) return
    val heatmaps by container.repo.heatmaps.collectAsStateWithLifecycle(emptyList())
    var showDate by remember { mutableStateOf(false) }
    val issues = vm.issues
    val blocking = StatsValidator.hasBlockingErrors(issues)
    val relevantGroups = StatGroup.entries.filter { it != StatGroup.GARDIEN || vm.position == Position.GOALKEEPER }
    val totalFields = relevantGroups.sumOf { StatKey.byGroup(it).size }
    val filled = vm.stats.keys.count { it.group in relevantGroups }

    Scaffold(
        topBar = { FpiTopBar(if (id == null) "Nouveau match simulé" else "Modifier la simulation", onBack = { nav.popBackStack() }) },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = Color.White) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$filled / $totalFields statistiques renseignées", style = MaterialTheme.typography.labelMedium)
                        Text(when {
                            blocking -> "Corrige les incohérences pour enregistrer"
                            vm.autoGenerated -> "Match fictif généré automatiquement"
                            else -> "Les données manquantes ne sont jamais inventées"
                        },
                            style = MaterialTheme.typography.bodySmall, color = if (blocking) FpiColors.Negative else FpiColors.Muted)
                    }
                    Button(onClick = { vm.save { newId -> nav.popBackStack(); nav.navigate(Routes.matchReport(newId)) } }, enabled = !blocking && vm.name.isNotBlank()) {
                        Icon(Icons.Default.Check, null); Spacer(Modifier.width(6.dp)); Text("Analyser")
                    }
                }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner("Match fictif : toutes les valeurs saisies sont des données simulées, elles ne représentent pas une mesure réelle.")
            FpiCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = FpiColors.Primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Simulation automatique", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(4.dp))
                Text("Génère d'un coup toutes les statistiques d'un match fictif cohérent, selon ton niveau et le poste, la durée et la difficulté réglés ci-dessous. Tu peux ensuite ajuster chaque valeur.",
                    style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(8.dp))
                if (!vm.autoGenerated) {
                    Button(onClick = { vm.autoFill() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Remplir toutes les statistiques")
                    }
                } else {
                    OutlinedButton(onClick = { vm.autoFill() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Simuler un autre match")
                    }
                    Text("Statistiques générées automatiquement (données simulées).", style = MaterialTheme.typography.labelMedium, color = FpiColors.Primary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            SectionTitle("Informations du match")
            FpiCard {
                OutlinedTextField(vm.name, { vm.name = it.take(60) }, label = { Text("Nom de la simulation *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showDate = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(6.dp)); Text(vm.date.format(DATE_FR)) }
                    OutlinedTextField(vm.opponent, { vm.opponent = it.take(40) }, label = { Text("Adversaire fictif") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Dropdown("Poste occupé", Position.entries, vm.position, { it.label }, { p -> p?.let { vm.position = it } })
                Spacer(Modifier.height(8.dp))
                LabeledSlider("Durée de jeu", vm.minutes?.toFloat(), { vm.minutes = it?.toInt() }, 1f..120f, steps = 0, format = { "${it.toInt()} min" })
                Text("Niveau de difficulté", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                ChoiceChips(MatchDifficulty.entries, vm.difficulty, { it.label }) { vm.difficulty = it }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(vm.tactical, { vm.tactical = it.take(120) }, label = { Text("Contexte tactique (facultatif)") }, placeholder = { Text("Ex. : 4-3-3, bloc haut") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(vm.comment, { vm.comment = it.take(400) }, label = { Text("Commentaire personnel") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (heatmaps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Dropdown("Heatmap simulée associée", heatmaps, heatmaps.firstOrNull { it.id == vm.heatmapId }, { it.name }, { h -> vm.heatmapId = h?.id }, allowNone = true)
                }
            }
            relevantGroups.forEach { g -> StatGroupCard(g, vm, issues) }
            val errors = issues.filter { it.severity == Severity.ERROR }
            val warnings = issues.filter { it.severity == Severity.WARNING }
            errors.forEach { InfoBanner(it.message, BannerKind.DANGER) }
            warnings.forEach { InfoBanner(it.message, BannerKind.WARNING) }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = vm.date.toEpochDay() * 86_400_000L)
        DatePickerDialog(onDismissRequest = { showDate = false }, confirmButton = {
            TextButton(onClick = { st.selectedDateMillis?.let { vm.date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }; showDate = false }) { Text("Valider") }
        }) { DatePicker(st) }
    }
}

@Composable
private fun StatGroupCard(g: StatGroup, vm: MatchEditorViewModel, issues: List<com.fpi.engine.rating.ValidationIssue>) {
    var open by remember { mutableStateOf(g == StatGroup.TECHNIQUE) }
    val keys = StatKey.byGroup(g)
    val filled = keys.count { it in vm.stats }
    FpiCard(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(g.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Pill("$filled/${keys.size}", if (filled == 0) FpiColors.Neutral else FpiColors.Primary)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                if (g == StatGroup.PHYSIQUE) Text("Valeurs simulées ou estimées par toi : FPI n'utilise ni GPS ni capteur.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                keys.forEach { k ->
                    val err = issues.any { it.severity == Severity.ERROR && k in it.keys }
                    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(if (err) FpiColors.Negative.copy(alpha = 0.08f) else Color.Transparent)) {
                        when (k.input) {
                            InputType.COUNT -> Stepper(k.label, vm.stats[k]?.toInt(), { v -> vm.set(k, v?.toDouble()) }, max = k.max.toInt())
                            InputType.DECIMAL -> DecimalField(k, vm)
                            InputType.SCALE10 -> LabeledSlider(k.label, vm.stats[k]?.toFloat(), { v -> vm.set(k, v?.let { Math.round(it).toDouble() }) }, 0f..10f, steps = 9, format = { "${it.toInt()}/10" })
                        }
                    }
                    autoRatio(k, vm)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = FpiColors.Primary, modifier = Modifier.padding(bottom = 4.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DecimalField(k: StatKey, vm: MatchEditorViewModel) {
    var text by remember(k, vm.generation) { mutableStateOf(vm.stats[k]?.let { fmt(it, 2) } ?: "") }
    OutlinedTextField(
        text, { v ->
            text = v.replace('.', ',').filter { it.isDigit() || it == ',' }.take(5)
            vm.set(k, text.replace(',', '.').toDoubleOrNull())
        },
        label = { Text("${k.label} (${k.unit})") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = { if (text.isBlank()) Text("Non renseigné") }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
}

/** Calculs automatiques de pourcentage affichés sous les champs. */
private fun autoRatio(k: StatKey, vm: MatchEditorViewModel): String? {
    // Pas de pourcentage affiché tant que la saisie est incohérente (réussis > tentés).
    fun pct(a: StatKey, b: Double?) = vm.stats[a]?.let { n -> b?.takeIf { it > 0 && n <= it }?.let { "→ ${fmt(n / it * 100)} %" } }
    return when (k) {
        StatKey.PASSES_ATTEMPTED -> pct(StatKey.PASSES_COMPLETED, vm.stats[StatKey.PASSES_ATTEMPTED])?.let { "Passes réussies $it" }
        StatKey.DRIBBLES_ATTEMPTED -> pct(StatKey.DRIBBLES_COMPLETED, vm.stats[StatKey.DRIBBLES_ATTEMPTED])?.let { "Dribbles réussis $it" }
        StatKey.DUELS_LOST -> vm.stats[StatKey.DUELS_WON]?.let { w -> vm.stats[StatKey.DUELS_LOST]?.let { l -> pct(StatKey.DUELS_WON, w + l)?.let { "Duels gagnés $it" } } }
        StatKey.SHOTS_OFF_TARGET -> vm.stats[StatKey.SHOTS_ON_TARGET]?.let { on -> vm.stats[StatKey.SHOTS_OFF_TARGET]?.let { off -> pct(StatKey.SHOTS_ON_TARGET, on + off)?.let { "Tirs cadrés $it" } } }
        StatKey.SHOTS_FACED_ON_TARGET -> pct(StatKey.SAVES, vm.stats[StatKey.SHOTS_FACED_ON_TARGET])?.let { "Arrêts $it" }
        else -> null
    }
}
