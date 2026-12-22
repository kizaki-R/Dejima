package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the background part is asked to do. */
data class WatchTasks(val navigation: Boolean = false, val apps: Map<WatchList, Set<String>> = emptyMap()) {
    val isEmpty get() = !navigation && apps.values.all { it.isEmpty() }
    fun apps(list: WatchList) = apps[list].orEmpty()
    fun with(list: WatchList, pkg: String, on: Boolean) =
        copy(apps = apps + (list to if (on) apps(list) + pkg else apps(list) - pkg))
}

/** Starts and stops the part that keeps working while the app is closed. It outlives the app, but not a restart of the phone. */
@Singleton
class BackgroundWatch @Inject constructor(
    @ApplicationContext context: Context,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
    private val flags: AppFlags,
    private val direct: DirectSettings,
) {
    private val lock = Mutex()

    private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuBackgroundWatch::class.java.name))
        .daemon(true).processNameSuffix("watch").version(VERSION)
    private val rootIntent = Intent(context, BackgroundWatchRootService::class.java).addCategory(RootService.CATEGORY_DAEMON_MODE)

    private val viaShizuku = object : BoundService<IBackgroundWatch>(IBackgroundWatch.Stub::asInterface) {
        override fun bind() = Shizuku.bindUserService(args, connection)
        fun stop() {
            Shizuku.unbindUserService(args, connection, true)
            markLost()
        }
    }
    private val viaRoot = object : BoundService<IBackgroundWatch>(IBackgroundWatch.Stub::asInterface) {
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
    suspend fun sync(tasks: WatchTasks = flags.tasks): String? = lock.withLock {
        val mode = modes.mode.value.takeIf { !tasks.isEmpty && ModeStore.isMainUser }
        withContext(Dispatchers.Main) {
            // Neither may ask for access just to find out that there is nothing to stop.
            if (mode != WorkingMode.SHIZUKU && shizuku.shizukuState.value == ShizukuState.READY) runCatching { viaShizuku.stop() }
            if (mode != WorkingMode.ROOT && Shell.isAppGrantedRoot() == true) runCatching { viaRoot.stop() }
        }
        if (tasks.isEmpty) return null
        val service = when (mode) {
            WorkingMode.SHIZUKU -> if (shizuku.shizukuState.value == ShizukuState.READY) viaShizuku.get() else null
            WorkingMode.ROOT -> viaRoot.get()
            else -> null
        }
        withContext(Dispatchers.IO) {
            val answer = runCatching {
                service?.run {
                    val refused = configure(
                        tasks.navigation, tasks.apps(WatchList.DEVELOPER).toList(), tasks.apps(WatchList.ACCESSIBILITY).toList(), flags.watchFile,
                    )
                    refused to (refused != null || isWatching)
                }
            }.getOrNull()
            if (answer?.second == true) {
                answer.first
            } else {
                finishAsApp()
                "the background part did not start"
            }
        }
    }

    /** A phone that restarted while something was hidden cannot start Shizuku over USB before this is undone. */
    private fun finishAsApp() {
        if (!direct.granted) return
        runCatching { File(flags.watchFile).readLines() }.getOrDefault(emptyList()).filter { '=' in it }.forEach { line ->
            val (space, key) = line.substringBefore('=').split('/').takeIf { it.size == 2 } ?: return@forEach
            val namespace = SettingsNamespace.entries.firstOrNull { it.cli == space } ?: return@forEach
            direct.write(SettingCell(namespace, key), line.substringAfter('='))
        }
    }

    private companion object {
        /** Increase whenever the service changes, otherwise an old process keeps running. */
        const val VERSION = 2
    }
}
