package com.kizakiworks.dejima.privilege

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.safety.RestoreOutcome
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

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
) {
    private val lock = Mutex()

    suspend fun run(): Boolean {
        environment.refresh()
        return tidy()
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
        }
        flags.armListGuard()
        // Also stops it when the mode no longer allows it.
        if (!flags.tasks.isEmpty) runCatching { watch.sync() }
        if (Capability.BOOT_MODULE in env.capabilities) {
            rootModule.renewStaleOverlay()
            rootModule.trustUpdatedShizuku()
        }
        reopen()
        !runtime.engine.hasTransientLeftOver()
    }

    /** An update that needed no confirmation closes the app without a word. */
    private suspend fun reopen() {
        if (!flags.isOn(AppFlags.REOPEN)) return
        flags.set(AppFlags.REOPEN, false)
        flags.updateFile.delete()
        executor.exec(Command("cmd", "activity", "start-activity", "--user", "0", "-n", "${HookContract.APPLICATION_ID}/.MainActivity"))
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
                maintenance.run()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            // Waits longer after every attempt.
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return true
    }

    companion object {
        private const val JOB_ID = 4202

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            // Phones announce a start twice, before and after the first unlock. A second request would stop the first.
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, MaintenanceJob::class.java))
                    .setMinimumLatency(1_000).setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build(),
            )
        }
    }
}
