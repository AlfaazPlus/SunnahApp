package com.alfaazplus.sunnah.ui.utils.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.backup.AutoBackup
import com.alfaazplus.sunnah.backup.BackupPreferences
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val userRepository: UserRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!BackupPreferences.isEnabled()) return@withContext Result.success()

        return@withContext try {
            val saved = AutoBackup.writeNow(applicationContext, userRepository)

            when {
                saved -> Result.success()
                !BackupPreferences.isEnabled() -> Result.success()
                else -> Result.retry()
            }
        } catch (error: Exception) {
            Logger.saveError(error, "autoBackup")
            Result.failure()
        }
    }
}
