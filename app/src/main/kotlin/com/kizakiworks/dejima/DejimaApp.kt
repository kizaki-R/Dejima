// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import android.app.Activity
import android.app.Application
import android.content.res.Resources
import android.os.Bundle
import android.util.Log
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.features.UpdateWatch
import com.kizakiworks.dejima.privilege.AssistantGuardJob
import com.kizakiworks.dejima.privilege.HookBridge
import com.kizakiworks.dejima.privilege.Maintenance
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.report.CrashLog
import com.topjohnwu.superuser.Shell
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@HiltAndroidApp
class DejimaApp : Application() {
    @Inject lateinit var maintenance: Lazy<Maintenance>
    @Inject lateinit var shizuku: Lazy<ShizukuConnection>
    @Inject lateinit var hooks: Lazy<HookBridge>
    @Inject lateinit var updates: Lazy<UpdateWatch>

    private var spoken: Resources? = null

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // The privileged helper runs in its own process and must not start any of this.
        if (getProcessName() != packageName) return
        CrashLog(this).install()
        speak()
        Shell.setDefaultBuilder(Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).setTimeout(20))
        hooks.get()
        registerActivityLifecycleCallbacks(Screens())
        scope.launch { runCatching { updates.get().plan() }.onFailure { Log.w("Dejima", "update job", it) } }
        scope.launch { runCatching { AssistantGuardJob.arm(this@DejimaApp) }.onFailure { Log.w("Dejima", "assistant job", it) } }
        scope.launch {
            // Shizuku often comes up long after the phone; unfinished restores are repeated then.
            shizuku.get().shizukuState.filter { it == ShizukuState.READY }.collect {
                runCatching { maintenance.get().run() }
            }
        }
    }

    override fun getResources(): Resources = spoken ?: super.getResources()

    /** Notifications and mails are written with these resources, not with those of a screen. */
    fun speak() {
        spoken = AppLanguage.override(this)?.let { baseContext.createConfigurationContext(it).resources }
    }

    private inner class Screens : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) { maintenance.get().screens.incrementAndGet() }
        override fun onActivityStopped(activity: Activity) { maintenance.get().screens.decrementAndGet() }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
