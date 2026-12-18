package com.fpi.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.util.fmt
import com.fpi.engine.util.signed

/** Logo FPI : écusson vert dégradé, monogramme italique et ligne « gazon ». */
@Composable
fun FpiLogo(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(FpiColors.Grass, FpiColors.Primary, FpiColors.Deep)))
            .semantics { contentDescription = "Logo FPI" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.12f), radius = this.size.minDimension * 0.36f, style = Stroke(this.size.minDimension * 0.03f))
            drawLine(Color.White.copy(alpha = 0.12f), Offset(this.size.width / 2, 0f), Offset(this.size.width / 2, this.size.height), this.size.minDimension * 0.03f)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FPI", color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                fontSize = (size.value * 0.34f).sp, letterSpacing = (-0.5).sp)
            Box(Modifier.width(size * 0.5f).height(size * 0.05f).clip(RoundedCornerShape(50)).background(FpiColors.Light))
        }
    }
}

@Composable
fun FpiWordmark(onDark: Boolean = true, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text("FPI", style = MaterialTheme.typography.headlineMedium, fontStyle = FontStyle.Italic,
            color = if (onDark) Color.White else FpiColors.Deep, fontWeight = FontWeight.Black)
        Text("FOOTBALL PERFORMANCE INTELLIGENCE", style = MaterialTheme.typography.labelSmall,
            color = if (onDark) FpiColors.Light else FpiColors.Primary, fontSize = 8.sp,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FpiTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = FpiColors.Grey, titleContentColor = FpiColors.Deep),
    )
}

@Composable
fun FpiCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .background(FpiColors.Surface)
        .border(1.dp, FpiColors.Line, MaterialTheme.shapes.large)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(padding)
    Column(m, content = content)
}

@Composable
fun HeroCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .background(FpiColors.HeroGradient)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(18.dp)
    Column(m, content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(FpiColors.Grass))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = FpiColors.Deep, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/** Indicateur circulaire animé sur 100. */
@Composable
fun ScoreRing(
    value: Double?,
    size: Dp = 120.dp,
    stroke: Dp = 12.dp,
    label: String? = null,
    color: Color = FpiColors.forScore(value),
    trackColor: Color = FpiColors.Line,
    textColor: Color = FpiColors.Deep,
    max: Double = 100.0,
    /** Affiche la valeur (calculée sur 100) sous forme de note sur 10 : 57 → « 5,7 ». */
    outOf10: Boolean = true,
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(value) { anim.animateTo(((value ?: 0.0) / max).toFloat().coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing)) }
    val shown = value?.let { if (outOf10) com.fpi.engine.util.rating10(it) else fmt(it, 0) }
    Box(Modifier.size(size).semantics { contentDescription = "${label ?: "Score"} ${shown ?: "non disponible"} sur ${if (outOf10) 10 else 100}" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            drawArc(trackColor, 135f, 270f, false, Offset(s / 2, s / 2), arcSize, style = Stroke(s, cap = StrokeCap.Round))
            if (value != null) drawArc(color, 135f, 270f * anim.value, false, Offset(s / 2, s / 2), arcSize, style = Stroke(s, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(shown ?: "—", color = textColor, fontWeight = FontWeight.Black, fontSize = (size.value * (if (outOf10) 0.25f else 0.27f)).sp)
                if (outOf10 && shown != null) Text("/10", color = textColor.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = (size.value * 0.1f).sp,
                    modifier = Modifier.padding(start = 1.dp, bottom = (size.value * 0.04f).dp))
            }
            if (label != null) Text(label, color = textColor.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, fontSize = (size.value * 0.075f).coerceAtLeast(8f).sp, textAlign = TextAlign.Center,
                maxLines = 2, modifier = Modifier.widthIn(max = size * 0.68f))
        }
    }
}

@Composable
fun DeltaChip(delta: Double?, suffix: String = " pts", onDark: Boolean = false, outOf10: Boolean = true) {
    if (delta == null) return
    val c = FpiColors.forDelta(delta)
    Box(Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = if (onDark) 0.3f else 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(if (outOf10) com.fpi.engine.util.signed10(delta) else signed(delta) + suffix, color = if (onDark) Color.White else c, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Pill(text: String, color: Color = FpiColors.Primary, filled: Boolean = false) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (filled) color else color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) { Text(text, color = if (filled) Color.White else color, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) }
}

/** Badge rappelant qu'une donnée est simulée / saisie, jamais mesurée. */
@Composable
fun SimulatedBadge(text: String = "Données simulées") {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(FpiColors.Light).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Science, null, tint = FpiColors.Deep, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = FpiColors.Deep, maxLines = 1, softWrap = false)
    }
}

enum class BannerKind { INFO, WARNING, DANGER }

@Composable
fun InfoBanner(text: String, kind: BannerKind = BannerKind.INFO, modifier: Modifier = Modifier) {
    val (bg, fg, icon) = when (kind) {
        BannerKind.INFO -> Triple(androidx.compose.ui.graphics.lerp(FpiColors.Light, FpiColors.Surface, 0.55f), FpiColors.Deep, Icons.Default.Info)
        BannerKind.WARNING -> Triple(androidx.compose.ui.graphics.lerp(FpiColors.Warning, FpiColors.Surface, 0.85f), androidx.compose.ui.graphics.lerp(FpiColors.Warning, Color.Black, 0.5f), Icons.Default.Warning)
        BannerKind.DANGER -> Triple(androidx.compose.ui.graphics.lerp(FpiColors.Negative, FpiColors.Surface, 0.88f), androidx.compose.ui.graphics.lerp(FpiColors.Negative, Color.Black, 0.45f), Icons.Default.Warning)
    }
    Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(bg).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Stepper(label: String, value: Int?, onChange: (Int?) -> Unit, max: Int = 999, unit: String = "", modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (value == null) Text("Non renseigné", style = MaterialTheme.typography.labelSmall, color = FpiColors.Neutral)
        }
        FilledTonalIconButton(onClick = { onChange(((value ?: 1) - 1).coerceAtLeast(0)) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Remove, "Diminuer $label")
        }
        Text(
            value?.toString() ?: "—", modifier = Modifier.widthIn(min = 44.dp).clickable { if (value != null) onChange(null) },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = if (value == null) FpiColors.Neutral else FpiColors.Deep,
        )
        FilledTonalIconButton(onClick = { onChange(((value ?: -1) + 1).coerceAtMost(max)) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Add, "Augmenter $label")
        }
        if (unit.isNotBlank()) Text(" $unit", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LabeledSlider(
    label: String, value: Float?, onChange: (Float?) -> Unit, range: ClosedFloatingPointRange<Float>, steps: Int = 0,
    format: (Float) -> String = { fmt(it.toDouble()) }, allowClear: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value?.let(format) ?: "Non renseigné", style = MaterialTheme.typography.titleSmall, color = if (value == null) FpiColors.Neutral else FpiColors.Primary)
            if (allowClear && value != null) TextButton(onClick = { onChange(null) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Effacer", style = MaterialTheme.typography.labelSmall) }
        }
        Slider(
            value = value ?: range.start, onValueChange = { onChange(it) }, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = if (value == null) FpiColors.Neutral else FpiColors.Primary,
                activeTrackColor = if (value == null) FpiColors.Line else FpiColors.Grass,
            ),
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(FpiColors.Light), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = FpiColors.Deep, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = FpiColors.Muted, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun StatLine(label: String, value: String, valueColor: Color = FpiColors.Deep) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = FpiColors.Muted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
    }
}

@Composable
fun ScoreBar(label: String, score: Double?, trailing: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(trailing ?: score?.let { com.fpi.engine.util.rating10(it) } ?: "n.d.", style = MaterialTheme.typography.titleSmall, color = FpiColors.forScore(score))
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(FpiColors.Line)) {
            if (score != null) Box(Modifier.fillMaxWidth((score / 100.0).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(FpiColors.forScore(score)))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FpiColors.Primary, selectedLabelColor = Color.White))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MultiChips(options: List<T>, selected: Set<T>, label: (T) -> String, onToggle: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            FilterChip(selected = o in selected, onClick = { onToggle(o) }, label = { Text(label(o)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FpiColors.Primary, selectedLabelColor = Color.White))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Dropdown(label: String, options: List<T>, selected: T?, display: (T) -> String, onSelect: (T?) -> Unit, allowNone: Boolean = false, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected?.let(display) ?: "Aucun", onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowNone) DropdownMenuItem(text = { Text("Aucun") }, onClick = { onSelect(null); expanded = false })
            options.forEach { o -> DropdownMenuItem(text = { Text(display(o)) }, onClick = { onSelect(o); expanded = false }) }
        }
    }
}

@Composable
fun Bullet(text: String, color: Color = FpiColors.Grass) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
