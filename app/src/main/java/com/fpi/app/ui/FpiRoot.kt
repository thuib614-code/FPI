package com.fpi.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fpi.app.AppContainer
import com.fpi.app.ui.screens.*
import com.fpi.app.ui.theme.FpiColors

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val MATCHES = "matches"
    const val ANALYSIS = "analysis"
    const val TRAINING = "training"
    const val PROFILE = "profile"
    const val PROFILE_EDIT = "profile/edit"
    const val GOALS = "goals"
    const val MATCH_EDIT = "match/edit?id={id}"
    const val MATCH_REPORT = "match/{id}"
    const val NUTRITION = "nutrition"
    const val ALLERGENS = "allergens"
    const val HEATMAPS = "heatmaps"
    const val HEATMAP_EDIT = "heatmap/edit?id={id}&preset={preset}"
    const val HEATMAP_COMPARE = "heatmap/compare"
    const val PROGRESS = "progress"
    const val PROGRESS_INDEX = "progress/index"
    const val READINESS = "readiness"
    const val RECOVERY = "recovery"
    const val SIMULATOR = "simulator"
    const val PASSPORT = "passport"
    const val LIBRARY = "library"
    const val EXERCISE = "exercise/{id}"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/colors"
    const val METHODOLOGY = "methodology"

    fun matchEdit(id: Long? = null) = "match/edit?id=${id ?: -1}"
    fun matchReport(id: Long) = "match/$id"
    fun heatmapEdit(id: Long? = null, preset: Int = -1) = "heatmap/edit?id=${id ?: -1}&preset=$preset"
    fun exercise(id: String) = "exercise/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Accueil", Icons.Default.Dashboard),
    Tab(Routes.MATCHES, "Matchs", Icons.Default.SportsSoccer),
    Tab(Routes.ANALYSIS, "Analyse IA", Icons.Default.AutoAwesome),
    Tab(Routes.TRAINING, "Entraînement", Icons.Default.FitnessCenter),
    Tab(Routes.PROFILE, "Profil", Icons.Default.Person),
)

/** Création de ViewModel avec dépendances explicites (injection manuelle). */
@Composable
inline fun <reified VM : ViewModel> fpiViewModel(key: String? = null, crossinline create: () -> VM): VM =
    viewModel(key = key, factory = viewModelFactory { initializer { create() } })

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun FpiRoot(container: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val showBar = tabs.any { it.route == current }
    Scaffold(
        containerColor = FpiColors.Grey,
        bottomBar = {
            if (showBar) NavigationBar(containerColor = FpiColors.Surface, tonalElevation = 0.dp) {
                val conf = androidx.compose.ui.platform.LocalConfiguration.current
                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val itemDp = conf.screenWidthDp / tabs.size.toFloat() - 8f
                val longest = tabs.maxOf { it.label.length }
                val labelSp = (itemDp / (longest * 0.64f * fontScale)).coerceIn(8f, 11f)
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route,
                        onClick = { nav.goTab(t.route) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontSize = labelSp.sp)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White, indicatorColor = FpiColors.Primary,
                            selectedTextColor = FpiColors.Deep, unselectedIconColor = FpiColors.Muted, unselectedTextColor = FpiColors.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            nav, startDestination = Routes.SPLASH, modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).then(Modifier.fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 840.dp)),
            enterTransition = { fadeIn() + slideInHorizontally { it / 12 } },
            exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() },
            popExitTransition = { fadeOut() + slideOutHorizontally { it / 12 } },
        ) {
            composable(Routes.SPLASH) { SplashScreen(container, nav) }
            composable(Routes.WELCOME) { WelcomeScreen(container, nav) }
            composable(Routes.ONBOARDING) { ProfileEditScreen(container, nav, onboarding = true) }
            composable(Routes.HOME) { DashboardScreen(container, nav) }
            composable(Routes.MATCHES) { MatchesScreen(container, nav) }
            composable(Routes.ANALYSIS) { AnalysisScreen(container, nav) }
            composable(Routes.TRAINING) { TrainingScreen(container, nav) }
            composable(Routes.PROFILE) { ProfileHubScreen(container, nav) }
            composable(Routes.PROFILE_EDIT) { ProfileEditScreen(container, nav, onboarding = false) }
            composable(Routes.GOALS) { GoalsScreen(container, nav) }
            composable(Routes.MATCH_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = -1L })) {
                MatchEditorScreen(container, nav, it.arguments?.getLong("id")?.takeIf { id -> id > 0 })
            }
            composable(Routes.MATCH_REPORT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                MatchReportScreen(container, nav, it.arguments!!.getLong("id"))
            }
            composable(Routes.NUTRITION) { NutritionScreen(container, nav) }
            composable(Routes.ALLERGENS) { AllergensScreen(container, nav) }
            composable(Routes.HEATMAPS) { HeatmapListScreen(container, nav) }
            composable(Routes.HEATMAP_EDIT, arguments = listOf(
                navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                navArgument("preset") { type = NavType.IntType; defaultValue = -1 },
            )) {
                HeatmapEditorScreen(container, nav, it.arguments?.getLong("id")?.takeIf { id -> id > 0 }, it.arguments?.getInt("preset") ?: -1)
            }
            composable(Routes.HEATMAP_COMPARE) { HeatmapCompareScreen(container, nav) }
            composable(Routes.PROGRESS) { ProgressScreen(container, nav) }
            composable(Routes.PROGRESS_INDEX) { ProgressIndexScreen(container, nav) }
            composable(Routes.READINESS) { ReadinessScreen(container, nav) }
            composable(Routes.RECOVERY) { RecoveryScreen(container, nav) }
            composable(Routes.SIMULATOR) { SimulatorScreen(container, nav) }
            composable(Routes.PASSPORT) { PassportScreen(container, nav) }
            composable(Routes.LIBRARY) { LibraryScreen(container, nav) }
            composable(Routes.EXERCISE, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                ExerciseDetailScreen(container, nav, it.arguments!!.getString("id")!!)
            }
            composable(Routes.SETTINGS) { SettingsScreen(container, nav) }
            composable(Routes.APPEARANCE) { AppearanceScreen(container, nav) }
            composable(Routes.METHODOLOGY) { MethodologyScreen(nav) }
        }
    }
}

