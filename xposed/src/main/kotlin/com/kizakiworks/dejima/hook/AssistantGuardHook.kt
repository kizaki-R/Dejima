// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.os.Binder
import android.os.Bundle
import com.kizakiworks.dejima.prefs.HookChannel
import com.kizakiworks.dejima.prefs.HookFlags

/**
 * Lets the user's choice of assistant stand. HONOR's assistant watches the setting and writes itself back, both when it
 * changes and whenever its process starts. Only that one write is dropped: the settings app, the user and Dejima can
 * still choose any assistant, and the brand's assistant itself keeps working.
 *
 * Android has a second way to the same end: a phone maker can name an assistant that is put back at every start.
 */
class AssistantGuardHook(private val callers: Callers) : SystemHook(HookFlags.KEEP_ASSISTANT) {
    private val starting = ThreadLocal<Boolean?>()

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        runCatching { keepAtStart(runtime, loader) }.onFailure { runtime.note("keep_assistant/start", it) }
        val method = settingsCall() ?: return 0
        val last = method.parameterCount - 1
        runtime.before(method, "keep_assistant") { call ->
            val key = call.args[last - 1] as? String
            // Every settings access of the phone comes by here, so the cheap checks go first.
            if (key !in KEYS || call.args[last - 2] != "PUT_secure" || call.args[last - 3] != HookChannel.AUTHORITY) {
                return@before Decision.Continue
            }
            val value = (call.args[last] as? Bundle)?.getString("value")
            if (!runtime.isOn(flag) || !takesItself(callers.packagesOf(Binder.getCallingUid()).orEmpty(), value)) {
                return@before Decision.Continue
            }
            runtime.hit(flag)
            // The provider answers a write with nothing, which the caller takes for success.
            Decision.Return(null)
        }
        return 1
    }

    /** The name of the forced assistant also decides whether the service exists at all, so it only hides during the setup. */
    private fun keepAtStart(runtime: HookRuntime, loader: ClassLoader) {
        val service = loader.find("$SERVICE\$VoiceInteractionManagerServiceStub") ?: return
        val setup = SETUP.flatMap { name ->
            service.methods(name) { it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType)) }
        }
        val forced = service.methods("getForceVoiceInteractionServicePackage") { it.returnType == String::class.java }
        if (setup.isEmpty() || forced.size != 1) {
            runtime.note("keep_assistant/start", "setup=${setup.size} forced=${forced.size}")
            return
        }
        runtime.before(forced.single(), "keep_assistant/forced") {
            if (starting.get() != true) return@before Decision.Continue
            runtime.hit(flag)
            Decision.Return(null)
        }
        setup.forEach { method ->
            runtime.before(method, "keep_assistant/${method.name}") {
                if (!runtime.isOn(flag)) return@before Decision.Continue
                starting.set(true)
                Decision.Around(cleanup = starting::remove)
            }
        }
        SETUP.forEach { runtime.callersOf(service, it) }
    }

    companion object {
        private const val SERVICE = "com.android.server.voiceinteraction.VoiceInteractionManagerService"

        /** The first one calls the second on newer versions and does the work itself on older ones. */
        private val SETUP = listOf("initForUser", "initForUserNoTracing")
        private val KEYS = setOf("voice_interaction_service", "assistant")
        private val BRAND_ASSISTANTS = setOf("com.hihonor.magicvoice")

        fun takesItself(caller: Set<String>, value: String?): Boolean =
            caller.any { it in BRAND_ASSISTANTS && value?.startsWith("$it/") == true }
    }
}
