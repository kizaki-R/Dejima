// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import com.kizakiworks.dejima.prefs.HookFlags

/** Removes the "China build" feature before the package manager copies the list. No system file is touched. */
class CnMarkerHook : SystemHook(HookFlags.REMOVE_CN_MARKER) {
    override val bootOnly get() = true

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        val config = loader.find("com.android.server.SystemConfig") ?: return 0
        val methods = config.methods("getAvailableFeatures") { it.parameterCount == 0 && Map::class.java.isAssignableFrom(it.returnType) }
        methods.forEach { method ->
            runtime.before(method, "remove_cn_marker") {
                Decision.Around { result ->
                    runCatching {
                        val features = result as? MutableMap<*, *>
                        if (MARKERS.count { features?.remove(it) != null } > 0) runtime.hit(flag)
                    }.onFailure { runtime.note("remove_cn_marker", it) }
                    result
                }
            }
        }
        return methods.size
    }

    private companion object {
        val MARKERS = listOf("cn.google.services", "com.google.android.feature.services_updater")
    }
}
