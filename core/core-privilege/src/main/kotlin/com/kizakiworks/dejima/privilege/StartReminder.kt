// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Only worth a notification when something the user turned on stands still without Shizuku. */
internal fun needsReminder(on: Boolean, mode: WorkingMode, shizuku: ShizukuState, inUse: Boolean) =
    on && inUse && mode == WorkingMode.BASIC && shizuku == ShizukuState.NOT_RUNNING

/** After a restart, says that Shizuku still has to be started. Shows nothing unless the user allowed notifications. */
@Singleton
class StartReminder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
    private val flags: AppFlags,
    private val runtime: FeatureRuntime,
) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    fun check() {
        shizuku.refresh()
        val inUse = !flags.tasks.isEmpty || flags.isOn(AppFlags.LIST_GUARD) || runtime.engine.hasTransientLeftOver()
        if (!needsReminder(!flags.isOn(AppFlags.NO_REMINDER), modes.mode.value, shizuku.shizukuState.value, inUse)) return
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.remind_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val text = context.getString(R.string.remind_notice_text)
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_restore_notice).setContentIntent(open).setAutoCancel(true)
                .setContentTitle(context.getString(R.string.remind_notice_title)).setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).build(),
        )
    }

    fun dismiss() = manager.cancel(ID)

    private companion object {
        const val CHANNEL = "start_shizuku"
        const val ID = 2
    }
}

/** Leaves Shizuku a few minutes to start on its own. */
@AndroidEntryPoint
class StartReminderJob : JobService() {
    @Inject lateinit var reminder: StartReminder
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            // A process that was just started for this has not heard from Shizuku yet.
            delay(5_000)
            runCatching { reminder.check() }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return true
    }

    companion object {
        private const val JOB_ID = 4203
        private const val WAIT_MS = 180_000L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, StartReminderJob::class.java)).setMinimumLatency(WAIT_MS).setOverrideDeadline(WAIT_MS).build(),
            )
        }
    }
}
