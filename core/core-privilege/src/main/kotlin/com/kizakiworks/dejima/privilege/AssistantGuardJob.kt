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
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Stopping Google's speech service makes Android drop the assistant in the same moment, and with it Circle to Search
 * and the power key. Seen on HyperOS 4. This wakes up when the setting changes, so nothing has to keep running.
 */
@AndroidEntryPoint
class AssistantGuardJob : JobService() {
    @Inject lateinit var maintenance: Maintenance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            runCatching { maintenance.restoreDroppedAssistant() }
            // Fires once and has to be renewed.
            schedule(this@AssistantGuardJob)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        schedule(this)
        return false
    }

    companion object {
        private const val JOB_ID = 4205

        fun arm(context: Context) {
            if (context.getSystemService(JobScheduler::class.java).getPendingJob(JOB_ID) == null) schedule(context)
        }

        private fun schedule(context: Context) {
            context.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, AssistantGuardJob::class.java))
                    .addTriggerContentUri(JobInfo.TriggerContentUri(Settings.Secure.getUriFor("voice_interaction_service"), 0))
                    .setTriggerContentUpdateDelay(1_000).setTriggerContentMaxDelay(5_000)
                    .build(),
            )
        }
    }
}
