// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.safety.SnapshotEntry
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Things Dejima itself keeps doing in the background. */
@Singleton
class AppFlags @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("app_flags", Context.MODE_PRIVATE)

    /** Called before [set] returns, because the part that listens may lose its access right after that. */
    @Volatile var onNoticesChanged: (() -> Unit)? = null

    fun isOn(flag: String): Boolean = prefs.getBoolean(flag, false)

    fun set(flag: String, on: Boolean) {
        prefs.edit(commit = true) { putBoolean(flag, on) }
        if (flag == LIST_GUARD) if (on) armListGuard() else scheduler.cancel(JOB_ID)
        if (flag == DEVELOPER_NOTICES) onNoticesChanged?.invoke()
    }

    /** Cannot be deleted by the app that installs it, because the installation ends that app. */
    val updateFile get() = File(context.cacheDir, "update.apk")

    /** What the background part should be doing. */
    var tasks: WatchTasks
        get() = WatchTasks(
            isOn(NAVIGATION_SEARCH), isOn(POWER_KEY), isOn(CONNECTION_CHECK), WatchList.entries.associateWith { prefs.getStringSet(it.key, null).orEmpty().toSet() },
        )
        set(value) = prefs.edit(commit = true) {
            putBoolean(NAVIGATION_SEARCH, value.navigation)
            putBoolean(POWER_KEY, value.powerKey)
            putBoolean(CONNECTION_CHECK, value.connection)
            WatchList.entries.forEach { putStringSet(it.key, value.apps(it)) }
        }

    /** The shell and the app both reach this folder, and other apps cannot list it, so the name must not be known. */
    val watchFile: String by lazy {
        val name = prefs.getString(WATCH_FILE, null) ?: UUID.randomUUID().toString().also { prefs.edit(commit = true) { putString(WATCH_FILE, it) } }
        "/data/local/tmp/$name"
    }

    /** The start of the phone that Dejima has already cleaned up after. */
    var tidiedBoot: Int
        get() = prefs.getInt(TIDIED_BOOT, -1)
        set(value) = prefs.edit(commit = true) { putInt(TIDIED_BOOT, value) }

    /** When the leftovers that were last put back had been written. */
    var finishedWatch: Long
        get() = prefs.getLong(FINISHED_WATCH, 0)
        set(value) = prefs.edit(commit = true) { putLong(FINISHED_WATCH, value) }

    private val WatchList.key get() = "watch_${name.lowercase()}"

    private val scheduler get() = context.getSystemService(JobScheduler::class.java)

    /** Wakes up when the list changes, so nothing has to keep running. Such jobs fire once and have to be renewed. */
    fun armListGuard() {
        if (!isOn(LIST_GUARD)) return
        val uri = Settings.System.getUriFor(ListSetting.HYPEROS_NO_FREEZE)
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, ListGuardJob::class.java))
                .addTriggerContentUri(JobInfo.TriggerContentUri(uri, 0))
                .setTriggerContentUpdateDelay(3_000).setTriggerContentMaxDelay(15_000)
                .build(),
        )
    }

    companion object {
        const val LIST_GUARD = "list_guard"
        const val DEVELOPER_NOTICES = "developer_notices"
        const val NAVIGATION_SEARCH = "navigation_search"
        const val POWER_KEY = "power_key"
        const val CONNECTION_CHECK = "connection_check"

        /** On when the user does not want to be told that Shizuku is not running after a restart. */
        const val NO_REMINDER = "no_reminder"

        /** Set right before an update, so that the new version comes back to the front. */
        const val REOPEN = "reopen"
        private const val WATCH_FILE = "watch_file"
        private const val TIDIED_BOOT = "tidied_boot"
        private const val FINISHED_WATCH = "finished_watch"
        private const val JOB_ID = 4201
    }
}

@AndroidEntryPoint
class ListGuardJob : JobService() {
    @Inject lateinit var guard: ListGuard
    @Inject lateinit var standIn: StandIn
    @Inject lateinit var flags: AppFlags
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            runCatching { guard.complete() }
            flags.armListGuard()
            runCatching { standIn.work() }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        flags.armListGuard()
        return false
    }
}

/** Puts back entries that the system dropped while rebuilding one of its lists. */
@Singleton
class ListGuard @Inject constructor(
    private val environment: EnvironmentRepository,
    private val runtime: FeatureRuntime,
    private val shizuku: ShizukuConnection,
    private val modes: ModeStore,
) {
    suspend fun complete() {
        fun ours(entry: SnapshotEntry) = (entry.cell is SettingListItemCell || entry.cell is DozeWhitelistCell) && entry.target == "1"
        if (runtime.snapshots.entries.none(::ours)) return
        // A process that was just started for this has not heard from Shizuku yet.
        if (modes.mode.value == WorkingMode.BASIC) withTimeoutOrNull(5_000) { shizuku.shizukuState.first { it == ShizukuState.READY } }
        environment.refresh()
        runtime.engine.reassert(::ours)
    }
}
