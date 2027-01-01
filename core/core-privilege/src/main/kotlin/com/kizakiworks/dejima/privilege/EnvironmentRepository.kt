// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.EnvironmentStatus
import com.kizakiworks.dejima.api.RootProvider
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class EnvironmentRepository @Inject constructor(
    private val modeStore: ModeStore,
    private val shizuku: ShizukuConnection,
    private val root: RootConnection,
    private val direct: DirectSettings,
    private val hooks: HookBridge,
    // The module manager runs commands, which in turn need this repository.
    private val rootModule: Provider<RootModuleManager>,
) {
    private val lock = Mutex()
    private val _status = MutableStateFlow(EnvironmentStatus(mode = modeStore.mode.value))
    val status: StateFlow<EnvironmentStatus> = _status.asStateFlow()

    private val _hookStatus = MutableStateFlow<HookStatus?>(null)
    val hookStatus: StateFlow<HookStatus?> = _hookStatus.asStateFlow()

    /** Asks for root only when the user chose the mode that needs it. */
    suspend fun refresh(): EnvironmentStatus = lock.withLock {
        val mode = modeStore.mode.value
        if (!ModeStore.isMainUser) return@withLock EnvironmentStatus(mode = mode).also { _status.value = it }
        shizuku.refresh()
        hooks.refreshFramework()
        if (mode != WorkingMode.FULL) root.release()
        val rootGranted = mode == WorkingMode.FULL && root.requestRoot()
        val hook = hooks.status()
        _hookStatus.value = hook
        val module = if (rootGranted) rootModule.get().inspect() else null
        EnvironmentStatus(
            mode = mode,
            shizuku = shizuku.shizukuState.value,
            shizukuUid = shizuku.serverUid,
            rootGranted = rootGranted,
            rootProvider = if (rootGranted) module?.provider ?: RootProvider.UNKNOWN else null,
            hasSecureSettings = direct.granted,
            bootModuleActive = module?.active == true,
            bootModuleOld = module?.runsOldScripts == true,
            lsposedConnected = hooks.framework.value != null,
            systemHookLoaded = hook != null,
            sixGhz = rootModule.get().sixGhz(rootGranted),
        ).also { _status.value = it }
    }
}
