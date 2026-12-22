package com.kizakiworks.dejima.privilege

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.ShizukuState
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
import javax.inject.Inject
import javax.inject.Singleton

/** Things Dejima itself keeps doing in the background. */
@Singleton
class AppFlags @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("app_flags", Context.MODE_PRIVATE)

    fun isOn(flag: String): Boolean = prefs.getBoolean(flag, false)

    fun set(flag: String, on: Boolean) {
        prefs.edit(commit = true) { putBoolean(flag, on) }
        if (flag == LIST_GUARD) if (on) armListGuard() else scheduler.cancel(JOB_ID)
    }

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
        private const val JOB_ID = 4201
    }
}

@AndroidEntryPoint
class ListGuardJob : JobService() {
    @Inject lateinit var guard: ListGuard
    @Inject lateinit var flags: AppFlags
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            runCatching { guard.complete() }
            flags.armListGuard()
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

/** Puts back entries that the system dropped while rebuilding its list. */
@Singleton
class ListGuard @Inject constructor(
    private val environment: EnvironmentRepository,
    private val runtime: FeatureRuntime,
    private val shizuku: ShizukuConnection,
    private val modes: ModeStore,
) {
    suspend fun complete() {
        fun ours(entry: SnapshotEntry) = entry.cell is SettingListItemCell && entry.target == "1"
        if (runtime.snapshots.entries.none(::ours)) return
        // A process that was just started for this has not heard from Shizuku yet.
        if (modes.mode.value == WorkingMode.SHIZUKU) withTimeoutOrNull(5_000) { shizuku.shizukuState.first { it == ShizukuState.READY } }
        environment.refresh()
        runtime.engine.reassert(::ours)
    }
}
