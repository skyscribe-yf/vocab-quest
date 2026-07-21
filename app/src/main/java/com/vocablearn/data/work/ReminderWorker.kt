package com.vocablearn.data.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vocablearn.MainActivity
import com.vocablearn.R
import com.vocablearn.data.SessionManager
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.repository.ReviewRepository
import com.vocablearn.data.repository.UserRepository
import com.vocablearn.domain.DailyGoal
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val sessionManager: SessionManager,
    private val settings: SettingsManager,
    private val reviewRepo: ReviewRepository,
    private val userRepo: UserRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val userId = sessionManager.currentUserId.first() ?: return Result.success()
        val enabled = settings.reminderEnabledNow()
        val target = settings.dailyGoalNow(userId)
        val done = reviewRepo.todayReviews(userId)
        if (!DailyGoal.shouldNotify(enabled, done, target)) return Result.success()

        val remaining = (target - done).coerceAtLeast(1)
        val user = userRepo.get(userId)
        val body = if (user != null && user.streakDays > 0 && user.lastStreakDay < UserRepository.todayEpochDay()) {
            applicationContext.getString(R.string.notif_body_streak, user.streakDays)
        } else if (remaining == 1) {
            applicationContext.getString(R.string.notif_body_goal_one, remaining)
        } else {
            applicationContext.getString(R.string.notif_body_goal_other, remaining)
        }
        notify(applicationContext.getString(R.string.notif_title), body)
        return Result.success()
    }

    private fun notify(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(applicationContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_DESTINATION, MainActivity.DEST_REVIEW)
        val pending = PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(ReminderScheduler.NOTIFICATION_ID, notification)
    }
}
