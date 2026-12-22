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
    private val _mode = MutableStateFlow(
        WorkingMode.entries.firstOrNull { isMainUser && it.name == prefs.getString(KEY_MODE, null) } ?: WorkingMode.BASIC,
    )
    val mode: StateFlow<WorkingMode> = _mode.asStateFlow()
    val remembered: Boolean get() = prefs.getBoolean(KEY_REMEMBER, false)

    fun set(wanted: WorkingMode, remember: Boolean) {
        val mode = if (isMainUser) wanted else WorkingMode.BASIC
        prefs.edit(commit = true) {
            putString(KEY_MODE, mode.name)
            putBoolean(KEY_REMEMBER, remember)
        }
        _mode.value = mode
    }

    companion object {
        private const val KEY_MODE = "mode"
        private const val KEY_REMEMBER = "remember"

        /** Commands act on the first user, while a copy in a work profile or second space sees its own apps. */
        val isMainUser: Boolean get() = Process.myUid() / 100_000 == 0
    }
}
