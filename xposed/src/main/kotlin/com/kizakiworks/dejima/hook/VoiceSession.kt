// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock

/** Asks Android to open the current assistant. */
internal object VoiceSession {
    fun show(name: String, extras: Bundle, flags: Int): Boolean {
        val service = service() ?: return false
        // Later versions insert an attribution tag. Everything besides the bundle and the flags may be null.
        val method = TYPE.methods.single { it.name == name }
        val args = method.parameterTypes.map { p ->
            when (p) {
                Bundle::class.java -> extras
                Int::class.javaPrimitiveType -> flags
                else -> null
            }
        }
        return method.invoke(service, *args.toTypedArray()) == true
    }

    /**
     * ColorOS ends the Google app now and then, and Android does not always connect to it again. Requests still succeed
     * then, but the Google app answers "ENTRYPOINT_SESSION is not enabled" and nothing appears. This makes Android
     * start over with the same assistant. Only for the system process, and not for its main thread, because it waits.
     *
     * @return true when the connection had been lost
     */
    fun reconnect(): Boolean {
        val service = service() ?: return false
        if (!isDisconnected(service)) return false
        // The public way to switch the service off and on does not connect again when the same service stays chosen.
        service.javaClass.getDeclaredMethod("switchImplementationIfNeeded", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(service, true)
        val end = SystemClock.elapsedRealtime() + CONNECT_MS
        while (isDisconnected(service) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(50)
        return true
    }

    /** What cannot be read counts as connected, so that nothing is touched on a system that looks different. */
    private fun isDisconnected(service: Any): Boolean = runCatching {
        val current = service.field("mImpl") ?: return false
        current.field("mService") == null
    }.getOrDefault(false)

    private fun service(): Any? {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "voiceinteraction") as? IBinder ?: return null
        return Class.forName("${TYPE.name}\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }

    private val TYPE by lazy { Class.forName("com.android.internal.app.IVoiceInteractionManagerService") }
    private const val CONNECT_MS = 2_000L
}
