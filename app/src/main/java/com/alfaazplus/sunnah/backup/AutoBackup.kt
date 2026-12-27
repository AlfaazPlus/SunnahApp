package com.alfaazplus.sunnah.backup

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.utils.workers.AutoBackupWorker
import java.util.concurrent.TimeUnit

object AutoBackup {
    private const val TASK_NAME = "auto_backup"

    private val scopes = mapOf(
        ExportKeys.BOOKMARKS to true,
        ExportKeys.COLLECTIONS to true,
        ExportKeys.SETTINGS to true,
    )

    fun schedule(context: Context, restart: Boolean = false) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
            repeatInterval = 24,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
        ).build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            TASK_NAME,
            if (restart) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(TASK_NAME)
    }

    suspend fun ensureAvailable(context: Context) {
        if (!BackupPreferences.isEnabled()) return

        val location = BackupPreferences.readDocumentPath().takeIf { it.isNotBlank() } ?: return
        if (!BackupDocuments.canAccess(context, location)) {
            forgetMissing(context, location)
        }
    }

    suspend fun writeNow(context: Context, repository: UserRepository): Boolean {
        ensureAvailable(context)
        if (!BackupPreferences.isEnabled()) return false

        val location = BackupPreferences.readDocumentPath()
        val bytes = BackupImportService(context, repository).exportBytes(scopes)

        return try {
            BackupDocuments.writeBytes(context, location, bytes)
            true
        } catch (_: Exception) {
            if (!BackupDocuments.canAccess(context, location)) {
                forgetMissing(context, location)
            }
            false
        }
    }

    suspend fun enable(context: Context, location: String, repository: UserRepository): Boolean {
        if (!BackupDocuments.retain(context, location)) return false

        val previous = BackupPreferences.readDocumentPath()
        if (previous.isNotBlank() && previous != location) {
            BackupDocuments.release(context, previous)
        }

        BackupPreferences.setDocumentPath(location)
        schedule(context, restart = true)

        return writeNow(context, repository)
    }

    suspend fun disable(context: Context) {
        cancel(context)
        BackupPreferences.setEnabled(false)
    }

    private suspend fun forgetMissing(context: Context, location: String) {
        if (BackupPreferences.readDocumentPath() != location) return

        cancel(context)
        BackupPreferences.clearMissingFile()
        BackupDocuments.release(context, location)
    }
}
