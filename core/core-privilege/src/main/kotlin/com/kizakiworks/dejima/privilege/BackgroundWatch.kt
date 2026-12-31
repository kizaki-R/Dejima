// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Everything the background part is asked to do. */
data class WatchTasks(
    val navigation: Boolean = false,
    val powerKey: Boolean = false,
    val connection: Boolean = false,
    val apps: Map<WatchList, Set<String>> = emptyMap(),
) {
    val isEmpty get() = !navigation && !powerKey && !connection && apps.all { (list, picked) -> picked.isEmpty() || list.isTarget }
    fun apps(list: WatchList) = apps[list].orEmpty()
    fun with(list: WatchList, pkg: String, on: Boolean) =
        copy(apps = apps + (list to if (on) apps(list) + pkg else apps(list) - pkg))
}

/** Starts and stops the part that keeps working while the app is closed. It outlives the app, but not a restart of the phone. */
@Singleton
class BackgroundWatch @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
    private val flags: AppFlags,
    private val direct: DirectSettings,
) {
    private val lock = Mutex()

    /** A new version for every installation, otherwise the process of the old app keeps running. */
    private val version = (context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime / 1000).toInt()
    private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuBackgroundWatch::class.java.name))
        .daemon(true).processNameSuffix("watch").version(version)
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

    /** Only for phones where Shizuku cannot start it, because then nobody but the program itself keeps it for the app. */
    private val viaCommand = object : BoundService<IBackgroundWatch>(IBackgroundWatch.Stub::asInterface, pauseMs = 60_000) {
        private val component = ComponentName(context.packageName, WatchStarter.ENTRY)

        override fun bind() {
            val token = UUID.randomUUID().toString()
            WatchProvider.onArrived = { arrived, binder -> if (arrived == token) connection.onServiceConnected(component, binder) }
            run(WatchStarter.startCommand(context.applicationInfo.sourceDir, context.packageName, flags.watchFile, version, token))
        }

        fun stop() {
            // Nothing was ever started, or it is not the shell's.
            if (File("${flags.watchFile}.owner").exists()) run(WatchStarter.stopCommand(context.packageName, flags.watchFile))
            markLost()
        }

        /** Not waited for: starting takes seconds, and the answer comes another way. */
        private fun run(script: String) {
            thread(name = "dejima-start", isDaemon = true) {
                runCatching { shizuku.run(script) }.onFailure { Log.w(LogFollower.LOG_TAG, "start", it) }
            }
        }
    }

    private suspend fun overShizuku(): IBackgroundWatch? {
        if (shizuku.shizukuState.value != ShizukuState.READY) return null
        if (!shizuku.cannotStart) viaShizuku.get()?.let { return it }
        return viaCommand.get()
    }

    /**
     * Leaves exactly one running with the access of the current mode, or none.
     *
     * @return why it is not running although it should, or null
     */
    suspend fun sync(tasks: WatchTasks = flags.tasks): String? = lock.withLock {
        val wanted = !tasks.isEmpty && modes.mode.value != WorkingMode.NONE
        val root = wanted && modes.mode.value == WorkingMode.FULL && Shell.isAppGrantedRoot() == true
        withContext(Dispatchers.Main) {
            // Neither may ask for access just to find out that there is nothing to stop.
            if ((!wanted || root) && shizuku.shizukuState.value == ShizukuState.READY) {
                runCatching { viaShizuku.stop() }
                runCatching { viaCommand.stop() }
            }
            if (!root && Shell.isAppGrantedRoot() == true) runCatching { viaRoot.stop() }
        }
        if (tasks.isEmpty) return null
        val service = when {
            root -> viaRoot.get()
            wanted -> overShizuku()
            else -> null
        }
        withContext(Dispatchers.IO) {
            val answer = runCatching {
                service?.run {
                    val refused = configure(
                        tasks.navigation, tasks.powerKey, tasks.apps(WatchList.POWER_TARGET).firstOrNull().orEmpty(), tasks.connection, tasks.apps(WatchList.DEVELOPER).toList(), tasks.apps(WatchList.ACCESSIBILITY).toList(),
                        tasks.apps(WatchList.ASSISTANT).toList(), tasks.apps(WatchList.ASSISTANT_TARGET).firstOrNull().orEmpty(),
                        tasks.apps(WatchList.WAKE).toList(), flags.watchFile, flags.finishedWatch,
                    )
                    refused to (refused != null || isWatching)
                }
            }.getOrNull()
            if (answer?.second == true) {
                answer.first
            } else {
                finishAsApp()
                NOT_STARTED
            }
        }
    }

    /** What the background part noticed and decided since it started. Nothing is asked when no feature needs it. */
    suspend fun events(): List<String> = lock.withLock {
        if (flags.tasks.isEmpty) return listOf("no feature needs the background part")
        val service = when {
            modes.mode.value == WorkingMode.NONE -> null
            modes.mode.value == WorkingMode.FULL && Shell.isAppGrantedRoot() == true -> viaRoot.get()
            else -> overShizuku()
        } ?: return listOf("cannot be reached")
        withContext(Dispatchers.IO) {
            runCatching { listOf("running: ${service.isWatching}") + service.events() }.getOrElse { listOf("no answer: ${it.message}") }
        }
    }

    /**
     * A phone that restarted while something was hidden cannot start Shizuku over USB before this is undone.
     *
     * @return whether anything had to be put back
     */
    internal fun finishAsApp(): Boolean {
        val file = File(flags.watchFile)
        // The app may read the file but not remove it, so it has to remember which one it is done with.
        if (!direct.granted || !file.canRead() || file.lastModified() == flags.finishedWatch) return false
        var changed = false
        val done = runCatching { file.readLines() }.getOrDefault(emptyList()).filter { '=' in it }.map { line ->
            if (line.startsWith("${DeveloperTraces.MASK}=")) {
                val adb = SettingCell(SettingsNamespace.GLOBAL, DeveloperTraces.ADB.substringAfter('/'))
                return@map direct.read(adb) != CellRead.Known(DeveloperTraces.MASKED) || direct.write(adb, DeveloperTraces.ON) == null
            }
            val (space, key) = line.substringBefore('=').split('/').takeIf { it.size == 2 } ?: return@map true
            val cell = SettingCell(SettingsNamespace.entries.firstOrNull { it.cli == space } ?: return@map true, key)
            val before = line.substringAfter('=')
            if (direct.read(cell) == CellRead.Known(before)) return@map true
            (direct.write(cell, before) == null).also { if (it) changed = true }
        }
        if (done.all { it }) flags.finishedWatch = file.lastModified()
        return changed
    }

    companion object { const val NOT_STARTED = "the background part did not start" }
}
