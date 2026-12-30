// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.os.Bundle
import android.os.SystemClock
import com.kizakiworks.dejima.prefs.HookFlags

/**
 * Opens Circle to Search where HONOR's navigation bar would call YOYO, which can therefore stay switched on. Runs inside
 * the system interface. When Google is not the assistant, the original call goes ahead. The parameters come from MiCTS
 * by parallelcc (GPL-3.0); see NOTICE.
 */
class NavigationSearchHook : SystemHook(HookFlags.NAVIGATION_SEARCH) {
    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        val manager = loader.find("com.android.systemui.assist.HwAssistManager") ?: return 0
        val methods = manager.methods("startYOYOAssist") {
            it.returnsBoolean() && it.parameterTypes.contentEquals(arrayOf(Bundle::class.java))
        }
        methods.forEach { method ->
            runtime.before(method, "navigation_search") {
                runtime.refresh()
                if (!runtime.isOn(flag) || !showSearch()) return@before Decision.Continue
                runtime.hit(flag)
                Decision.Return(true)
            }
        }
        return methods.size
    }

    private fun showSearch(): Boolean {
        val context = processContext() ?: return false
        val assistant = android.provider.Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
        if (assistant?.startsWith("$GOOGLE_APP/") != true) return false
        val extras = Bundle().apply {
            putLong("invocation_time_ms", SystemClock.elapsedRealtime())
            putInt("omni.entry_point", 1)
        }
        return VoiceSession.show("showSessionFromSession", extras, BY_GESTURE_WITH_SCREENSHOT)
    }

    private companion object {
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val BY_GESTURE_WITH_SCREENSHOT = 7
    }
}
