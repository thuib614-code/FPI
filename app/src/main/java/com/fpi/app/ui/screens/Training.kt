package com.fpi.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.fpi.app.data.Codec
import com.fpi.app.data.daysSet
import com.fpi.app.data.equipmentSet
import com.fpi.app.data.db.ProgramItemEntity
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.model.Position
import com.fpi.engine.training.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

class TrainingViewModel(private val c: AppContainer) : ViewModel() {
    var lastNotes by mutableStateOf<List<String>>(emptyList()); private set
    var lastTitle by mutableStateOf<String?>(null); private set

    fun generate() = viewModelScope.launch {
        val s = c.snapshot.value ?: return@launch
        val p = s.profile
        val req = ProgramRequest(
            ctx = s.ctx, weaknesses = InsightEngine.recurringWeaknesses(s.history, s.ctx),
            readinessToday = s.readinessToday?.level, today = LocalDate.now().dayOfWeek,
            matchDay = p.matchDay?.let { d -> DayOfWeek.entries.firstOrNull { it.name == d } },
            availableDays = p.daysSet(), equipment = p.equipmentSet(),
        )
        val prog = ProgramGenerator.generate(req)
        c.repo.saveProgram(prog)
        lastNotes = prog.notes; lastTitle = prog.title
    }

    fun setDayType(day: DayOfWeek, t: SessionType) = viewModelScope.launch { c.repo.setProgramDayType(day, t.name) }
    fun remove(item: ProgramItemEntity) = viewModelScope.launch { c.repo.removeProgramItem(item.id) }
    fun deleteDay(day: DayOfWeek) = viewModelScope.launch { c.repo.deleteProgramDay(day) }
    fun addDay(day: DayOfWeek) = viewModelScope.launch { c.repo.setProgramDayType(day, SessionType.REPOS.name) }
    fun clearProgram() = viewModelScope.launch { c.repo.clearProgram(); lastNotes = emptyList(); lastTitle = null }
    fun done(id: String) = viewModelScope.launch { c.repo.logExercise(id, null, null) }

    fun savePrefs(matchDay: DayOfWeek?, days: Set<DayOfWeek>, equipment: Set<Equipment>) = viewModelScope.launch {
        c.repo.getProfile()?.let { c.repo.saveProfile(it.copy(matchDay = matchDay?.name, availableDays = Codec.encodeSet(days), equipment = Codec.encodeSet(equipment))) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainingScreen(container: AppContainer, nav: NavHostController) {
    val vm = fpiViewModel { TrainingViewModel(container) }
    val days by container.repo.programDays.collectAsStateWithLifecycle(emptyList())
    val items by container.repo.programItems.collectAsStateWithLifecycle(emptyList())
    val log by container.repo.exerciseLog.collectAsStateWithLifecycle(emptyList())
    val snap by container.snapshot.collectAsStateWithLifecycle()
    var editPrefs by remember { mutableStateOf(false) }
    var deleteDay by remember { mutableStateOf<DayOfWeek?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    Scaffold(
        topBar = {
            FpiTopBar("Entraînement") {
                IconButton(onClick = { nav.navigate(Routes.LIBRARY) }) { Icon(Icons.Default.MenuBook, "Bibliothèque") }
                IconButton(onClick = { editPrefs = true }) { Icon(Icons.Default.Tune, "Disponibilités") }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                HeroCard {
                    Text("PROGRAMME PERSONNALISÉ", color = FpiColors.Light, style = MaterialTheme.typography.labelSmall)
                    Text(vm.lastTitle ?: if (days.isEmpty()) "Aucun programme généré" else "Ton programme de la semaine", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    val w = snap?.let { InsightEngine.recurringWeaknesses(it.history, it.ctx) }.orEmpty()
                    Text(if (w.isEmpty()) "Basé sur ton profil (niveau, âge, disponibilités) et ta disponibilité physique du jour."
                    else "Ciblé sur : " + w.take(3).joinToString { it.metric.label.lowercase() } + ".", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = vm::generate, colors = ButtonDefaults.buttonColors(containerColor = FpiColors.Grass)) {
                        Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (days.isEmpty()) "Générer mon programme" else "Régénérer selon mes dernières analyses")
                    }
                }
            }
            if (vm.lastNotes.isNotEmpty()) item { FpiCard { vm.lastNotes.forEach { Bullet(it, FpiColors.Warning) } } }
            snap?.readinessToday?.level?.let { lvl -> item { InfoBanner("FPI Physical Readiness du jour : ${lvl.label}. ${lvl.advice}", if (lvl.ordinal >= 2) BannerKind.WARNING else BannerKind.INFO) } }
            if (days.isNotEmpty()) {
                // Seuls les jours présents dans le planning sont affichés (un jour supprimé disparaît).
                val ordered = DayOfWeek.entries.mapNotNull { d -> days.firstOrNull { it.day == d.name }?.let { d to it } }
                items(ordered, key = { it.first.name }) { (d, pd) ->
                    val type = SessionType.entries.firstOrNull { it.name == pd.type } ?: SessionType.REPOS
                    DayCard(d, type, items.filter { it.day == d.name }, d == today.dayOfWeek, nav, vm,
                        doneToday = log.filter { it.dateEpochDay == today.toEpochDay() }.map { it.exerciseId }.toSet(),
                        onDelete = { deleteDay = d })
                }
                val missing = DayOfWeek.entries.filter { d -> days.none { it.day == d.name } }
                item {
                    FpiCard(padding = 14.dp) {
                        if (missing.isNotEmpty()) {
                            Text("Ajouter un jour au planning", style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                missing.forEach { d -> AssistChip(onClick = { vm.addDay(d) }, label = { Text(d.fr()) }, leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) }) }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        TextButton(onClick = { confirmClear = true }, colors = ButtonDefaults.textButtonColors(contentColor = FpiColors.Negative)) {
                            Icon(Icons.Default.DeleteSweep, null); Spacer(Modifier.width(6.dp)); Text("Supprimer tout le programme")
                        }
                    }
                }
            } else item {
                EmptyState(Icons.Default.FitnessCenter, "Ton planning est vide", "Génère un programme adapté à tes lacunes, ou compose-le depuis la bibliothèque d'exercices.")
            }
            item {
                OutlinedButton(onClick = { nav.navigate(Routes.LIBRARY) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.MenuBook, null); Spacer(Modifier.width(6.dp)); Text("Bibliothèque d'exercices") }
            }
            if (log.isNotEmpty()) {
                item { SectionTitle("Historique des exercices réalisés") }
                items(log.take(10), key = { "log${it.id}" }) { l ->
                    StatLine(ExerciseCatalog.byId(l.exerciseId)?.name ?: l.exerciseId, LocalDate.ofEpochDay(l.dateEpochDay).format(DATE_FR))
                }
            }
        }
    }
    deleteDay?.let { d ->
        val n = items.count { it.day == d.name }
        AlertDialog(
            onDismissRequest = { deleteDay = null },
            title = { Text("Supprimer ${d.fr().lowercase()} ?") },
            text = { Text(if (n > 0) "Ce jour et ses $n exercice(s) seront retirés du planning. Tu pourras le rajouter ensuite (vide)." else "Ce jour sera retiré du planning. Tu pourras le rajouter ensuite.") },
            confirmButton = { TextButton(onClick = { vm.deleteDay(d); deleteDay = null }, colors = ButtonDefaults.textButtonColors(contentColor = FpiColors.Negative)) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { deleteDay = null }) { Text("Annuler") } },
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Supprimer tout le programme ?") },
        text = { Text("Tous les jours et exercices du planning seront supprimés. L'historique des exercices réalisés est conservé.") },
        confirmButton = { TextButton(onClick = { vm.clearProgram(); confirmClear = false }, colors = ButtonDefaults.textButtonColors(contentColor = FpiColors.Negative)) { Text("Tout supprimer") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annuler") } },
    )
    if (editPrefs) snap?.profile?.let { p ->
        var md by remember { mutableStateOf(p.matchDay?.let { d -> DayOfWeek.entries.firstOrNull { it.name == d } }) }
        var avail by remember { mutableStateOf(p.daysSet()) }
        var eq by remember { mutableStateOf(p.equipmentSet()) }
        AlertDialog(
            onDismissRequest = { editPrefs = false },
            title = { Text("Disponibilités et matériel") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Jour de match habituel", style = MaterialTheme.typography.labelMedium)
                    ChoiceChips(listOf<DayOfWeek?>(null) + DayOfWeek.entries, md, { it?.fr()?.take(3) ?: "Aucun" }) { md = it }
                    Spacer(Modifier.height(8.dp))
                    Text("Jours disponibles pour s'entraîner", style = MaterialTheme.typography.labelMedium)
                    MultiChips(DayOfWeek.entries, avail, { it.fr().take(3) }) { d -> avail = if (d in avail) avail - d else avail + d }
                    Spacer(Modifier.height(8.dp))
                    Text("Matériel disponible", style = MaterialTheme.typography.labelMedium)
                    MultiChips(Equipment.entries, eq, { it.label }) { e -> eq = if (e in eq) eq - e else eq + e }
                }
            },
            confirmButton = { TextButton(onClick = { vm.savePrefs(md, avail, eq); editPrefs = false }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { editPrefs = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun DayCard(day: DayOfWeek, type: SessionType, items: List<ProgramItemEntity>, isToday: Boolean, nav: NavHostController, vm: TrainingViewModel, doneToday: Set<String>, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val exercises = items.mapNotNull { i -> ExerciseCatalog.byId(i.exerciseId)?.let { i to it } }
    FpiCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(day.fr(), style = MaterialTheme.typography.titleSmall)
                    if (isToday) { Spacer(Modifier.width(6.dp)); Pill("Aujourd'hui", FpiColors.Primary, filled = true) }
                }
                Text(type.label + if (exercises.isNotEmpty()) " · ${exercises.sumOf { it.second.durationMin }} min" else "", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            Pill("Intensité ${type.intensity.label.lowercase()}", when (type.intensity) { Intensity.HIGH -> FpiColors.Negative; Intensity.MODERATE -> FpiColors.Warning; Intensity.LOW -> FpiColors.Positive })
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Changer le type de séance") }
                DropdownMenu(menu, { menu = false }) {
                    SessionType.entries.forEach { t -> DropdownMenuItem(text = { Text(t.label) }, onClick = { vm.setDayType(day, t); menu = false }) }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Supprimer ce jour", color = FpiColors.Negative) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = FpiColors.Negative) },
                        onClick = { menu = false; onDelete() })
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Delete, "Supprimer ce jour", tint = FpiColors.Neutral, modifier = Modifier.size(20.dp))
            }
        }
        exercises.forEach { (item, e) ->
            Row(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.exercise(e.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (e.id in doneToday) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null,
                    tint = if (e.id in doneToday) FpiColors.Positive else FpiColors.Neutral, modifier = Modifier.size(20.dp).clickable { vm.done(e.id) })
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.bodyMedium)
                    Text(item.why, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, maxLines = 2)
                }
                Text("${e.durationMin}′", style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { vm.remove(item) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.Close, "Retirer", modifier = Modifier.size(16.dp)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Bibliothèque

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(container: AppContainer, nav: NavHostController) {
    val favorites by container.repo.favorites.collectAsStateWithLifecycle(emptySet())
    val snap by container.snapshot.collectAsStateWithLifecycle()
    var cat by remember { mutableStateOf<ExerciseCategory?>(null) }
    var diff by remember { mutableStateOf<Int?>(null) }
    var onlyPosition by remember { mutableStateOf(false) }
    var onlyFav by remember { mutableStateOf(false) }
    var maxDuration by remember { mutableStateOf<Int?>(null) }
    var equipmentOnly by remember { mutableStateOf(false) }
    var skill by remember { mutableStateOf<Skill?>(null) }
    val pos: Position? = snap?.ctx?.position
    val myEquipment = snap?.profile?.equipmentSet() ?: Equipment.entries.toSet()
    val list = ExerciseCatalog.ALL.filter { e ->
        (cat == null || e.category == cat) && (diff == null || e.difficulty == diff) && (!onlyPosition || pos == null || e.suitsPosition(pos.group)) &&
            (!onlyFav || e.id in favorites) && (maxDuration == null || e.durationMin <= maxDuration!!) &&
            (!equipmentOnly || e.equipment.all { it in myEquipment }) && (skill == null || skill in e.skills)
    }
    Scaffold(topBar = { FpiTopBar("Bibliothèque d'exercices", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FpiCard {
                    Text("Catégorie", style = MaterialTheme.typography.labelMedium)
                    ChoiceChips(listOf<ExerciseCategory?>(null) + ExerciseCategory.entries, cat, { it?.label ?: "Toutes" }) { cat = it; skill = null }
                    Text("Difficulté", style = MaterialTheme.typography.labelMedium)
                    ChoiceChips(listOf<Int?>(null, 1, 2, 3), diff, { when (it) { null -> "Toutes"; 1 -> "Accessible"; 2 -> "Intermédiaire"; else -> "Avancé" } }) { diff = it }
                    Text("Durée maximale", style = MaterialTheme.typography.labelMedium)
                    ChoiceChips(listOf<Int?>(null, 10, 15, 20), maxDuration, { it?.let { m -> "≤ $m min" } ?: "Toutes" }) { maxDuration = it }
                    Text("Compétence", style = MaterialTheme.typography.labelMedium)
                    Dropdown("Compétence travaillée", Skill.entries.filter { cat == null || it.category == cat }, skill, { it.label }, { skill = it }, allowNone = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(onlyPosition, { onlyPosition = !onlyPosition }, label = { Text("Mon poste" + (pos?.let { " (${it.short})" } ?: "")) })
                        FilterChip(equipmentOnly, { equipmentOnly = !equipmentOnly }, label = { Text("Mon matériel") })
                        FilterChip(onlyFav, { onlyFav = !onlyFav }, label = { Text("Favoris") }, leadingIcon = { Icon(Icons.Default.Favorite, null, Modifier.size(16.dp)) })
                    }
                }
            }
            item { Text("${list.size} exercice(s)", style = MaterialTheme.typography.labelMedium, color = FpiColors.Muted) }
            items(list, key = { it.id }) { e ->
                FpiCard(onClick = { nav.navigate(Routes.exercise(e.id)) }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(when (e.category) {
                            ExerciseCategory.TECHNIQUE -> Icons.Default.SportsSoccer; ExerciseCategory.PHYSIQUE -> Icons.Default.DirectionsRun
                            ExerciseCategory.TACTIQUE -> Icons.Default.Psychology; ExerciseCategory.MENTAL -> Icons.Default.SelfImprovement; ExerciseCategory.RECUPERATION -> Icons.Default.Spa
                        })
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.titleSmall)
                            Text("${e.category.label} · ${e.durationMin} min · ${e.difficultyLabel} · ${e.skills.first().label}", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                        }
                        if (e.id in favorites) Icon(Icons.Default.Favorite, null, tint = FpiColors.Negative, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(container: AppContainer, nav: NavHostController, id: String) {
    val e = ExerciseCatalog.byId(id) ?: return
    val favorites by container.repo.favorites.collectAsStateWithLifecycle(emptySet())
    val snap by container.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var addDialog by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf(false) }
    val fav = id in favorites
    val reason = snap?.let { s -> InsightEngine.recurringWeaknesses(s.history, s.ctx).firstOrNull { w -> w.skills.any { it in e.skills } } }
    Scaffold(
        topBar = {
            FpiTopBar("Fiche exercice", onBack = { nav.popBackStack() }) {
                IconButton(onClick = { scope.launch { container.repo.toggleFavorite(id, !fav) } }) {
                    Icon(if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (fav) "Retirer des favoris" else "Ajouter aux favoris", tint = if (fav) FpiColors.Negative else FpiColors.Deep)
                }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroCard {
                Text(e.category.label.uppercase(), color = FpiColors.Light, style = MaterialTheme.typography.labelSmall)
                Text(e.name, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(e.objective, color = Color.White.copy(alpha = 0.85f))
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("${e.durationMin} min", FpiColors.Light); Pill(e.difficultyLabel, FpiColors.Light); Pill("Intensité ${e.intensity.label.lowercase()}", FpiColors.Light)
                }
            }
            if (reason != null) InfoBanner("Pourquoi cet exercice ? ${reason.statement} ${reason.interpretation}")
            FpiCard {
                StatLine("Compétences travaillées", e.skills.joinToString { it.label })
                StatLine("Répétitions", e.reps)
                StatLine("Récupération", e.rest)
                StatLine("Matériel", e.equipment.joinToString { it.label }.ifBlank { "Aucun" })
                if (e.positions.isNotEmpty()) StatLine("Postes ciblés", e.positions.joinToString { it.name })
            }
            SectionTitle("Description"); FpiCard { Text(e.description) }
            SectionTitle("Étapes de réalisation")
            FpiCard { e.steps.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 4.dp)) { Text("${i + 1}.", color = FpiColors.Primary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(24.dp)); Text(s) } } }
            SectionTitle("Conseils techniques"); FpiCard { e.tips.forEach { Bullet(it) } }
            SectionTitle("Erreurs à éviter"); FpiCard { e.mistakes.forEach { Bullet(it, FpiColors.Negative) } }
            SectionTitle("Évaluer ta progression"); FpiCard { Text(e.evaluation) }
            InfoBanner("Arrête l'exercice en cas de douleur. Adapte l'intensité à ton FPI Physical Readiness du jour.", BannerKind.WARNING)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { addDialog = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Au programme") }
                OutlinedButton(onClick = { scope.launch { container.repo.logExercise(id, null, null); logged = true } }, enabled = !logged, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Check, null); Spacer(Modifier.width(4.dp)); Text(if (logged) "Enregistré" else "Réalisé")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (addDialog) AlertDialog(
        onDismissRequest = { addDialog = false },
        title = { Text("Ajouter à quel jour ?") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { d ->
                    AssistChip(onClick = {
                        scope.launch { container.repo.addToProgram(d, id, reason?.let { "Ajouté car ${it.statement.replaceFirstChar { c -> c.lowercase() }}" } ?: "Ajouté depuis la bibliothèque.") }
                        addDialog = false
                    }, label = { Text(d.fr()) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { addDialog = false }) { Text("Fermer") } },
    )
}
