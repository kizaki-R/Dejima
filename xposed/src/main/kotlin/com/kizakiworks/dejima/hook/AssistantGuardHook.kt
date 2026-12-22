package com.kizakiworks.dejima.hook

import android.os.Binder
import android.os.Bundle
import com.kizakiworks.dejima.prefs.HookChannel
import com.kizakiworks.dejima.prefs.HookFlags

/**
 * Lets the user's choice of assistant stand. HONOR's assistant watches the setting and writes itself back, both when it
 * changes and whenever its process starts. Only that one write is dropped: the settings app, the user and Dejima can
 * still choose any assistant, and the brand's assistant itself keeps working.
 */
class AssistantGuardHook(private val callers: Callers) : SystemHook(HookFlags.KEEP_ASSISTANT) {
    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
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

    companion object {
        private val KEYS = setOf("voice_interaction_service", "assistant")
        private val BRAND_ASSISTANTS = setOf("com.hihonor.magicvoice")

        fun takesItself(caller: Set<String>, value: String?): Boolean =
            caller.any { it in BRAND_ASSISTANTS && value?.startsWith("$it/") == true }
    }
}
