package com.fpi.app.pdf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.fpi.app.Snapshot
import com.fpi.app.data.MatchUi
import com.fpi.app.data.ageAt
import com.fpi.app.data.simulatedHeatmap
import com.fpi.app.ui.components.PitchRenderer
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.analysis.MatchAnalysis
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.model.Category
import com.fpi.engine.model.Foot
import com.fpi.engine.model.Level
import com.fpi.engine.model.Position
import com.fpi.engine.model.StatGroup
import com.fpi.engine.model.StatKey
import com.fpi.engine.util.fmt
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Sections sélectionnables du Passeport sportif. */
enum class PassportSection(val label: String) {
    PHOTO("Photo"), IDENTITY("Identité sportive"), INDICES("Indices FPI"), SKILLS("Compétences"),
    HISTORY("Historique et progression"), HEATMAP("Heatmap simulée"), SUMMARY("Bilan IA"),
}

data class PassportExtras(val trainingsLogged: Int, val mental: Double?, val bestStats: List<String>)

/** Mise en page PDF A4 (595 × 842 pt) : rapports au style « dossier de scouting », vert et blanc. */
class PdfExporter(private val context: Context) {
    private val deep = Color.parseColor("#123D2B"); private val primary = Color.parseColor("#16834A")
    private val grass = Color.parseColor("#35A85B"); private val light = Color.parseColor("#C9F0D5")
    private val grey = Color.parseColor("#F3F6F4"); private val anth = Color.parseColor("#202923"); private val muted = Color.parseColor("#5E6B64")
    private val W = 595; private val H = 842; private val M = 36f

    private inner class Writer(val title: String) {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        lateinit var c: Canvas
        var y = 0f
        var pageNo = 0

        fun newPage() {
            page?.let { finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            c = page!!.canvas
            c.drawColor(Color.WHITE)
            // Bandeau
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, Color.parseColor("#1B5A3D"), deep, Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, W.toFloat(), 64f, p)
            drawLogo(M, 14f, 36f)
            text("FPI", M + 46, 34f, 18f, Color.WHITE, bold = true)
            text("FOOTBALL PERFORMANCE INTELLIGENCE", M + 46, 48f, 7f, light, bold = true)
            text(title.uppercase(), W - M, 38f, 11f, Color.WHITE, bold = true, align = Paint.Align.RIGHT)
            y = 88f
        }

        private fun finishPage(pg: PdfDocument.Page) {
            text("Document généré le ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm"))} · Données saisies manuellement ou simulées — aucune mesure réelle.",
                M, H - 22f, 7f, muted)
            text("Page $pageNo", W - M, H - 22f, 7f, muted, align = Paint.Align.RIGHT)
            doc.finishPage(pg)
        }

        fun ensure(h: Float) { if (y + h > H - 48) newPage() }

        fun text(s: String, x: Float, yy: Float, size: Float, color: Int = anth, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
            c.drawText(s, x, yy, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; isFakeBoldText = bold; textAlign = align; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL) })
        }

        fun para(s: String, size: Float = 9.5f, color: Int = anth, x: Float = M, width: Float = W - 2 * M, bold: Boolean = false) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; isFakeBoldText = bold }
            val layout = StaticLayout.Builder.obtain(s, 0, s.length, tp, width.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build()
            ensure(layout.height.toFloat() + 4)
            c.save(); c.translate(x, y); layout.draw(c); c.restore()
            y += layout.height + 4
        }

        fun section(t: String) {
            ensure(34f)
            y += 8
            c.drawRect(M, y, M + 4, y + 14, Paint().apply { color = grass })
            text(t.uppercase(), M + 10, y + 11, 10.5f, deep, bold = true)
            y += 22
        }

        fun bullet(s: String, color: Int = grass) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; this.color = anth }
            val layout = StaticLayout.Builder.obtain(s, 0, s.length, tp, (W - 2 * M - 14).toInt()).setLineSpacing(1.5f, 1f).build()
            ensure(layout.height + 4f)
            c.drawCircle(M + 4, y + 6, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            c.save(); c.translate(M + 14, y); layout.draw(c); c.restore()
            y += layout.height + 4
        }

        fun ring(cx: Float, cy: Float, r: Float, value: Double?, label: String, outOf10: Boolean = true) {
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = r * 0.18f; color = Color.parseColor("#E1E8E3"); strokeCap = Paint.Cap.ROUND }
            val oval = RectF(cx - r, cy - r, cx + r, cy + r)
            c.drawArc(oval, 135f, 270f, false, track)
            if (value != null) c.drawArc(oval, 135f, (270 * value / 100).toFloat(), false, Paint(track).apply { color = scoreColor(value) })
            text(value?.let { if (outOf10) com.fpi.engine.util.rating10(it) else fmt(it, 0) } ?: "—", cx, cy + r * 0.25f, r * (if (outOf10) 0.6f else 0.7f), deep, bold = true, align = Paint.Align.CENTER)
            if (outOf10 && value != null) text("/10", cx, cy + r * 0.62f, r * 0.26f, muted, bold = true, align = Paint.Align.CENTER)
            text(label, cx, cy + r + 14, 7.5f, muted, bold = true, align = Paint.Align.CENTER)
        }

        fun bar(label: String, value: Double?, x: Float, width: Float, trailing: String? = null) {
            ensure(24f)
            text(label, x, y + 9, 9f, anth)
            text(trailing ?: value?.let { com.fpi.engine.util.rating10(it) } ?: "n.d.", x + width, y + 9, 9f, value?.let { scoreColor(it) } ?: muted, bold = true, align = Paint.Align.RIGHT)
            val r = RectF(x, y + 13, x + width, y + 19)
            c.drawRoundRect(r, 3f, 3f, Paint().apply { color = Color.parseColor("#E1E8E3") })
            if (value != null) c.drawRoundRect(RectF(x, y + 13, x + width * (value / 100).toFloat().coerceIn(0f, 1f), y + 19), 3f, 3f, Paint().apply { color = scoreColor(value) })
            y += 26
        }

        fun radar(cx: Float, cy: Float, r: Float, labels: List<String>, values: List<Double?>) {
            val n = labels.size
            fun pt(i: Int, f: Float): PointF { val a = -Math.PI / 2 + 2 * Math.PI * i / n; return PointF(cx + (r * f * Math.cos(a)).toFloat(), cy + (r * f * Math.sin(a)).toFloat()) }
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#E1E8E3"); strokeWidth = 0.8f }
            for (ring in 1..4) { val p = Path(); for (i in 0 until n) { val o = pt(i, ring / 4f); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }; p.close(); c.drawPath(p, line) }
            val poly = Path(); for (i in 0 until n) { val o = pt(i, ((values[i] ?: 0.0) / 100).toFloat()); if (i == 0) poly.moveTo(o.x, o.y) else poly.lineTo(o.x, o.y) }; poly.close()
            c.drawPath(poly, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = grass; alpha = 70 })
            c.drawPath(poly, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = primary; strokeWidth = 1.6f })
            for (i in 0 until n) { val o = pt(i, 1.25f); text(labels[i], o.x, o.y, 7.5f, deep, bold = true, align = Paint.Align.CENTER); text(values[i]?.let { com.fpi.engine.util.rating10(it) } ?: "n.d.", o.x, o.y + 9, 7.5f, muted, align = Paint.Align.CENTER) }
        }

        fun lineChart(x: Float, top: Float, w: Float, h: Float, pts: List<Pair<String, Double>>) {
            val bg = Paint().apply { color = grey }
            c.drawRoundRect(RectF(x, top, x + w, top + h), 6f, 6f, bg)
            // Repères 0 / 5 / 10 (valeurs calculées sur 100)
            val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D5DED8"); strokeWidth = 0.6f }
            listOf(0, 50, 100).forEach { g -> val gy = top + h - 12 - (h - 24) * g / 100f; c.drawLine(x + 22, gy, x + w - 6, gy, gridP); text((g / 10).toString(), x + 4, gy + 3, 6.5f, muted) }
            if (pts.isEmpty()) { text("Pas encore de données", x + w / 2, top + h / 2, 9f, muted, align = Paint.Align.CENTER); return }
            val path = Path()
            pts.forEachIndexed { i, (_, v) ->
                val px = x + 28 + (w - 38) * (if (pts.size == 1) 0.5f else i / (pts.size - 1).toFloat())
                val py = top + h - 12 - (h - 24) * (v / 100).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                c.drawCircle(px, py, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary })
            }
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = primary; strokeWidth = 2f })
            text(pts.first().first, x + 28, top + h + 10, 7f, muted)
            text(pts.last().first, x + w - 10, top + h + 10, 7f, muted, align = Paint.Align.RIGHT)
        }

        fun heatmap(zones: List<com.fpi.engine.heatmap.HeatZone>, width: Float) {
            val h = width / PitchRenderer.RATIO
            ensure(h + 10)
            // Rendu en image haute définition (filtrage bilinéaire appliqué), puis inséré dans le PDF : pas d'effet « pixels ».
            val bmp = PitchRenderer.bitmap(zones, 1400)
            c.drawBitmap(bmp, null, RectF(M, y, M + width, y + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            bmp.recycle()
            y += h + 8
        }

        fun photo(path: String?, x: Float, yy: Float, size: Float, name: String = "") {
            val bmp = path?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
            val clip = Path().apply { addCircle(x + size / 2, yy + size / 2, size / 2, Path.Direction.CW) }
            c.save(); c.clipPath(clip)
            if (bmp != null) c.drawBitmap(bmp, null, RectF(x, yy, x + size, yy + size), Paint(Paint.FILTER_BITMAP_FLAG))
            else c.drawRect(x, yy, x + size, yy + size, Paint().apply { color = light })
            c.restore()
            if (bmp == null) {
                val initials = name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "FPI" }
                text(initials, x + size / 2, yy + size / 2 + size * 0.13f, size * 0.36f, deep, bold = true, align = Paint.Align.CENTER)
            }
        }

        fun finish(fileName: String): Uri {
            page?.let { finishPage(it) }; page = null
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val f = File(dir, fileName)
            f.outputStream().use { doc.writeTo(it) }
            doc.close()
            return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        }

        fun drawLogo(x: Float, yy: Float, s: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(x, yy, x + s, yy + s, grass, deep, Shader.TileMode.CLAMP) }
            c.drawRoundRect(RectF(x, yy, x + s, yy + s), s * 0.28f, s * 0.28f, p)
            text("FPI", x + s / 2, yy + s * 0.6f, s * 0.36f, Color.WHITE, bold = true, align = Paint.Align.CENTER)
            c.drawRoundRect(RectF(x + s * 0.25f, yy + s * 0.72f, x + s * 0.75f, yy + s * 0.77f), 2f, 2f, Paint().apply { color = light })
        }
    }

    private fun scoreColor(v: Double) = when {
        v >= 70 -> Color.parseColor("#2E9E57"); v >= 50 -> Color.parseColor("#7DB843"); v >= 35 -> Color.parseColor("#E39B2D"); else -> Color.parseColor("#D64545")
    }

    fun matchReport(ui: MatchUi, a: MatchAnalysis, heatmap: HeatmapConfig?, s: Snapshot, regularity: Double?): Uri {
        val w = Writer("Rapport de match simulé")
        w.newPage()
        val r = ui.rated.rating
        w.text(ui.entity.name, M, w.y + 4, 16f, deep, bold = true)
        w.text("${ui.rated.date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} · ${ui.rated.match.position.label}${ui.entity.opponent?.let { " · vs $it" } ?: ""} · ${ui.entity.minutes ?: "?"} min · ${ui.rated.match.difficulty.label}",
            M, w.y + 20, 9f, muted)
        w.text("Joueur : ${s.profile.displayName} · niveau ${s.ctx.level.label.lowercase()}", M, w.y + 33, 9f, muted)
        w.ring(W - M - 46, w.y + 30, 34f, r.overall, "FPI MATCH RATING", outOf10 = true)
        w.y += 78
        w.section("Résumé")
        w.para(a.summary)
        w.section("Notes par catégorie")
        val top = w.y
        w.radar(M + 95, top + 90, 62f, Category.MATCH.map { it.label }, Category.MATCH.map { r.categoryScore(it) })
        val saveY = w.y
        w.y = top
        Category.MATCH.forEach { cat -> w.bar(cat.label + (a.evolution[cat]?.let { " (${com.fpi.engine.util.signed10(it)})" } ?: ""), r.categoryScore(cat), M + 230, W - 2 * M - 230) }
        w.bar("Régularité", regularity, M + 230, W - 2 * M - 230, regularity?.let { com.fpi.engine.util.rating10(it) } ?: "≥ 3 matchs")
        w.bar("Fiabilité de l'analyse", r.reliability, M + 230, W - 2 * M - 230, "${r.reliabilityLevel.label} · ${fmt(r.reliability, 0)} %")
        w.y = maxOf(w.y, saveY + 190)
        if (a.strengths.isNotEmpty()) { w.section("Points forts"); a.strengths.forEach { w.bullet(it.statement) } }
        if (a.weaknesses.isNotEmpty()) {
            w.section("Points faibles et recommandations")
            a.weaknesses.forEach {
                w.bullet(it.statement, Color.parseColor("#E39B2D"))
                w.para("Interprétation : " + it.interpretation, 9f, muted, M + 14, W - 2 * M - 14)
                val ex = it.exerciseIds.mapNotNull { id -> com.fpi.engine.training.ExerciseCatalog.byId(id)?.name }
                if (ex.isNotEmpty()) w.para("Exercices : " + ex.joinToString(" · "), 9f, primary, M + 14, W - 2 * M - 14)
            }
        }
        if (a.goalChecks.isNotEmpty()) {
            w.section("Objectifs")
            a.goalChecks.forEach { g -> w.bullet("${g.goal.metric.label} : cible ${InsightEngine.valueText(g.goal.metric, g.goal.target)} — ${g.value?.let { InsightEngine.valueText(g.goal.metric, it) } ?: "non renseigné"} ${if (g.achieved == true) "(atteint)" else if (g.achieved == false) "(non atteint)" else ""}") }
        }
        val movement = ui.entity.simulatedHeatmap()
        w.section("Heatmap du match — déplacements simulés")
        w.heatmap(movement.zones, 330f)
        w.para("Trajectoire fictive calculée à partir du poste, de la difficulté et des statistiques du match (aucun GPS ni capteur).", 8.5f, muted)
        HeatmapEngine.analyze(movement)?.let { an ->
            w.bullet("Tiers défensif / médian / offensif : ${fmt(an.thirds.first, 0)} / ${fmt(an.thirds.second, 0)} / ${fmt(an.thirds.third, 0)} %")
            an.observations.forEach { w.bullet(it) }
            w.bullet(an.roleComment)
        }
        heatmap?.let { h ->
            w.section("Heatmap associée — ${h.name}")
            w.heatmap(h.zones, 330f)
            HeatmapEngine.analyze(h)?.observations?.forEach { w.bullet(it) }
        }
        w.section("Statistiques saisies")
        StatGroup.entries.forEach { g ->
            val keys = StatKey.byGroup(g).filter { it in ui.rated.match.stats }
            if (keys.isNotEmpty()) w.para(g.label + " : " + keys.joinToString(" · ") { k -> "${k.label} ${fmt(ui.rated.match.stats.getValue(k), 2)}${if (k.unit.isNotBlank()) " " + k.unit else ""}" }, 8.5f)
        }
        w.section("Comparaison historique")
        val prev = s.history.filter { it.match.id != ui.entity.id && !it.date.isAfter(ui.rated.date) }.takeLast(5)
        w.para(if (prev.isEmpty()) "Première simulation : pas encore de comparaison possible."
        else "Moyenne des ${prev.size} simulation(s) précédente(s) : ${prev.mapNotNull { it.rating.overall }.takeIf { it.isNotEmpty() }?.average()?.let { com.fpi.engine.util.rating10(it) } ?: "n.d."}/10. Écart : ${a.overallEvolution?.let { com.fpi.engine.util.signed10(it) } ?: "n.d."}.")
        w.section("Limites")
        a.limits.forEach { w.bullet(it, muted) }
        return w.finish("FPI_rapport_match_${ui.entity.id}.pdf")
    }

    fun passport(s: Snapshot, sections: Set<PassportSection>, heatmap: HeatmapConfig?, extras: PassportExtras, summaryLines: List<Pair<String, List<String>>>): Uri {
        val w = Writer("Passeport sportif")
        w.newPage()
        val p = s.profile
        // Carte identité
        val cardTop = w.y
        w.c.drawRoundRect(RectF(M, cardTop, W - M, cardTop + 120), 12f, 12f, Paint().apply { color = grey })
        var x = M + 16
        if (PassportSection.PHOTO in sections) { w.photo(p.photoPath, M + 16, cardTop + 16, 88f, p.displayName); x = M + 120 }
        w.text(p.displayName.uppercase(), x, cardTop + 34, 18f, deep, bold = true)
        w.text(s.ctx.position.label.uppercase() + (p.secondaryPosition?.let { " · " + (Position.entries.firstOrNull { e -> e.name == it }?.label ?: "") } ?: ""), x, cardTop + 50, 9f, primary, bold = true)
        if (PassportSection.IDENTITY in sections) {
            val foot = Foot.entries.firstOrNull { it.name == p.foot }?.label ?: ""
            val level = Level.entries.firstOrNull { it.name == p.level }?.label ?: ""
            w.text(listOfNotNull(p.ageAt()?.let { "$it ans" }, p.heightCm?.let { "$it cm" }, p.weightKg?.let { "${fmt(it)} kg" }, "Pied ${foot.lowercase()}", level).joinToString(" · "), x, cardTop + 68, 9f, anth)
            w.text(listOfNotNull(p.club, p.country).joinToString(" · ").ifBlank { "Club non renseigné" }, x, cardTop + 82, 9f, muted)
            w.text("Profil créé le ${LocalDate.ofEpochDay(p.createdAtEpochDay).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", x, cardTop + 96, 8f, muted)
        }
        val avg = s.history.mapNotNull { it.rating.overall }.takeIf { it.isNotEmpty() }?.average()
        w.text("SIMULATIONS", W - M - 16, cardTop + 34, 7.5f, muted, bold = true, align = Paint.Align.RIGHT)
        w.text(s.history.size.toString(), W - M - 16, cardTop + 58, 22f, deep, bold = true, align = Paint.Align.RIGHT)
        w.y = cardTop + 136
        if (PassportSection.INDICES in sections) {
            w.section("Indices FPI")
            val ry = w.y + 40
            w.ring(M + 60, ry, 32f, s.latest?.rating?.overall, "FPI MATCH RATING", outOf10 = true)
            w.ring(M + 190, ry, 32f, s.progress.current?.index, "FPI PROGRESS INDEX")
            w.ring(M + 320, ry, 32f, s.readinessToday?.score ?: s.readinessHistory.lastOrNull()?.score, "PHYSICAL READINESS")
            w.ring(M + 450, ry, 32f, avg, "MOYENNE SIMULÉE")
            w.y += 100
            val reg = com.fpi.engine.rating.MatchRatingEngine.regularity(s.history.takeLast(8).mapNotNull { it.rating.overall })
            val goalsDone = s.progress.goals.count { it.achieved }
            w.para("Régularité : ${reg?.let { com.fpi.engine.util.n10(it) } ?: "≥ 3 simulations requises"} · Objectifs atteints : $goalsDone / ${s.progress.goals.size} · Fiabilité de l'indice de progression : ${s.progress.current?.reliability?.let { fmt(it, 0) } ?: "—"} %", 9f, muted)
            if (extras.bestStats.isNotEmpty()) { w.para("Meilleures statistiques simulées :", 9.5f, deep, bold = true); extras.bestStats.forEach { w.bullet(it) } }
        }
        if (PassportSection.SKILLS in sections) {
            w.section("Compétences (moyenne des 5 dernières simulations)")
            val recent = s.history.takeLast(5)
            val labels = Category.MATCH.map { it.label } + "Mental"
            val vals = Category.MATCH.map { c -> recent.mapNotNull { it.rating.categoryScore(c) }.takeIf { it.isNotEmpty() }?.average() } + extras.mental
            w.ensure(200f)
            w.radar(W / 2f, w.y + 92, 70f, labels, vals)
            w.y += 200
            w.para("Mental : moyenne de l'auto-évaluation « respect des consignes » et « prise de décision » et de la régularité (indicateur déclaratif).", 8f, muted)
        }
        if (PassportSection.HISTORY in sections) {
            w.ensure(180f) // titre, résumé et courbe restent sur la même page
            w.section("Historique et progression")
            w.para("Simulations : ${s.history.size} · Entraînements enregistrés : ${extras.trainingsLogged} · Première simulation : ${s.history.firstOrNull()?.date?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "—"}")
            w.ensure(110f)
            val fullSeries = com.fpi.engine.progress.ProgressIndexEngine.report(s.history, s.ctx.position, s.ctx.goals, LocalDate.now(), com.fpi.engine.progress.Period.ALL).series
            w.para("FPI Progress Index depuis la première simulation :", 9f, muted)
            w.lineChart(M, w.y, W - 2 * M, 90f, fullSeries.map { it.date.format(DateTimeFormatter.ofPattern("dd/MM")) to it.index })
            w.y += 108
            val best = s.history.filter { it.rating.overall != null }.sortedByDescending { it.rating.overall }.take(3)
            if (best.isNotEmpty()) { w.para("Meilleures simulations :", 9.5f, deep, bold = true); best.forEach { w.bullet("${it.date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} · ${it.match.position.label} · ${com.fpi.engine.util.rating10(it.rating.overall!!)}/10") } }
            val prio = s.latestAnalysis?.weaknesses?.take(3).orEmpty()
            if (prio.isNotEmpty()) { w.para("Axes prioritaires de progression :", 9.5f, deep, bold = true); prio.forEach { w.bullet(it.metric.label + " — " + it.skills.first().label.lowercase(), Color.parseColor("#E39B2D")) } }
        }
        if (PassportSection.HEATMAP in sections && heatmap != null) {
            w.section("Heatmap simulée représentative — ${heatmap.name}")
            w.heatmap(heatmap.zones, 360f)
            HeatmapEngine.analyze(heatmap)?.let { an -> an.observations.take(3).forEach { w.bullet(it) }; w.bullet(an.roleComment) }
            w.para("Cartographie simulée à partir de zones saisies manuellement : ce n'est pas une mesure réelle des déplacements.", 8f, muted)
        }
        if (PassportSection.SUMMARY in sections) {
            w.section("Bilan IA")
            summaryLines.forEach { (title, lines) -> w.para(title, 9.5f, deep, bold = true); lines.forEach { w.bullet(it) } }
            w.para("Bilan généré exclusivement à partir des données enregistrées dans FPI. Le joueur reste propriétaire de ce document ; aucune transmission automatique n'est effectuée.", 8f, muted)
        }
        return w.finish("FPI_passeport_${LocalDate.now()}.pdf")
    }
}
