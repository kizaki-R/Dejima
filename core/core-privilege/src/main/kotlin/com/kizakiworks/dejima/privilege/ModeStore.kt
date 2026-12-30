// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.os.Process
import androidx.core.content.edit
import com.kizakiworks.dejima.api.WorkingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The chosen mode. Kept in device-protected storage because boot recovery runs before the first unlock. */
@Singleton
class ModeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("mode", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(read(prefs.getString(KEY_MODE, null), isMainUser))
    val mode: StateFlow<WorkingMode> = _mode.asStateFlow()

    /** False until the user has been to the mode screen. */
    private val _chosen = MutableStateFlow(prefs.contains(KEY_MODE))
    val chosen: StateFlow<Boolean> = _chosen.asStateFlow()

    fun set(wanted: WorkingMode) {
        val mode = if (isMainUser) wanted else WorkingMode.NONE
        prefs.edit(commit = true) { putString(KEY_MODE, mode.name) }
        _mode.value = mode
        _chosen.value = true
    }

    companion object {
        private const val KEY_MODE = "mode"

        /** Early builds had a separate mode for Shizuku and called the one with root by that name. */
        internal fun read(stored: String?, mainUser: Boolean) = when {
            !mainUser -> WorkingMode.NONE
            stored == WorkingMode.FULL.name || stored == "ROOT" -> WorkingMode.FULL
            else -> WorkingMode.BASIC
        }

        /** Commands act on the first user, while a copy in a work profile or second space sees its own apps. */
        val isMainUser: Boolean get() = Process.myUid() / 100_000 == 0
    }
}
