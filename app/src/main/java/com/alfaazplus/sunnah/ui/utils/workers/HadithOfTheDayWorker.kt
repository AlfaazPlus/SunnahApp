package com.alfaazplus.sunnah.ui.utils.workers

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.helpers.HadithHelper
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.activities.MainActivity
import com.alfaazplus.sunnah.ui.models.HadithOfTheDay
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.utils.notification.NotificationUtils.CHANNEL_ID_HOTD
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.widgets.HotdWidgetUpdater
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class HadithOfTheDayWorker @AssistedInject constructor(
    @Assisted
    context: Context,
    @Assisted
    params: WorkerParameters,
    private val repo: ExplanationsRepository,
    private val hadithRepo: HadithRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val hotd = HadithHelper.getHadithOfTheDay(
            repo = repo,
            hadithRepo = hadithRepo,
        ) ?: return@withContext Result.failure()

        sendNotification(hotd)
        HotdWidgetUpdater.updateAll(applicationContext)

        return@withContext Result.success()
    }

    private fun sendNotification(hotd: HadithOfTheDay) {
        val notificationId = 10
        val context = applicationContext
        val hadithText = hotd.mainHadithText().stripHtml()
        if (hadithText.isBlank()) return

        val manager = ContextCompat.getSystemService(
            context,
            NotificationManager::class.java,
        ) ?: return

        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(
                Keys.NAV_DESTINATION,
                AppRoute.explanationDetailDeepLink(hotd.explanationId),
            )
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat
            .Builder(applicationContext, CHANNEL_ID_HOTD)
            .setContentTitle(context.getString(R.string.hadith_of_the_day))
            .setContentText(hadithText)
            .setStyle(
                NotificationCompat
                    .BigTextStyle()
                    .bigText(hadithText),
            )
            .apply {
                if (!hotd.referenceLabel.isNullOrBlank()) {
                    setSubText(hotd.referenceLabel)
                }
            }
            .setSmallIcon(R.drawable.logo_icon)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(notificationId, notification)
    }
}
