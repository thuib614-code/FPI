package com.fpi.app.ui.components

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.MaterialTheme
import com.fpi.engine.heatmap.HeatZone
import com.fpi.engine.heatmap.HeatmapEngine

/**
 * Rendu du terrain et de la cartographie thermique simulée, partagé entre l'écran (Compose)
 * et les exports PDF (android.graphics.Canvas).
 */
object PitchRenderer {
    const val RATIO = 105f / 68f

    private fun ramp(v: Double): Int {
        // vert clair → jaune → orange → rouge ; fondu progressif entre 2 % et 12 % pour des bords doux.
        if (v < 0.02) return 0
        if (v < 0.12) {
            val a = (((v - 0.02) / 0.10) * 133).toInt().coerceIn(0, 133)
            return (a shl 24) or 0x9BE3A8
        }
        val stops = listOf(0.12 to 0xFF9BE3A8.toInt(), 0.35 to 0xFFF4E04D.toInt(), 0.65 to 0xFFF39A2B.toInt(), 1.0 to 0xFFE0342B.toInt())
        for (i in 1 until stops.size) {
            val (p1, c1) = stops[i - 1]; val (p2, c2) = stops[i]
            if (v <= p2) {
                val t = ((v - p1) / (p2 - p1)).toFloat()
                fun ch(sh: Int) = (((c1 shr sh) and 0xFF) + (((c2 shr sh) and 0xFF) - ((c1 shr sh) and 0xFF)) * t).toInt()
                val alpha = (120 + 110 * v).toInt().coerceAtMost(225)
                return (alpha shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
            }
        }
        return 0xE1E0342B.toInt()
    }

    fun draw(canvas: android.graphics.Canvas, r: RectF, zones: List<HeatZone>, showMarkers: Boolean, density: Array<DoubleArray>? = null, attackArrow: Boolean = true) {
        val w = r.width(); val h = r.height()
        val grass = Paint().apply { isAntiAlias = true }
        // Bandes de tonte
        val stripes = 10
        for (i in 0 until stripes) {
            grass.color = if (i % 2 == 0) 0xFF2F8F4E.toInt() else 0xFF2A8247.toInt()
            canvas.drawRect(r.left + w * i / stripes, r.top, r.left + w * (i + 1) / stripes, r.bottom, grass)
        }
        // Heatmap
        val g = density ?: HeatmapEngine.density(zones)
        val rows = g.size; val cols = if (rows > 0) g[0].size else 0
        if (rows > 0 && cols > 0) {
            // Grille rendue dans une petite image puis agrandie avec filtrage bilinéaire : rendu lissé, sans effet « pixels ».
            val px = IntArray(rows * cols) { i -> ramp(g[i / cols][i % cols]) }
            val small = android.graphics.Bitmap.createBitmap(px, cols, rows, android.graphics.Bitmap.Config.ARGB_8888)
            canvas.drawBitmap(small, null, r, Paint().apply { isFilterBitmap = true; isAntiAlias = true })
            small.recycle()
        }
        // Lignes
        val line = Paint().apply { color = 0xE6FFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = (w / 260f).coerceAtLeast(1.5f); isAntiAlias = true }
        val m = w * 0.015f
        val f = RectF(r.left + m, r.top + m, r.right - m, r.bottom - m)
        val fw = f.width(); val fh = f.height()
        canvas.drawRect(f, line)
        canvas.drawLine(f.centerX(), f.top, f.centerX(), f.bottom, line)
        canvas.drawCircle(f.centerX(), f.centerY(), fw * 9.15f / 105f, line)
        val dot = Paint(line).apply { style = Paint.Style.FILL }
        canvas.drawCircle(f.centerX(), f.centerY(), line.strokeWidth * 1.4f, dot)
        val boxW = fw * 16.5f / 105f; val boxH = fh * 40.3f / 68f
        val sixW = fw * 5.5f / 105f; val sixH = fh * 18.32f / 68f
        val goalH = fh * 7.32f / 68f; val goalD = fw * 1.6f / 105f
        for (left in listOf(true, false)) {
            val x0 = if (left) f.left else f.right
            val dir = if (left) 1 else -1
            canvas.drawRect(RectF(minOf(x0, x0 + dir * boxW), f.centerY() - boxH / 2, maxOf(x0, x0 + dir * boxW), f.centerY() + boxH / 2), line)
            canvas.drawRect(RectF(minOf(x0, x0 + dir * sixW), f.centerY() - sixH / 2, maxOf(x0, x0 + dir * sixW), f.centerY() + sixH / 2), line)
            canvas.drawCircle(x0 + dir * fw * 11f / 105f, f.centerY(), line.strokeWidth * 1.4f, dot)
            canvas.drawRect(RectF(minOf(x0, x0 - dir * goalD), f.centerY() - goalH / 2, maxOf(x0, x0 - dir * goalD), f.centerY() + goalH / 2), line)
            val arcR = fw * 9.15f / 105f
            val cx = x0 + dir * fw * 11f / 105f
            val start = if (left) -53f else 127f
            canvas.drawArc(RectF(cx - arcR, f.centerY() - arcR, cx + arcR, f.centerY() + arcR), start, 106f, false, line)
        }
        if (attackArrow) {
            val arrow = Paint(line).apply { strokeWidth = line.strokeWidth * 1.3f; color = 0xB3FFFFFF.toInt() }
            val y = f.top + fh * 0.06f; val x1 = f.centerX() - fw * 0.06f; val x2 = f.centerX() + fw * 0.06f
            canvas.drawLine(x1, y, x2, y, arrow)
            canvas.drawLine(x2, y, x2 - fw * 0.015f, y - fh * 0.02f, arrow)
            canvas.drawLine(x2, y, x2 - fw * 0.015f, y + fh * 0.02f, arrow)
        }
        if (showMarkers) {
            val mk = Paint().apply { isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = line.strokeWidth; color = 0xFFFFFFFF.toInt() }
            val txt = Paint().apply { isAntiAlias = true; color = 0xFF123D2B.toInt(); textSize = w / 40f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            val fill = Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt() }
            zones.forEach { z ->
                val cx = r.left + (z.x * w).toFloat(); val cy = r.top + (z.y * h).toFloat()
                canvas.drawCircle(cx, cy, w / 55f, fill); canvas.drawCircle(cx, cy, w / 55f, mk)
                canvas.drawText(z.intensity.toString(), cx, cy + txt.textSize / 3, txt)
            }
        }
    }

    fun bitmap(zones: List<HeatZone>, widthPx: Int = 1050): android.graphics.Bitmap {
        val h = (widthPx / RATIO).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(widthPx, h, android.graphics.Bitmap.Config.ARGB_8888)
        draw(android.graphics.Canvas(bmp), RectF(0f, 0f, widthPx.toFloat(), h.toFloat()), zones, showMarkers = false)
        return bmp
    }
}

/** Terrain interactif : [onTap] reçoit des coordonnées normalisées (x vers le but adverse, y depuis la touche gauche). */
@Composable
fun PitchHeatmap(zones: List<HeatZone>, modifier: Modifier = Modifier, showMarkers: Boolean = true, onTap: ((Double, Double) -> Unit)? = null) {
    val density = remember(zones) { HeatmapEngine.density(zones) }
    var m = modifier.fillMaxWidth().aspectRatio(PitchRenderer.RATIO).clip(MaterialTheme.shapes.medium)
        .semantics { contentDescription = "Terrain de football vu du dessus avec cartographie thermique simulée, ${zones.size} zone(s)" }
    if (onTap != null) m = m.pointerInput(onTap) {
        detectTapGestures { o -> onTap((o.x / size.width).toDouble().coerceIn(0.0, 1.0), (o.y / size.height).toDouble().coerceIn(0.0, 1.0)) }
    }
    Canvas(m) {
        PitchRenderer.draw(drawContext.canvas.nativeCanvas, RectF(0f, 0f, size.width, size.height), zones, showMarkers, density)
    }
}
