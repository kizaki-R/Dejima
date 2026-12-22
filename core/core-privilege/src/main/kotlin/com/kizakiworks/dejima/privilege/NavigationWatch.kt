package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** Starts and stops the part that waits for a held navigation bar. It outlives the app, but not a restart of the phone. */
@Singleton
class NavigationWatch @Inject constructor(
    @ApplicationContext context: Context,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
) {
    private val lock = Mutex()

    private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuNavigationWatch::class.java.name))
        .daemon(true).processNameSuffix("navigation").version(VERSION)
    private val rootIntent = Intent(context, NavigationWatchRootService::class.java).addCategory(RootService.CATEGORY_DAEMON_MODE)

    private val viaShizuku = object : BoundService<INavigationWatch>(INavigationWatch.Stub::asInterface) {
        override fun bind() = Shizuku.bindUserService(args, connection)
        fun stop() {
            Shizuku.unbindUserService(args, connection, true)
            markLost()
        }
    }
    private val viaRoot = object : BoundService<INavigationWatch>(INavigationWatch.Stub::asInterface) {
        override fun bind() {
            check(Shell.isAppGrantedRoot() == true) { "root is not granted" }
            RootService.bind(rootIntent, connection)
        }

        fun stop() {
            RootService.stop(rootIntent)
            markLost()
        }
    }

    /**
     * Leaves exactly one running with the access of the current mode, or none.
     *
     * @return why it is not running although it should, or null
     */
    suspend fun sync(on: Boolean): String? = lock.withLock {
        val mode = modes.mode.value.takeIf { on && ModeStore.isMainUser }
        withContext(Dispatchers.Main) {
            // Neither may ask for access just to find out that there is nothing to stop.
            if (mode != WorkingMode.SHIZUKU && shizuku.shizukuState.value == ShizukuState.READY) runCatching { viaShizuku.stop() }
            if (mode != WorkingMode.ROOT && Shell.isAppGrantedRoot() == true) runCatching { viaRoot.stop() }
        }
        if (!on) return null
        val service = when (mode) {
            WorkingMode.SHIZUKU -> if (shizuku.shizukuState.value == ShizukuState.READY) viaShizuku.get() else null
            WorkingMode.ROOT -> viaRoot.get()
            else -> null
        }
        val watching = withContext(Dispatchers.IO) { runCatching { service?.isWatching }.getOrNull() }
        if (watching == true) null else "the background part did not start"
    }

    private companion object {
        /** Increase whenever the service changes, otherwise an old process keeps running. */
        const val VERSION = 1
    }
}
