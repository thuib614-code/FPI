package com.fpi.app

import android.app.Application
import android.content.Context
import com.fpi.app.data.AiGateway
import com.fpi.app.data.FpiRepository
import com.fpi.app.data.SettingsStore
import com.fpi.app.data.ageAt
import com.fpi.app.data.db.FpiDatabase
import com.fpi.app.data.db.ProfileEntity
import com.fpi.app.data.position
import com.fpi.app.notifications.Reminders
import com.fpi.app.pdf.PdfExporter
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.analysis.MatchAnalysis
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.model.PlayerContext
import com.fpi.engine.progress.Period
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.progress.ProgressReport
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.readiness.ReadinessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Vue consolidée des données calculées, partagée par les écrans. */
data class Snapshot(
    val profile: ProfileEntity,
    val ctx: PlayerContext,
    val history: List<RatedMatch>,
    val readinessHistory: List<ReadinessResult>,
    val readinessToday: ReadinessResult?,
    val progress: ProgressReport,
    val heatmaps: List<HeatmapConfig>,
    val latestAnalysis: MatchAnalysis?,
) {
    val age: Int? get() = profile.ageAt()
    val latest: RatedMatch? get() = history.lastOrNull()
}

class AppContainer(context: Context) {
    val db = FpiDatabase.build(context)
    val repo = FpiRepository(db, context)
    val settings = SettingsStore(context)
    val ai = AiGateway()
    val pdf = PdfExporter(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val snapshot: StateFlow<Snapshot?> = combine(
        repo.profile, repo.playerContext, repo.ratedHistory, repo.readinessResults, repo.heatmaps,
    ) { profile, ctx, history, readiness, heatmaps ->
        if (profile == null || ctx == null) return@combine null
        val today = LocalDate.now()
        val todayR = readiness.lastOrNull { it.date == today }
        val progress = ProgressIndexEngine.report(history, profile.position(), ctx.goals, today, Period.MONTH)
        val analysis = history.lastOrNull()?.let { InsightEngine.analyze(it, history, ctx) }
        Snapshot(profile, ctx, history, readiness, todayR, progress, heatmaps, analysis)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, null)
}

class FpiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Reminders.createChannel(this)
        Reminders.schedule(this)
    }
}
