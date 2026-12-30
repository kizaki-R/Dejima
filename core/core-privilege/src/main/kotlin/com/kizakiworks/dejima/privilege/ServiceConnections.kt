// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.IInterface
import android.os.SystemClock
import com.kizakiworks.dejima.api.ShizukuState
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** Holds one bound service and hands it out once it is ready. */
abstract class BoundService<T : IInterface>(private val cast: (IBinder) -> T, private val pauseMs: Long = 0) {
    private val state = MutableStateFlow<T?>(null)

    /** When the last wait came to nothing. Dozens of commands run in a check-up, and each would wait as long again. */
    @Volatile private var failedAt: Long? = null

    protected val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            state.value = binder.takeIf { it.pingBinder() }?.let(cast)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            state.value = null
        }
    }

    protected abstract fun bind()

    protected fun markLost() {
        state.value = null
    }

    protected fun current(): T? = state.value?.let { if (it.asBinder().pingBinder()) it else null.also { markLost() } }

    open suspend fun get(timeoutMs: Long = 8_000): T? {
        current()?.let { return it }
        failedAt?.let { if (SystemClock.elapsedRealtime() - it < pauseMs) return null }
        return withContext(Dispatchers.Main) {
            if (runCatching { bind() }.isFailure) return@withContext null
            withTimeoutOrNull(timeoutMs) { state.filterNotNull().first() }
                .also { failedAt = if (it == null) SystemClock.elapsedRealtime() else null }
        }
    }
}

@Singleton
class ShizukuConnection @Inject constructor(@param:ApplicationContext private val context: Context) :
    BoundService<IPrivilegedService>(IPrivilegedService.Stub::asInterface) {
    private val _state = MutableStateFlow(ShizukuState.NOT_INSTALLED)
    val shizukuState: StateFlow<ShizukuState> = _state.asStateFlow()

    /** UID of the Shizuku server; 0 means it was started with root. */
    val serverUid: Int? get() = if (_state.value == ShizukuState.READY) runCatching { Shizuku.getUid() }.getOrNull() else null

    /** Some brands keep rights from the shell until a second switch in the developer options is on. */
    val limited: Boolean get() = _state.value == ShizukuState.READY && serverUid != 0 &&
        runCatching { Shizuku.checkRemotePermission("android.permission.GRANT_RUNTIME_PERMISSIONS") != PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    private val direct = ShizukuDirect(context.applicationInfo.uid)

    /** The process of Dejima did not come up, although Shizuku runs and lets Dejima in. */
    @Volatile var withoutService = false
        private set

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("shizuku")
            .version(SERVICE_VERSION)
    }

    init {
        Shizuku.addBinderReceivedListenerSticky {
            withoutService = false
            refresh()
        }
        Shizuku.addBinderDeadListener {
            withoutService = false
            markLost()
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        refresh()
    }

    fun refresh() {
        _state.value = when {
            // The server answers before it has registered this app, and throws until then. The listener above follows up.
            runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> runCatching {
                when {
                    Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
                    else -> ShizukuState.NOT_GRANTED
                }
            }.getOrDefault(ShizukuState.NOT_RUNNING)
            isManagerInstalled() -> ShizukuState.NOT_RUNNING
            else -> ShizukuState.NOT_INSTALLED
        }
    }

    fun requestPermission() {
        refresh()
        if (_state.value == ShizukuState.NOT_GRANTED) runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    /** Waits once. From then on Shizuku itself does the work, unless the process turns up after all. */
    override suspend fun get(timeoutMs: Long): IPrivilegedService? {
        current()?.let {
            withoutService = false
            return it
        }
        if (!withoutService) super.get(timeoutMs.coerceAtMost(START_MS))?.let { return it }
        if (_state.value != ShizukuState.READY) return null
        withoutService = true
        return direct
    }

    /** Whether another process would only be waited for in vain. */
    val cannotStart: Boolean get() = withoutService && current() == null

    /** Has Shizuku itself run a few lines for the shell. Returns when they are done. */
    internal fun run(script: String) {
        val process = direct.start(arrayOf("sh", "-c", script), true)
        process.outputStream.close()
        process.inputStream.use { it.readBytes() }
        process.waitFor()
    }

    /** Asks once more, so that a report finds the reason in the log of the phone. */
    suspend fun serviceStarts(): Boolean = (super.get(START_MS) != null).also { if (it) withoutService = false }

    override fun bind() {
        check(_state.value == ShizukuState.READY) { "Shizuku is not ready" }
        Shizuku.bindUserService(args, connection)
    }

    private fun isManagerInstalled() = runCatching {
        context.packageManager.getPackageInfo(MANAGER_PACKAGE, 0)
    }.isSuccess

    companion object {
        const val MANAGER_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 4210

        /** Usually takes less than a second. */
        private const val START_MS = 5_000L

        /** Increase whenever the AIDL or its implementation changes, otherwise an old process keeps running. */
        private const val SERVICE_VERSION = 1
    }
}

@Singleton
class RootConnection @Inject constructor(@param:ApplicationContext private val context: Context) :
    BoundService<IPrivilegedService>(IPrivilegedService.Stub::asInterface, pauseMs = 60_000) {
    private var bound = false

    /** Shows the root manager's prompt when the user has not decided yet, so only call it in root mode. */
    suspend fun requestRoot(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (Shell.isAppGrantedRoot() == false) Shell.getCachedShell()?.close()
            Shell.getShell().isRoot
        }.getOrDefault(false)
    }

    override fun bind() {
        check(Shell.isAppGrantedRoot() == true) { "root is not granted" }
        RootService.bind(Intent(context, DejimaRootService::class.java), connection)
        bound = true
    }

    /** Ends the process with root rights, which nobody needs once the user has left root mode. */
    suspend fun release() = withContext(Dispatchers.Main) {
        if (!bound) return@withContext
        bound = false
        RootService.unbind(connection)
        markLost()
    }
}
