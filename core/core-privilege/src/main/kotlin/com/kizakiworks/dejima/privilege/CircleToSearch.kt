package com.kizakiworks.dejima.privilege

import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Opens Circle to Search through the active assistant. Works without any permission as long as the Google app is the
 * assistant. The parameters come from MiCTS by parallelcc (GPL-3.0); see NOTICE.
 */
object CircleToSearch {
    enum class Result { STARTED, NO_ASSISTANT, FAILED }

    private const val SERVICE = "com.android.internal.app.IVoiceInteractionManagerService"

    /** With assist data and a screenshot, started by a gesture. */
    private const val FLAGS = 7

    fun start(): Result = runCatching {
        HiddenApiBypass.addHiddenApiExemptions("L" + SERVICE.replace('.', '/'), "Landroid/os/ServiceManager;")
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "voiceinteraction") as? IBinder ?: return Result.NO_ASSISTANT
        val service = Class.forName("$SERVICE\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val extras = Bundle().apply {
            putLong("invocation_time_ms", SystemClock.elapsedRealtime())
            putInt("omni.entry_point", 1)
        }
        val type = Class.forName(SERVICE)
        val int = Int::class.javaPrimitiveType
        val shown = if (Build.VERSION.SDK_INT >= 34) {
            type.getMethod("showSessionFromSession", IBinder::class.java, Bundle::class.java, int, String::class.java)
                .invoke(service, null, extras, FLAGS, null)
        } else {
            type.getMethod("showSessionFromSession", IBinder::class.java, Bundle::class.java, int)
                .invoke(service, null, extras, FLAGS)
        }
        if (shown == true) Result.STARTED else Result.NO_ASSISTANT
    }.getOrDefault(Result.FAILED)
}
