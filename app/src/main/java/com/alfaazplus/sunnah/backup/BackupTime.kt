package com.alfaazplus.sunnah.backup

import java.util.Date
import kotlin.time.Clock
import kotlin.time.Instant

internal fun nowInstant(): Instant = Clock.System.now()

internal fun Date.toBackupInstant(): Instant = Instant.fromEpochMilliseconds(time)

internal fun Instant.toDate(): Date = Date(toEpochMilliseconds())
