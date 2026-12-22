package com.kizakiworks.dejima.hook

import android.os.Bundle
import android.os.IBinder

/** Asks Android to open the current assistant. */
internal object VoiceSession {
    fun show(name: String, extras: Bundle, flags: Int): Boolean {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "voiceinteraction") as? IBinder ?: return false
        val type = Class.forName("com.android.internal.app.IVoiceInteractionManagerService")
        val service = Class.forName("${type.name}\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        // Later versions insert an attribution tag. Everything besides the bundle and the flags may be null.
        val method = type.methods.single { it.name == name }
        val args = method.parameterTypes.map { p ->
            when (p) {
                Bundle::class.java -> extras
                Int::class.javaPrimitiveType -> flags
                else -> null
            }
        }
        return method.invoke(service, *args.toTypedArray()) == true
    }
}
