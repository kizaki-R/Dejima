// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.edit
import com.kizakiworks.dejima.api.HookList
import com.kizakiworks.dejima.prefs.HookChannel
import com.kizakiworks.dejima.prefs.HookConfig
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class FrameworkInfo(val name: String, val version: String, val api: Int, val scope: Set<String>)

/** App side of the LSPosed module: keeps the configuration and hands it to the code in system_server. */
@Singleton
class HookBridge @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val local = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(HookContract.PREFS_GROUP, Context.MODE_PRIVATE)

    @Volatile private var service: XposedService? = null
    private val _framework = MutableStateFlow<FrameworkInfo?>(null)
    val framework: StateFlow<FrameworkInfo?> = _framework.asStateFlow()

    init {
        // A copy in a second space has its own, empty configuration, which must not replace the real one.
        if (ModeStore.isMainUser) XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(bound: XposedService) {
                service = bound
                refreshFramework()
                // The framework copy may be from an older install or have been reset.
                runCatching { publishAgain() }
            }

            override fun onServiceDied(dead: XposedService) {
                if (service === dead) {
                    service = null
                    _framework.value = null
                }
            }
        })
    }

    fun refreshFramework() {
        _framework.value = service?.let {
            runCatching { FrameworkInfo(it.frameworkName, it.frameworkVersion, it.apiVersion, it.scope.toSet()) }.getOrNull()
        }
    }

    val config: HookConfig get() = HookConfig.decodeOrOff(local.getString(HookContract.KEY_CONFIG, null))

    /** @return null on success, otherwise why the hooks will not see the change */
    @Synchronized
    fun update(block: (HookConfig) -> HookConfig): String? {
        // Based on the time, so it keeps rising even after the app's data was cleared.
        val revision = maxOf(config.revision + 1, (System.currentTimeMillis() / 1000).toInt())
        val next = block(config).copy(revision = revision)
        val problem = publish(next)
        // Running hooks keep what they have, so it must not look here as if they had followed.
        if (problem != null && call(HookChannel.METHOD_STATUS, Bundle()) != null) return problem
        local.edit(commit = true) { putString(HookContract.KEY_CONFIG, HookConfig.encode(next)) }
        return problem
    }

    @Synchronized
    private fun publishAgain() = publish(config)

    fun apps(list: HookList): Set<String> = when (list) {
        HookList.PUSH -> config.pushApps
        HookList.STEALTH -> config.stealthApps
        HookList.STEALTH_ACCESSIBILITY -> config.stealthAccessibilityApps
    }

    fun setApp(list: HookList, pkg: String, on: Boolean): String? = update { c ->
        val next = if (on) apps(list) + pkg else apps(list) - pkg
        when (list) {
            HookList.PUSH -> c.copy(pushApps = next)
            HookList.STEALTH -> c.copy(stealthApps = next)
            HookList.STEALTH_ACCESSIBILITY -> c.copy(stealthAccessibilityApps = next)
        }
    }

    private fun publish(config: HookConfig): String? {
        val bound = service ?: return "LSPosed is not connected"
        val text = HookConfig.encode(config)
        val saved = runCatching {
            bound.getRemotePreferences(HookContract.PREFS_GROUP).edit().putString(HookContract.KEY_CONFIG, text).commit()
        }.getOrElse { return it.message ?: it.javaClass.simpleName }
        if (!saved) return "LSPosed refused the configuration"
        // Best effort: without a running hook the stored copy is picked up on the next boot.
        call(HookChannel.METHOD_CONFIG, Bundle().apply { putString(HookChannel.KEY_CONFIG, text) })
        return null
    }

    /** Null means the hook is not running inside system_server right now. */
    suspend fun status(): HookStatus? = withContext(Dispatchers.IO) {
        HookStatus.decode(call(HookChannel.METHOD_STATUS, Bundle())?.getString(HookChannel.KEY_STATUS))
    }

    private fun call(method: String, extras: Bundle): Bundle? = runCatching {
        context.contentResolver.call(Uri.parse("content://${HookChannel.AUTHORITY}"), method, null, extras)
    }.getOrNull()
}
