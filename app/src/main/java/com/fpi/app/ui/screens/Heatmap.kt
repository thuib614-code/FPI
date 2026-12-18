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
import com.fpi.app.data.Codec
import com.fpi.app.data.db.HeatmapEntity
import com.fpi.app.data.position
import com.fpi.app.data.toConfig
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.heatmap.*
import com.fpi.engine.model.Position
import com.fpi.engine.util.fmt
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun HeatmapListScreen(container: AppContainer, nav: NavHostController) {
    val configs by container.repo.heatmaps.collectAsStateWithLifecycle(emptyList())
    Scaffold(
        topBar = { FpiTopBar("FPI Player Heatmap", onBack = { nav.popBackStack() }) { if (configs.size >= 2) IconButton(onClick = { nav.navigate(Routes.HEATMAP_COMPARE) }) { Icon(Icons.Default.CompareArrows, "Comparer") } } },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.heatmapEdit()) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Nouvelle configuration") }, containerColor = FpiColors.Primary, contentColor = Color.White) },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Cartographie thermique SIMULÉE à partir de zones que tu sélectionnes : ce n'est jamais une mesure réelle de tes déplacements.")
            if (configs.isNotEmpty()) SectionTitle("Mes configurations")
            configs.forEach { c ->
                FpiCard(onClick = { nav.navigate(Routes.heatmapEdit(c.id)) }, padding = 10.dp) {
                    PitchHeatmap(c.zones, showMarkers = false)
                    Spacer(Modifier.height(6.dp))
                    Text(c.name, style = MaterialTheme.typography.titleSmall)
                    Text("${c.position.label} · ${c.situation.label} · ${c.phase.label} · ${c.zones.size} zone(s)", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                }
            }
            if (configs.size >= 2) OutlinedButton(onClick = { nav.navigate(Routes.HEATMAP_COMPARE) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CompareArrows, null); Spacer(Modifier.width(6.dp)); Text("Comparer deux configurations") }
            SectionTitle("Scénarios prédéfinis")
            HeatmapEngine.PRESETS.forEachIndexed { i, p ->
                FpiCard(onClick = { nav.navigate(Routes.heatmapEdit(null, i)) }, padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(120.dp)) { PitchHeatmap(p.zones, showMarkers = false) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { Text(p.title, style = MaterialTheme.typography.titleSmall); Text(p.description, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted) }
                    }
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
}

class HeatmapEditorViewModel(private val c: AppContainer, private val id: Long?, preset: Int) : ViewModel() {
    var name by mutableStateOf("Ma heatmap simulée")
    var position by mutableStateOf(Position.CENTRAL_MID)
    var situation by mutableStateOf(TacticalSituation.BALANCED)
    var phase by mutableStateOf(HeatPhase.FULL)
    val zones = mutableStateListOf<HeatZone>()
    var intensity by mutableIntStateOf(2)
    var selected by mutableStateOf<Int?>(null)
    private var createdAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            val e = id?.let { c.repo.getHeatmap(it) }
            if (e != null) {
                val cfg = e.toConfig(); name = cfg.name; position = cfg.position; situation = cfg.situation; phase = cfg.phase; zones.addAll(cfg.zones); createdAt = e.createdAtMillis
            } else if (preset in HeatmapEngine.PRESETS.indices) {
                val p = HeatmapEngine.PRESETS[preset]; name = p.title; position = p.position; situation = p.situation; zones.addAll(p.zones)
            } else c.repo.getProfile()?.let { position = it.position() }
        }
    }

    fun tap(x: Double, y: Double) {
        val near = zones.indexOfFirst { hypot((it.x - x) * 1.54, it.y - y) < 0.06 }
        if (near >= 0) { selected = if (selected == near) null else near; return }
        zones.add(HeatZone(x, y, intensity)); selected = zones.lastIndex
    }

    fun setSelectedIntensity(i: Int) { intensity = i; selected?.let { idx -> zones[idx] = zones[idx].copy(intensity = i) } }
    fun deleteSelected() { selected?.let { zones.removeAt(it) }; selected = null }

    val config get() = HeatmapConfig(id ?: 0, name, position, situation, phase, zones.toList())

    fun save(done: () -> Unit) = viewModelScope.launch {
        c.repo.saveHeatmap(HeatmapEntity(id ?: 0, name.ifBlank { "Heatmap" }, position.name, situation.name, phase.name, Codec.encodeZones(zones), createdAt))
        done()
    }

    fun delete(done: () -> Unit) = viewModelScope.launch { id?.let { c.repo.deleteHeatmap(it) }; done() }
}

@Composable
fun HeatmapEditorScreen(container: AppContainer, nav: NavHostController, id: Long?, preset: Int) {
    val vm = fpiViewModel(key = "hm-$id-$preset") { HeatmapEditorViewModel(container, id, preset) }
    val analysis = remember(vm.zones.toList(), vm.position, vm.situation) { HeatmapEngine.analyze(vm.config) }
    Scaffold(
        topBar = {
            FpiTopBar(if (id == null) "Nouvelle heatmap" else "Modifier la heatmap", onBack = { nav.popBackStack() }) {
                if (id != null) IconButton(onClick = { vm.delete { nav.popBackStack() } }) { Icon(Icons.Default.Delete, "Supprimer") }
            }
        },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FpiCard(padding = 10.dp) {
                Text("Touche le terrain pour ajouter une zone d'activité. Touche une zone existante pour la sélectionner. Attaque vers la droite →", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(6.dp))
                PitchHeatmap(vm.zones.toList(), onTap = vm::tap)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (vm.selected != null) "Zone sélectionnée :" else "Intensité :", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(8.dp))
                    ChoiceChips(listOf(1, 2, 3), vm.selected?.let { vm.zones.getOrNull(it)?.intensity } ?: vm.intensity, { when (it) { 1 -> "Faible"; 2 -> "Modérée"; else -> "Forte" } }) { vm.setSelectedIntensity(it) }
                }
                Row {
                    if (vm.selected != null) TextButton(onClick = vm::deleteSelected) { Icon(Icons.Default.Delete, null); Text("Supprimer la zone") }
                    if (vm.zones.isNotEmpty()) TextButton(onClick = { vm.zones.clear(); vm.selected = null }) { Text("Tout effacer") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Legend("Faible", Color(0xFF9BE3A8)); Legend("Modérée", Color(0xFFF4E04D)); Legend("Importante", Color(0xFFF39A2B)); Legend("Très importante", Color(0xFFE0342B))
                }
            }
            FpiCard {
                OutlinedTextField(vm.name, { vm.name = it.take(50) }, label = { Text("Nom de la configuration") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Dropdown("Poste", Position.entries, vm.position, { it.label }, { p -> p?.let { vm.position = it } })
                Spacer(Modifier.height(6.dp))
                Text("Situation tactique", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(TacticalSituation.entries, vm.situation, { it.label }) { vm.situation = it }
                Text("Période simulée", style = MaterialTheme.typography.labelMedium)
                ChoiceChips(HeatPhase.entries, vm.phase, { it.label }) { vm.phase = it }
            }
            analysis?.let { a -> HeatmapAnalysisCard(a) }
            Button(onClick = { vm.save { nav.popBackStack() } }, enabled = vm.zones.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Enregistrer la configuration") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun HeatmapAnalysisCard(a: HeatmapAnalysis) {
    SectionTitle("Interprétation IA")
    FpiCard {
        StatLine("Tiers défensif / médian / offensif", "${fmt(a.thirds.first, 0)} / ${fmt(a.thirds.second, 0)} / ${fmt(a.thirds.third, 0)} %")
        StatLine("Couloir gauche / axe / droit", "${fmt(a.lanes.first, 0)} / ${fmt(a.lanes.second, 0)} / ${fmt(a.lanes.third, 0)} %")
        StatLine("Surface adverse", "${fmt(a.opponentBox)} %")
        StatLine("Dispersion (0 = localisée, 1 = étalée)", fmt(a.spread, 2))
        Spacer(Modifier.height(6.dp))
        a.observations.forEach { Bullet(it) }
        Bullet(a.roleComment, FpiColors.Primary)
        Text("Cette lecture ne juge pas un positionnement comme bon ou mauvais : elle décrit la répartition simulée au regard du poste et du scénario.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
    }
}

@Composable
fun HeatmapCompareScreen(container: AppContainer, nav: NavHostController) {
    val configs by container.repo.heatmaps.collectAsStateWithLifecycle(emptyList())
    var a by remember { mutableStateOf<HeatmapConfig?>(null) }
    var b by remember { mutableStateOf<HeatmapConfig?>(null) }
    LaunchedEffect(configs) { if (a == null && configs.size >= 2) { a = configs[1]; b = configs[0] } }
    val cmp = remember(a, b) { if (a != null && b != null) HeatmapEngine.compare(a!!, b!!) else null }
    Scaffold(topBar = { FpiTopBar("Comparer des heatmaps", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Compare deux scénarios, deux simulations, la 1re et la 2e mi-temps simulées ou plusieurs configurations tactiques.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            Dropdown("Configuration A", configs, a, { "${it.name} · ${it.phase.label}" }, { a = it })
            a?.let { PitchHeatmap(it.zones, showMarkers = false) }
            Dropdown("Configuration B", configs, b, { "${it.name} · ${it.phase.label}" }, { b = it })
            b?.let { PitchHeatmap(it.zones, showMarkers = false) }
            cmp?.let { c ->
                SectionTitle("Différences")
                FpiCard { c.lines.forEach { Bullet(it) } }
            }
        }
    }
}
