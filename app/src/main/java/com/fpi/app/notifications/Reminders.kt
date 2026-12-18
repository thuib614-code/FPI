package com.fpi.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.fpi.app.FpiApp
import com.fpi.app.MainActivity
import com.fpi.app.R
import com.fpi.app.data.NotificationCategory
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Notifications intelligentes : un passage quotidien, au plus UNE notification par jour,
 * choisie selon la priorité parmi les catégories activées.
 */
object Reminders {
    const val CHANNEL = "fpi_reminders"
    private const val WORK = "fpi_daily_reminder"

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.notif_channel_desc)
        })
    }

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(3, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun runNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ReminderWorker>().setInputData(workDataOf("force" to true)).build())
    }

    /** Choix déterministe du message du jour (testable). */
    fun pick(enabled: Set<NotificationCategory>, day: LocalDate, readinessDone: Boolean, todaySession: String?, isMatchDay: Boolean, goalsCount: Int): Pair<NotificationCategory, String>? {
        if (NotificationCategory.PROGRESS in enabled && day.dayOfWeek == DayOfWeek.MONDAY)
            return NotificationCategory.PROGRESS to "Ton bilan hebdomadaire FPI Progress Index est disponible."
        if (NotificationCategory.READINESS in enabled && !readinessDone)
            return NotificationCategory.READINESS to "Moins d'une minute : renseigne ta forme du jour pour ton FPI Physical Readiness."
        if (NotificationCategory.TRAINING in enabled && todaySession != null)
            return NotificationCategory.TRAINING to "Séance prévue aujourd'hui : $todaySession."
        if (NotificationCategory.HYDRATION in enabled && (todaySession != null || isMatchDay))
            return NotificationCategory.HYDRATION to "Pense à bien t'hydrater avant, pendant et après l'effort."
        if (NotificationCategory.GOALS in enabled && goalsCount > 0 && day.dayOfWeek == DayOfWeek.THURSDAY)
            return NotificationCategory.GOALS to "Tu as $goalsCount objectif(s) en cours : simule un match pour mesurer où tu en es."
        return null
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as FpiApp).container
        val settings = c.settings.settings.first()
        if (!settings.onboarded) return Result.success()
        val today = LocalDate.now()
        val readinessDone = c.repo.getReadiness(today) != null
        val day = c.repo.programDays.first().firstOrNull { it.day == today.dayOfWeek.name }
        val session = day?.type?.takeIf { it !in listOf("REPOS", "MATCH") }?.let { t -> com.fpi.engine.training.SessionType.entries.firstOrNull { it.name == t }?.label }
        val goals = c.repo.goals.first().size
        val enabled = settings.notifications.filterValues { it }.keys
        val (cat, text) = Reminders.pick(enabled, today, readinessDone, session, day?.type == "MATCH", goals) ?: return Result.success()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val pi = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(applicationContext, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FPI · ${cat.label}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true).build()
        NotificationManagerCompat.from(applicationContext).notify(1001, n)
        return Result.success()
    }
}
