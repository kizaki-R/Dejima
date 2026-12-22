package com.kizakiworks.dejima

import android.app.Application
import com.kizakiworks.dejima.api.ShizukuState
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

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // The privileged helper runs in its own process and must not start any of this.
        if (getProcessName() != packageName) return
        CrashLog(this).install()
        Shell.setDefaultBuilder(Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).setTimeout(20))
        hooks.get()
        scope.launch {
            // Shizuku often comes up long after the phone; unfinished restores are repeated then.
            shizuku.get().shizukuState.filter { it == ShizukuState.READY }.collect {
                runCatching { maintenance.get().run() }
            }
        }
    }
}
