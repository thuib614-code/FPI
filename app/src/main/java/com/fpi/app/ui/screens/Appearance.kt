package com.fpi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.ui.components.*
import com.fpi.app.ui.theme.FpiColors
import com.fpi.app.ui.theme.ThemeColor
import com.fpi.app.ui.theme.ThemePreset
import kotlinx.coroutines.launch

/** Personnalisation de toutes les couleurs de l'application (stockées localement). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(container: AppContainer, nav: NavHostController) {
    val custom by container.settings.themeColors.collectAsStateWithLifecycle(emptyMap())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<ThemeColor?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(topBar = { FpiTopBar("Couleurs de l'application", onBack = { nav.popBackStack() }) }, containerColor = FpiColors.Grey) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner("Touche une couleur pour la modifier : toute l'application change immédiatement. Tes choix sont enregistrés sur ton téléphone.")

            // Aperçu
            HeroCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("APERÇU", color = FpiColors.Light, style = MaterialTheme.typography.labelSmall)
                        Text("Match simulé", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { DeltaChip(6.0, onDark = true); SimulatedBadge("Simulé") }
                    }
                    ScoreRing(72.0, size = 84.dp, stroke = 8.dp, textColor = Color.White, trackColor = Color.White.copy(alpha = 0.15f))
                }
            }
            FpiCard {
                Text("Carte d'exemple", style = MaterialTheme.typography.titleSmall)
                Text("Texte secondaire et légendes", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(6.dp))
                ScoreBar("Technique", 78.0); ScoreBar("Tactique", 58.0); ScoreBar("Défensif", 40.0); ScoreBar("Offensif", 22.0)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {}) { Text("Bouton") }
                    OutlinedButton(onClick = {}) { Text("Secondaire") }
                }
            }

            SectionTitle("Thèmes prêts à l'emploi")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePreset.entries.forEach { preset ->
                    val active = custom == preset.colors.filter { (c, v) -> v != c.default }
                    PresetChip(preset, active) { scope.launch { container.settings.setThemeColors(preset.colors) } }
                }
            }

            SectionTitle("Toutes les couleurs")
            FpiCard(padding = 6.dp) {
                ThemeColor.entries.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = FpiColors.Line)
                    Row(Modifier.fillMaxWidth().clickable { editing = c }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Swatch(FpiColors.get(c), 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.label, style = MaterialTheme.typography.titleSmall)
                            Text(c.description, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                        }
                        if (c in custom) Pill("Modifiée", FpiColors.Primary)
                        Icon(Icons.Default.Edit, "Modifier", tint = FpiColors.Muted, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                    }
                }
            }
            OutlinedButton(onClick = { confirmReset = true }, enabled = custom.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Restore, null); Spacer(Modifier.width(6.dp)); Text("Revenir aux couleurs FPI d'origine")
            }
            Text("Les rapports PDF gardent la charte FPI d'origine pour rester lisibles à l'impression.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            Spacer(Modifier.height(12.dp))
        }
    }

    editing?.let { c ->
        ColorPickerDialog(c, FpiColors.get(c), onDismiss = { editing = null },
            onReset = { scope.launch { container.settings.setThemeColor(c, null) }; editing = null },
            onPick = { col -> scope.launch { container.settings.setThemeColor(c, col.toArgb().toLong() and 0xFFFFFFFFL) }; editing = null })
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Revenir aux couleurs d'origine ?") },
        text = { Text("Toutes tes couleurs personnalisées seront remplacées par la charte FPI.") },
        confirmButton = { TextButton(onClick = { scope.launch { container.settings.setThemeColors(emptyMap()) }; confirmReset = false }) { Text("Réinitialiser") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
    )
}

@Composable
private fun PresetChip(preset: ThemePreset, active: Boolean, onClick: () -> Unit) {
    fun col(c: ThemeColor) = Color(preset.colors[c] ?: c.default)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(FpiColors.Surface)
            .border(if (active) 2.dp else 1.dp, if (active) FpiColors.Primary else FpiColors.Line, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            listOf(ThemeColor.DEEP, ThemeColor.PRIMARY, ThemeColor.ACCENT, ThemeColor.LIGHT).forEach { Swatch(col(it), 18.dp) }
        }
        Spacer(Modifier.width(8.dp))
        Text(preset.label, style = MaterialTheme.typography.labelLarge, color = FpiColors.Anthracite)
        if (active) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.Check, null, tint = FpiColors.Primary, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun Swatch(color: Color, size: androidx.compose.ui.unit.Dp, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.size(size).clip(CircleShape).background(color)
            .border(if (selected) 3.dp else 1.dp, if (selected) FpiColors.Anthracite else Color.Black.copy(alpha = 0.12f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    )
}

private val QUICK_COLORS = listOf(
    0xFF123D2B, 0xFF16834A, 0xFF35A85B, 0xFFC9F0D5, 0xFF0F2E4D, 0xFF1565C0, 0xFF2E8BEA, 0xFFCFE4FB,
    0xFF4A1016, 0xFFC62828, 0xFFE5484D, 0xFFFBD5D7, 0xFF2D1550, 0xFF6A35C2, 0xFF8E5BE8, 0xFFE4D7FB,
    0xFF4A2508, 0xFFD9661A, 0xFFF08A35, 0xFFFDE0C8, 0xFFC9A227, 0xFFF1DE9C, 0xFF00897B, 0xFFB2EBE2,
    0xFF000000, 0xFF202923, 0xFF5E6B64, 0xFF9AA5A0, 0xFFE1E8E3, 0xFFF3F6F4, 0xFFFAFAFA, 0xFFFFFFFF,
).map { Color(it) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPickerDialog(target: ThemeColor, initial: Color, onDismiss: () -> Unit, onReset: () -> Unit, onPick: (Color) -> Unit) {
    val hsv0 = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv0[0]) }
    var s by remember { mutableFloatStateOf(hsv0[1]) }
    var v by remember { mutableFloatStateOf(hsv0[2]) }
    val current = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    var hex by remember { mutableStateOf(toHex(initial)) }
    fun setColor(c: Color) {
        val a = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), a)
        h = a[0]; s = a[1]; v = a[2]; hex = toHex(c)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(target.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(target.description, style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 56.dp, height = 40.dp).clip(RoundedCornerShape(10.dp)).background(initial).border(1.dp, Color.Black.copy(alpha = 0.12f), RoundedCornerShape(10.dp)))
                    Icon(Icons.Default.ArrowForward, null, tint = FpiColors.Muted, modifier = Modifier.padding(horizontal = 6.dp))
                    Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(current).border(1.dp, Color.Black.copy(alpha = 0.12f), RoundedCornerShape(10.dp)))
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QUICK_COLORS.forEach { c -> Swatch(c, 28.dp, selected = toHex(c) == toHex(current)) { setColor(c) } }
                }
                Spacer(Modifier.height(10.dp))
                GradientSlider("Teinte", h, 0f..360f, Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) })) { h = it; hex = toHex(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) }
                GradientSlider("Intensité", s, 0f..1f, Brush.horizontalGradient(listOf(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 0f, v))), Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, v)))))) { s = it; hex = toHex(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) }
                GradientSlider("Luminosité", v, 0f..1f, Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, 1f)))))) { v = it; hex = toHex(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) }
                OutlinedTextField(hex, { t ->
                    hex = t.uppercase().filter { it.isLetterOrDigit() || it == '#' }.take(7)
                    parseHex(hex)?.let { c -> val a = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), a); h = a[0]; s = a[1]; v = a[2] }
                }, label = { Text("Code couleur (ex. #16834A)") }, singleLine = true, isError = parseHex(hex) == null, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = onReset) { Icon(Icons.Default.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Couleur d'origine") }
            }
        },
        confirmButton = { Button(onClick = { onPick(current) }) { Text("Appliquer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun GradientSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, brush: Brush, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(10.dp).clip(RoundedCornerShape(50)).background(brush))
        Slider(value, onChange, valueRange = range, colors = SliderDefaults.colors(
            thumbColor = Color.White, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
    }
}

private fun toHex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

private fun parseHex(s: String): Color? {
    val t = s.removePrefix("#")
    if (t.length != 6) return null
    return t.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
}
