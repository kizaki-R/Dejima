// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.report

import android.content.Context
import com.kizakiworks.dejima.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject

/** Keeps the last crash on the phone, so that a report made afterwards can contain it. */
class CrashLog @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.noBackupFilesDir, "last_crash.txt")

    fun last(): String? = runCatching { file.readText() }.getOrNull()

    /** The system still handles the crash as usual. */
    fun install() {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.writeText("${Instant.now()} ${BuildConfig.VERSION_NAME}\n${error.stackTraceToString().take(MAX_TEXT)}")
            }
            next?.uncaughtException(thread, error)
        }
    }

    private companion object { const val MAX_TEXT = 12_000 }
}
