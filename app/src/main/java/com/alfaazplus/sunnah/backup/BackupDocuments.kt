package com.alfaazplus.sunnah.backup

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.alfaazplus.sunnah.helpers.DeviceProfile
import okio.source

object BackupDocuments {
    private const val PERSISTABLE_URI_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun displayName(context: Context, location: String): String? {
        if (!location.startsWith("content:")) {
            return location.substringAfterLast('/').takeIf { it.isNotBlank() }
        }

        return try {
            context.contentResolver.query(
                location.toUri(),
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                cursor.getString(0)?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun label(context: Context, location: String, fallback: String = BACKUP_FILE_NAME): String {
        return displayName(context, location) ?: fallback
    }

    fun canAccess(context: Context, location: String): Boolean {
        if (!location.startsWith("content:")) {
            return java.io.File(location).exists()
        }

        return try {
            context.contentResolver.openFileDescriptor(location.toUri(), "r")?.use { true } ?: false
        } catch (_: Exception) {
            try {
                context.contentResolver.openInputStream(location.toUri())?.use { true } ?: false
            } catch (_: Exception) {
                false
            }
        }
    }

    fun readBytes(context: Context, location: String): ByteArray {
        val profile = DeviceProfile.of(context)
        val input = context.contentResolver.openInputStream(location.toUri())
            ?: throw BackupReadException(BackupReadFailure.UNREADABLE)

        return input.use { stream ->
            stream.source().use { source ->
                BackupFiles.readLimited(
                    source,
                    maxOf(profile.backup.maxCompressedBytes, profile.backup.maxPlainBytes),
                    profile.ioBufferBytes,
                )
            }
        }
    }

    fun writeBytes(context: Context, location: String, bytes: ByteArray) {
        val uri = location.toUri()
        val stream = try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (_: IllegalArgumentException) {
            context.contentResolver.openOutputStream(uri)
        } ?: throw BackupReadException(BackupReadFailure.UNREADABLE)

        stream.use { it.write(bytes) }
    }

    fun retain(context: Context, location: String): Boolean {
        val uri = location.toUri()

        return try {
            context.contentResolver.takePersistableUriPermission(uri, PERSISTABLE_URI_FLAGS)
            true
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }

    fun release(context: Context, location: String) {
        if (!location.startsWith("content:")) return

        try {
            context.contentResolver.releasePersistableUriPermission(
                location.toUri(),
                PERSISTABLE_URI_FLAGS,
            )
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    fun open(context: Context, location: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(location.toUri(), BACKUP_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
