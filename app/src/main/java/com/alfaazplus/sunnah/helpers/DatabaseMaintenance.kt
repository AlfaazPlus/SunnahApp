package com.alfaazplus.sunnah.helpers

import androidx.room3.RoomDatabase
import androidx.room3.useWriterConnection
import com.alfaazplus.sunnah.Logger

/**
 * Truncates the SQLite WAL file back into the main database and refreshes planner stats.
 * Best-effort: logs and ignores transient failures so committed imports never roll back.
 */
suspend fun RoomDatabase.checkpointAndOptimize(label: String) {
    try {
        useWriterConnection { transactor ->
            transactor.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() }
            transactor.usePrepared("PRAGMA optimize") { it.step() }
        }

        Logger.d("DatabaseMaintenance: checkpointed and optimized ($label)")
    } catch (e: Exception) {
        Logger.e(e, "DatabaseMaintenance", "checkpointAndOptimize failed for $label")
    }
}

/**
 * Reclaims free pages back to the filesystem after bulk deletes, then truncates the WAL.
 */
suspend fun RoomDatabase.vacuumAndOptimize(label: String) {
    try {
        useWriterConnection { transactor ->
            transactor.usePrepared("VACUUM") { it.step() }
            transactor.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() }
            transactor.usePrepared("PRAGMA optimize") { it.step() }
        }

        Logger.d("DatabaseMaintenance: vacuumed and optimized ($label)")
    } catch (e: Exception) {
        Logger.e(e, "DatabaseMaintenance", "vacuumAndOptimize failed for $label")
    }
}
