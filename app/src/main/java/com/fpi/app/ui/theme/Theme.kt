package com.fpi.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Couleurs personnalisables de l'application (valeurs par défaut = charte FPI). */
enum class ThemeColor(val label: String, val description: String, val default: Long) {
    DEEP("Couleur foncée", "En-têtes, cartes mises en avant, titres", 0xFF123D2B),
    PRIMARY("Couleur principale", "Boutons, liens, éléments actifs", 0xFF16834A),
    ACCENT("Couleur d'accent", "Graphiques, boutons secondaires, dégradés", 0xFF35A85B),
    LIGHT("Couleur claire", "Badges, textes sur fond foncé", 0xFFC9F0D5),
    BACKGROUND("Fond des écrans", "Arrière-plan général", 0xFFF3F6F4),
    SURFACE("Fond des cartes", "Cartes, barre de navigation, fenêtres", 0xFFFFFFFF),
    TEXT("Texte principal", "Titres et textes des cartes", 0xFF202923),
    MUTED("Texte secondaire", "Sous-titres, légendes", 0xFF5E6B64),
    LINE("Traits", "Séparateurs, fond des jauges", 0xFFE1E8E3),
    POSITIVE("Bonne note", "Notes ≥ 7/10, progrès", 0xFF2E9E57),
    MEDIUM("Note correcte", "Notes de 5 à 7/10", 0xFF7DB843),
    WARNING("Note faible / avertissement", "Notes de 3,5 à 5/10, alertes", 0xFFE39B2D),
    NEGATIVE("Mauvaise note / erreur", "Notes < 3,5/10, baisses, suppressions", 0xFFD64545),
    NEUTRAL("Neutre", "Valeurs non renseignées, stables", 0xFF7F8C85),
}

/** Thèmes prêts à l'emploi : seules les couleurs listées changent, les autres gardent leur valeur par défaut. */
enum class ThemePreset(val label: String, val colors: Map<ThemeColor, Long>) {
    FPI("Vert FPI", emptyMap()),
    OCEAN("Bleu océan", mapOf(ThemeColor.DEEP to 0xFF0F2E4D, ThemeColor.PRIMARY to 0xFF1565C0, ThemeColor.ACCENT to 0xFF2E8BEA,
        ThemeColor.LIGHT to 0xFFCFE4FB, ThemeColor.BACKGROUND to 0xFFF2F5F9, ThemeColor.LINE to 0xFFDDE5EE, ThemeColor.TEXT to 0xFF1C2430)),
    RED("Rouge passion", mapOf(ThemeColor.DEEP to 0xFF4A1016, ThemeColor.PRIMARY to 0xFFC62828, ThemeColor.ACCENT to 0xFFE5484D,
        ThemeColor.LIGHT to 0xFFFBD5D7, ThemeColor.BACKGROUND to 0xFFF9F3F3, ThemeColor.LINE to 0xFFEEDFE0, ThemeColor.TEXT to 0xFF2A1F20)),
    PURPLE("Violet", mapOf(ThemeColor.DEEP to 0xFF2D1550, ThemeColor.PRIMARY to 0xFF6A35C2, ThemeColor.ACCENT to 0xFF8E5BE8,
        ThemeColor.LIGHT to 0xFFE4D7FB, ThemeColor.BACKGROUND to 0xFFF6F3FA, ThemeColor.LINE to 0xFFE5DEEF, ThemeColor.TEXT to 0xFF231D2C)),
    ORANGE("Orange", mapOf(ThemeColor.DEEP to 0xFF4A2508, ThemeColor.PRIMARY to 0xFFD9661A, ThemeColor.ACCENT to 0xFFF08A35,
        ThemeColor.LIGHT to 0xFFFDE0C8, ThemeColor.BACKGROUND to 0xFFFAF6F2, ThemeColor.LINE to 0xFFEFE3D8, ThemeColor.TEXT to 0xFF2B231D)),
    BLACK_GOLD("Noir et or", mapOf(ThemeColor.DEEP to 0xFF151515, ThemeColor.PRIMARY to 0xFF2B2B2B, ThemeColor.ACCENT to 0xFFC9A227,
        ThemeColor.LIGHT to 0xFFF1DE9C, ThemeColor.BACKGROUND to 0xFFF4F4F2, ThemeColor.LINE to 0xFFE3E3DE, ThemeColor.TEXT to 0xFF1A1A1A)),
}

/** Charte FPI. Les couleurs sont lues dans un état observable : toute modification redessine l'interface. */
object FpiColors {
    private val overrides = mutableStateMapOf<ThemeColor, Long>()

    fun get(c: ThemeColor): Color = Color(overrides[c] ?: c.default)
    fun isCustom(c: ThemeColor) = overrides.containsKey(c)
    /** Remplace toutes les personnalisations (chargées depuis les paramètres). */
    fun apply(values: Map<ThemeColor, Long>) {
        if (values == overrides.toMap()) return
        overrides.clear(); overrides.putAll(values)
    }

    val Deep get() = get(ThemeColor.DEEP)
    val Primary get() = get(ThemeColor.PRIMARY)
    val Grass get() = get(ThemeColor.ACCENT)
    val Light get() = get(ThemeColor.LIGHT)
    val White = Color(0xFFFFFFFF)
    val Grey get() = get(ThemeColor.BACKGROUND)
    val Surface get() = get(ThemeColor.SURFACE)
    val Anthracite get() = get(ThemeColor.TEXT)

    val Positive get() = get(ThemeColor.POSITIVE)
    val Medium get() = get(ThemeColor.MEDIUM)
    val Negative get() = get(ThemeColor.NEGATIVE)
    val Neutral get() = get(ThemeColor.NEUTRAL)
    val Warning get() = get(ThemeColor.WARNING)
    val Line get() = get(ThemeColor.LINE)
    val Muted get() = get(ThemeColor.MUTED)
    val DeepAlt get() = lerp(Deep, Color.Black, 0.35f)

    val HeroGradient get() = Brush.linearGradient(listOf(lerp(Deep, Primary, 0.35f), Deep, DeepAlt))
    val GrassGradient get() = Brush.linearGradient(listOf(Grass, Primary))

    /** Couleur selon une note (calculée sur 100, affichée sur 10). */
    fun forScore(score: Double?): Color = when {
        score == null -> Neutral
        score >= 70 -> Positive
        score >= 50 -> Medium
        score >= 35 -> Warning
        else -> Negative
    }

    fun forDelta(d: Double?): Color = when {
        d == null -> Neutral
        d > 0.5 -> Positive
        d < -0.5 -> Negative
        else -> Neutral
    }
}

private fun scheme() = lightColorScheme(
    primary = FpiColors.Primary,
    onPrimary = FpiColors.White,
    primaryContainer = FpiColors.Light,
    onPrimaryContainer = FpiColors.Deep,
    secondary = FpiColors.Grass,
    onSecondary = FpiColors.White,
    secondaryContainer = lerp(FpiColors.Light, FpiColors.Surface, 0.45f),
    onSecondaryContainer = FpiColors.Deep,
    tertiary = FpiColors.Deep,
    background = FpiColors.Grey,
    onBackground = FpiColors.Anthracite,
    surface = FpiColors.Surface,
    onSurface = FpiColors.Anthracite,
    surfaceVariant = lerp(FpiColors.Line, FpiColors.Surface, 0.4f),
    onSurfaceVariant = FpiColors.Muted,
    outline = lerp(FpiColors.Line, FpiColors.Muted, 0.3f),
    outlineVariant = FpiColors.Line,
    error = FpiColors.Negative,
    surfaceContainer = FpiColors.Surface,
    surfaceContainerLow = FpiColors.Surface,
    surfaceContainerHigh = lerp(FpiColors.Surface, FpiColors.Grey, 0.5f),
    surfaceContainerHighest = lerp(FpiColors.Surface, FpiColors.Line, 0.5f),
)
private val base = FontFamily.SansSerif

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Black, fontSize = 52.sp, letterSpacing = (-1.5).sp),
    displayMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Bold, fontSize = 18.sp),
    titleMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = base, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.2.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun FpiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(), typography = typography, shapes = shapes, content = content)
}
