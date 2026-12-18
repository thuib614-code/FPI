package com.fpi.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.util.fmt
import kotlin.math.cos
import kotlin.math.sin

data class ChartPoint(val label: String, val value: Double)
data class Series(val name: String, val points: List<ChartPoint>, val color: Color)

/**
 * Courbe interactive : touche le graphique pour afficher la valeur du point le plus proche.
 * Plusieurs séries partagent le même axe X (index des points).
 */
@Composable
fun LineChart(series: List<Series>, modifier: Modifier = Modifier, height: Dp = 180.dp, yMin: Double = 0.0, yMax: Double = 100.0, fill: Boolean = true) {
    val all = series.flatMap { it.points }
    if (all.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) { Text("Pas encore de données", color = FpiColors.Neutral) }
        return
    }
    var selected by remember(series) { mutableStateOf<Int?>(series.first().points.lastIndex) }
    val anim = remember(series) { Animatable(0f) }
    LaunchedEffect(series) { anim.animateTo(1f, tween(800)) }
    val density = LocalDensity.current
    val maxPts = series.maxOf { it.points.size }
    Column(modifier.semantics { contentDescription = "Graphique : " + series.joinToString { s -> s.name + " " + s.points.joinToString { com.fpi.engine.util.rating10(it.value) } } }) {
        Canvas(
            Modifier.fillMaxWidth().height(height).pointerInput(series) {
                detectTapGestures { o ->
                    val left = 34.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                    if (maxPts <= 1) { selected = 0; return@detectTapGestures }
                    selected = (((o.x - left) / w) * (maxPts - 1)).let { Math.round(it) }.toInt().coerceIn(0, maxPts - 1)
                }
            }
        ) {
            val left = 34.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 22.dp.toPx()
            val w = size.width - left - right; val h = size.height - top - bottom
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.parseColor("#7F8C85"); textSize = with(density) { 10.dp.toPx() }; isAntiAlias = true }
            for (i in 0..4) {
                val v = yMin + (yMax - yMin) * i / 4
                val y = top + h - h * i / 4f
                drawLine(FpiColors.Line, Offset(left, y), Offset(left + w, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawContext.canvas.nativeCanvas.drawText(fmt(v / 10.0, 1), 2f, y + 4.dp.toPx(), paint)
            }
            fun xAt(i: Int) = if (maxPts <= 1) left + w / 2 else left + w * i / (maxPts - 1)
            fun yAt(v: Double) = top + h - (((v - yMin) / (yMax - yMin)).toFloat().coerceIn(0f, 1f) * h * anim.value)
            series.forEach { s ->
                if (s.points.isEmpty()) return@forEach
                val path = Path()
                s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(xAt(i), yAt(p.value)) else path.lineTo(xAt(i), yAt(p.value)) }
                if (fill && series.size == 1 && s.points.size > 1) {
                    val area = Path().apply { addPath(path); lineTo(xAt(s.points.lastIndex), top + h); lineTo(xAt(0), top + h); close() }
                    drawPath(area, Brush.verticalGradient(listOf(s.color.copy(alpha = 0.28f), Color.Transparent), top, top + h))
                }
                drawPath(path, s.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                s.points.forEachIndexed { i, p ->
                    drawCircle(Color.White, 5.dp.toPx(), Offset(xAt(i), yAt(p.value)))
                    drawCircle(s.color, 3.5.dp.toPx(), Offset(xAt(i), yAt(p.value)))
                }
            }
            val step = maxOf(1, maxPts / 5)
            val labels = series.maxBy { it.points.size }.points
            labels.forEachIndexed { i, p -> if (i % step == 0 || i == labels.lastIndex) drawContext.canvas.nativeCanvas.drawText(p.label, xAt(i) - 12.dp.toPx(), size.height - 4.dp.toPx(), paint) }
            selected?.let { sel ->
                if (sel < maxPts) drawLine(FpiColors.Deep.copy(alpha = 0.35f), Offset(xAt(sel), top), Offset(xAt(sel), top + h), 1.5.dp.toPx())
            }
        }
        selected?.let { sel ->
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                series.forEach { s ->
                    s.points.getOrNull(sel)?.let { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(s.color))
                            Spacer(Modifier.width(4.dp))
                            Text("${s.name} · ${p.label} : ${com.fpi.engine.util.n10(p.value)}", style = MaterialTheme.typography.labelMedium, color = FpiColors.Deep)
                        }
                    }
                }
            }
        }
    }
}

/** Radar de compétences (valeurs 0-100). [compare] optionnel en pointillés. */
@Composable
fun RadarChart(labels: List<String>, values: List<Double?>, modifier: Modifier = Modifier, compare: List<Double?>? = null, size: Dp = 240.dp, color: Color = FpiColors.Grass) {
    val anim = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { anim.animateTo(1f, tween(900)) }
    val density = LocalDensity.current
    Canvas(modifier.size(size).semantics { contentDescription = "Radar : " + labels.zip(values).joinToString { "${it.first} ${it.second?.let { v -> com.fpi.engine.util.n10(v) } ?: "n.d."}" } }) {
        val n = labels.size
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2 - 34.dp.toPx()
        fun pt(i: Int, f: Float): Offset { val a = -Math.PI / 2 + 2 * Math.PI * i / n; return Offset(c.x + (r * f * cos(a)).toFloat(), c.y + (r * f * sin(a)).toFloat()) }
        for (ring in 1..4) {
            val p = Path(); for (i in 0 until n) { val o = pt(i, ring / 4f); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }; p.close()
            drawPath(p, FpiColors.Line, style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until n) drawLine(FpiColors.Line, c, pt(i, 1f), 1.dp.toPx())
        fun poly(vals: List<Double?>, col: Color, dashed: Boolean) {
            val p = Path()
            for (i in 0 until n) { val o = pt(i, ((vals.getOrNull(i) ?: 0.0) / 100.0).toFloat() * anim.value); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            p.close()
            if (!dashed) drawPath(p, col.copy(alpha = 0.25f))
            drawPath(p, col, style = Stroke(2.dp.toPx(), pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null))
        }
        compare?.let { poly(it, FpiColors.Deep.copy(alpha = 0.6f), true) }
        poly(values, color, false)
        val paint = android.graphics.Paint().apply { this.color = android.graphics.Color.parseColor("#123D2B"); textSize = with(density) { 11.dp.toPx() }; isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true }
        for (i in 0 until n) {
            val o = pt(i, 1.22f)
            drawContext.canvas.nativeCanvas.drawText(labels[i], o.x, o.y, paint)
            val v = values.getOrNull(i)
            drawContext.canvas.nativeCanvas.drawText(v?.let { com.fpi.engine.util.rating10(it) } ?: "n.d.", o.x, o.y + 13.dp.toPx(), paint.apply { isFakeBoldText = false })
            paint.isFakeBoldText = true
        }
    }
}

/** Comparaison avant / après sur des barres horizontales doubles. */
@Composable
fun CompareBars(items: List<Triple<String, Double?, Double?>>, labelA: String, labelB: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend(labelA, FpiColors.Neutral); Legend(labelB, FpiColors.Grass)
        }
        items.forEach { (label, a, b) ->
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            Bar(a, FpiColors.Neutral); Spacer(Modifier.height(3.dp)); Bar(b, FpiColors.Grass)
        }
    }
}

@Composable
private fun Bar(v: Double?, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(FpiColors.Line)) {
            if (v != null) Box(Modifier.fillMaxWidth((v / 100).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
        }
        Text(v?.let { com.fpi.engine.util.rating10(it) } ?: "n.d.", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(36.dp).padding(start = 6.dp))
    }
}

@Composable
fun Legend(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}
