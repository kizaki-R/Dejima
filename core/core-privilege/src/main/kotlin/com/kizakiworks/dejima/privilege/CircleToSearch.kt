// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Opens Circle to Search through the active assistant. Works without any permission as long as the Google app is the
 * assistant. The parameters come from MiCTS by parallelcc (GPL-3.0); see NOTICE.
 */
object CircleToSearch {
    enum class Result { STARTED, NO_ASSISTANT, FAILED }

    private const val SERVICE = "com.android.internal.app.IVoiceInteractionManagerService"
    private const val GOOGLE = "com.google.android.googlequicksearchbox/"

    /** With assist data and a screenshot, started by a gesture. */
    private const val FLAGS = 7

    /** With assist data and a screenshot, the same as Android itself asks for when the power key is held. */
    private const val ASSISTANT_FLAGS = 3
    private const val LONG_PRESS_POWER = 6

    /**
     * Whether somebody else would be asked. YOYO answers with a window that shows nothing and takes every touch until
     * the user goes back. A phone that does not tell counts as ready.
     */
    fun isAnotherAssistant(service: String?) = !service.isNullOrBlank() && service != "null" && !service.startsWith(GOOGLE)

    fun start(context: Context): Result {
        val service = runCatching { Settings.Secure.getString(context.contentResolver, "voice_interaction_service") }
            .onFailure { Log.w(LogFollower.LOG_TAG, "assistant", it) }.getOrNull()
        return if (isAnotherAssistant(service)) Result.NO_ASSISTANT else start()
    }

    /** Only after a look at [isAnotherAssistant]. */
    internal fun start(): Result = show(Bundle().apply { putInt("omni.entry_point", 1) }, FLAGS)

    /** Opens the assistant itself. */
    fun startAssistant(): Result = show(Bundle().apply { putInt("invocation_type", LONG_PRESS_POWER) }, ASSISTANT_FLAGS)

    /** Opens the assistant without telling it what is on the screen. */
    fun startPanel(): Result = show(Bundle().apply { putInt("invocation_type", LONG_PRESS_POWER) }, 0)

    private fun show(extras: Bundle, flags: Int): Result = runCatching {
        HiddenApiBypass.addHiddenApiExemptions("L" + SERVICE.replace('.', '/'), "Landroid/os/ServiceManager;")
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "voiceinteraction") as? IBinder ?: return Result.NO_ASSISTANT
        val service = Class.forName("$SERVICE\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        extras.putLong("invocation_time_ms", SystemClock.elapsedRealtime())
        val type = Class.forName(SERVICE)
        val int = Int::class.javaPrimitiveType
        val shown = if (Build.VERSION.SDK_INT >= 34) {
            type.getMethod("showSessionFromSession", IBinder::class.java, Bundle::class.java, int, String::class.java)
                .invoke(service, null, extras, flags, null)
        } else {
            type.getMethod("showSessionFromSession", IBinder::class.java, Bundle::class.java, int)
                .invoke(service, null, extras, flags)
        }
        if (shown == true) Result.STARTED else Result.NO_ASSISTANT
    }.onFailure { Log.w(LogFollower.LOG_TAG, "assistant", it) }.getOrDefault(Result.FAILED)
}
