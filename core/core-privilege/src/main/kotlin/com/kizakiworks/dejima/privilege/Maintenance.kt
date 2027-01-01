// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.os.Process
import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.safety.RestoreOutcome
import com.kizakiworks.dejima.safety.SnapshotEntry
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Shizuku does not wake the apps that wait for it when it starts, so background work has to be tried again. */
internal fun mustWait(tasks: WatchTasks, mode: WorkingMode, capabilities: Set<Capability>) =
    !tasks.isEmpty && mode != WorkingMode.NONE && Capability.SHELL !in capabilities

/**
 * Shizuku hands its connection only to apps that become active after it started. The system keeps this one active all
 * the time while it listens to notifications, so without a new process it would wait for ever.
 */
internal fun startsAfresh(mode: WorkingMode, state: ShizukuState, screens: Int) =
    mode == WorkingMode.BASIC && state == ShizukuState.NOT_RUNNING && screens == 0

/** Half a minute more after every attempt, which stays well below what Android allows an app that is hardly ever opened. */
internal fun retryDelay(attempt: Int) = if (attempt <= 0) 1_000L else attempt * 30_000L

/**
 * Without a speech recogniser Android forgets the assistant with every start, but only in this one setting. Any other
 * value means that somebody picked another assistant, and that is left alone.
 */
internal fun wasForgotten(entry: SnapshotEntry, now: CellRead) = entry.cell == ASSISTANT_SERVICE && wasEmptied(entry, now)

/** HyperOS clears a name it does not know with every start, and then shows the power menu as well. */
internal fun wasCleared(entry: SnapshotEntry, now: CellRead) = entry.cell == POWER_KEY && wasEmptied(entry, now)

private fun wasEmptied(entry: SnapshotEntry, now: CellRead) =
    !entry.target.isNullOrEmpty() && now is CellRead.Known && now.value.isNullOrEmpty()

/** While the phone is in use the user may also want no assistant at all. Android empties both settings then. */
internal fun wasDropped(entry: SnapshotEntry, now: CellRead, assistant: CellRead) =
    wasForgotten(entry, now) && assistant is CellRead.Known && assistant.value?.substringBefore('/') == entry.target?.substringBefore('/')

private val ASSISTANT_SERVICE = SettingCell(SettingsNamespace.SECURE, "voice_interaction_service")
private val ASSISTANT = SettingCell(SettingsNamespace.SECURE, "assistant")
private val POWER_KEY = SettingCell(SettingsNamespace.SYSTEM, "long_press_power_key")
private val HELD_LINE = SettingCell(SettingsNamespace.SECURE, "NavLongPress")
private val NO_FREEZE = SettingCell(SettingsNamespace.SYSTEM, ListSetting.HYPEROS_NO_FREEZE)
private val OWN_ALARMS = DozeWhitelistCell(HookContract.APPLICATION_ID)

/** Features that were applied before 0.4.9 and count on alarms of Dejima, which HyperOS 4 puts off without the exemption. */
internal fun lackingAlarms(entries: List<SnapshotEntry>): List<String> = entries.groupBy { it.owner }.filterValues { own ->
    val cells = own.map { it.cell }
    SettingListItemCell(NO_FREEZE, HookContract.APPLICATION_ID) in cells && OWN_ALARMS !in cells && cells.any {
        it == AppFlagCell(AppFlags.CONNECTION_CHECK) || it is WatchAppCell && it.list == WatchList.WAKE ||
            it == SettingListItemCell(NO_FREEZE, "com.google.android.gms")
    }
}.keys.toList()

/** Housekeeping after a start, and again as soon as Shizuku or root becomes available. */
@Singleton
class Maintenance @Inject constructor(
    private val environment: EnvironmentRepository,
    private val runtime: FeatureRuntime,
    private val rootModule: RootModuleManager,
    private val flags: AppFlags,
    private val guard: ListGuard,
    private val watch: BackgroundWatch,
    private val devices: DeviceRepository,
    private val executor: ModeAwareExecutor,
    private val notice: RestoreNotice,
    private val reminder: StartReminder,
    private val shizuku: ShizukuConnection,
    private val modes: ModeStore,
    private val direct: DirectSettings,
    private val standIn: StandIn,
) {
    private val lock = Mutex()

    /** How many screens of the app the user can see. */
    val screens = AtomicInteger()

    val wantsFreshStart: Boolean get() = startsAfresh(modes.mode.value, shizuku.shizukuState.value, screens.get())

    suspend fun run(): Boolean {
        environment.refresh()
        return tidy()
    }

    /**
     * Shizuku reports to an app only once that app does something, which takes a moment. Ending the job before that
     * lets HyperOS freeze the app again, and the report never arrives.
     */
    suspend fun runInBackground(): Boolean {
        if (run()) return true
        withTimeoutOrNull(REPORT_MS) { shizuku.shizukuState.first { it == ShizukuState.READY } } ?: return false
        return run()
    }

    /**
     * Works with the access found by the last refresh. Temporary changes are only undone after a restart, not while
     * the user is still using them.
     *
     * @return false when something is left that more access could finish
     */
    suspend fun tidy(): Boolean = lock.withLock {
        val env = environment.status.value
        // Needs nothing but the app itself, so it comes first and does not wait for Shizuku.
        var restored = flags.tidiedBoot != devices.bootCount && watch.finishAsApp()
        flags.tidiedBoot = devices.bootCount
        if (runtime.engine.hasTransientLeftOver()) {
            restored = runtime.engine.rollbackTransient().steps.any { it.outcome == RestoreOutcome.RESTORED } || restored
        }
        if (restored) notice.show()
        if (Capability.SHELL in env.capabilities) {
            reminder.dismiss()
            runCatching { guard.complete() }
            runCatching { restoreAssistant() }
            runCatching { restorePowerKey() }
            runCatching { renewHeldLine() }
            // Before the next alarm is set, because only then does it count.
            runCatching { lackingAlarms(runtime.snapshots.entries).forEach { runtime.engine.apply(it, listOf(Change(OWN_ALARMS, "1"))) } }
            runCatching { standIn.prepare() }
            runCatching { standIn.handBack() }
        } else {
            runCatching { standIn.work() }
        }
        flags.armListGuard()
        // Also stops it when the mode no longer allows it.
        if (!flags.tasks.isEmpty) runCatching { watch.sync() }
        if (Capability.BOOT_MODULE in env.capabilities) {
            rootModule.renewStaleOverlay()
            rootModule.trustUpdatedShizuku()
        }
        reopen()
        !runtime.engine.hasTransientLeftOver() && !mustWait(flags.tasks, env.mode, env.capabilities)
    }

    /** Up to 0.4.7 the word was one that HyperOS replaces as soon as its page for navigation is opened. */
    private suspend fun renewHeldLine() {
        runtime.snapshots.entries.filter { it.cell == HELD_LINE && it.target == "none" }.forEach { runtime.engine.apply(it.owner, listOf(Change(HELD_LINE, "None"))) }
    }

    private suspend fun restoreAssistant() {
        val now = runtime.context.read(ASSISTANT_SERVICE)
        runtime.engine.reassert { wasForgotten(it, now) }
    }

    private suspend fun restorePowerKey() {
        val now = runtime.context.read(POWER_KEY)
        runtime.engine.reassert { wasCleared(it, now) }
    }

    /** Needs no Shizuku where the app may change settings itself. */
    suspend fun restoreDroppedAssistant() {
        if (!direct.granted && modes.mode.value == WorkingMode.BASIC) withTimeoutOrNull(REPORT_MS) { shizuku.shizukuState.first { it == ShizukuState.READY } }
        environment.refresh()
        val now = runtime.context.read(ASSISTANT_SERVICE)
        val assistant = runtime.context.read(ASSISTANT)
        runtime.engine.reassert { wasDropped(it, now, assistant) }
    }

    /** An update that needed no confirmation closes the app without a word. */
    private suspend fun reopen() {
        if (!flags.isOn(AppFlags.REOPEN)) return
        flags.set(AppFlags.REOPEN, false)
        flags.updateFile.delete()
        executor.exec(Command("cmd", "activity", "start-activity", "--user", "0", "-n", "${HookContract.APPLICATION_ID}/.MainActivity"))
    }

    private companion object {
        const val REPORT_MS = 10_000L
    }
}

/** Getting root or Shizuku right after a start can take longer than a broadcast may run, so a job does the work. */
@AndroidEntryPoint
class MaintenanceJob : JobService() {
    @Inject lateinit var maintenance: Maintenance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            val done = try {
                maintenance.runInBackground()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            jobFinished(params, false)
            if (!done) {
                plan(this@MaintenanceJob, params.extras.getInt(ATTEMPT) + 1)
                // Time for what is still being written, and for the user to have opened the app.
                delay(SETTLE_MS)
                if (maintenance.wantsFreshStart) Process.killProcess(Process.myPid())
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return true
    }

    companion object {
        private const val JOB_ID = 4202
        private const val ATTEMPT = "attempt"
        private const val SETTLE_MS = 1_000L

        /** @param updated the app was replaced, so a job that still waits was planned by the old version, in its own way */
        fun schedule(context: Context, updated: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            // Phones announce a start twice, before and after the first unlock. A second request would stop the first.
            if (!updated && scheduler.getPendingJob(JOB_ID) != null) return
            plan(context, 0)
        }

        /** Not left to the retry of the system: that one has no deadline and may wait half an hour for other jobs. */
        private fun plan(context: Context, attempt: Int) {
            val delay = retryDelay(attempt)
            context.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, MaintenanceJob::class.java)).setMinimumLatency(delay).setOverrideDeadline(delay)
                    .setExtras(PersistableBundle().apply { putInt(ATTEMPT, attempt) }).build(),
            )
        }
    }
}
