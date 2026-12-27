package com.alfaazplus.sunnah.backup

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun backupFailureMessage(context: Context, error: Exception): String {
    val res = when ((error as? BackupReadException)?.failure) {
        BackupReadFailure.UNSUPPORTED_VERSION -> R.string.backup_unsupported_version
        BackupReadFailure.TOO_LARGE -> R.string.backup_too_large
        else -> R.string.backup_failed
    }

    return context.getString(res)
}

suspend fun exportBackup(
    context: Context,
    scopes: Map<String, Boolean>,
    repository: UserRepository,
): ByteArray? {
    return try {
        BackupImportService(context.applicationContext, repository).exportBytes(scopes)
    } catch (error: Exception) {
        showBackupExportFailure(context, error)
        null
    }
}

suspend fun writeExport(context: Context, location: String, bytes: ByteArray) {
    if (bytes.isEmpty()) return

    try {
        BackupDocuments.writeBytes(context.applicationContext, location, bytes)
        showBackupToast(context, context.getString(R.string.backup_export_success))
    } catch (error: Exception) {
        showBackupExportFailure(context, error)
    }
}

suspend fun importBackup(
    context: Context,
    location: String,
    scopes: Map<String, Boolean>,
    repository: UserRepository,
) {
    try {
        val appContext = context.applicationContext
        val bytes = BackupDocuments.readBytes(appContext, location)
        val result = BackupImportService(appContext, repository).import(bytes, scopes)
        val counts = result.counts

        showBackupToast(
            context,
            context.getString(
                R.string.backup_import_summary,
                counts.inserted,
                counts.updated,
                counts.unchanged,
                counts.skipped,
                counts.conflicts,
                result.unsupportedSettings.size,
            ),
        )

        if (result.localeChanged) {
            withContext(Dispatchers.Main) {
                (context as? Activity)?.recreate()
            }
        }
    } catch (error: Exception) {
        showBackupFailure(context, error, "importData")
    }
}

private suspend fun showBackupFailure(context: Context, error: Exception, tag: String) {
    Logger.saveError(error, tag)
    showBackupToast(context, backupFailureMessage(context, error))
}

private suspend fun showBackupExportFailure(context: Context, error: Exception) {
    Logger.saveError(error, "exportData")
    val message = when ((error as? BackupReadException)?.failure) {
        BackupReadFailure.TOO_LARGE -> context.getString(R.string.backup_too_large)
        else -> context.getString(R.string.backup_export_failed)
    }
    showBackupToast(context, message)
}

private suspend fun showBackupToast(context: Context, message: String) {
    withContext(Dispatchers.Main) {
        MessageUtils.showToast(context, message, Toast.LENGTH_LONG)
    }
}
