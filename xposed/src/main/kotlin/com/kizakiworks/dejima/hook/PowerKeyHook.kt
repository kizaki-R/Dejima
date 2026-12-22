package com.kizakiworks.dejima.hook

import android.content.ContentResolver
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import com.kizakiworks.dejima.prefs.HookFlags
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicLong

/**
 * Sends a long press of the power key to the assistant the user chose. It sits at the last step, where the brand has
 * already decided "start my own assistant", so timing, shutdown and emergency gestures are never touched.
 *
 * Entry points were learned from Eta (GPL-3.0), Oplus-Assistant-Hook and OriginCTS (Apache-2.0); see NOTICE.
 */
class PowerKeyHook : SystemHook(HookFlags.POWER_KEY_ASSISTANT) {
    private lateinit var runtime: HookRuntime
    private val lastPress = AtomicLong(-DEDUPE_MS)

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        this.runtime = runtime
        return listOf(::hookHyperOs, ::hookColorOs, ::hookOriginOs).sumOf { part ->
            runCatching { part(loader) }.onFailure { runtime.note("power_key/${part.name}", it) }.getOrDefault(0)
        }
    }

    private fun hookHyperOs(loader: ClassLoader): Int {
        val utils = loader.find("com.miui.server.input.util.ShortCutActionsUtils") ?: return 0
        val methods = utils.methods("triggerFunction") { m ->
            m.returnsBoolean() && m.parameterTypes.take(2) == listOf(String::class.java, String::class.java)
        }
        return redirect(methods, true) { args -> args[0] == "launch_voice_assistant" && args[1] in HYPEROS_POWER }
    }

    private fun hookColorOs(loader: ClassLoader): Int {
        val manager = loader.find("com.android.server.policy.PhoneWindowManagerExtImpl") ?: return 0
        val int = Int::class.javaPrimitiveType
        val methods = manager.methods("startSpeech") {
            it.parameterTypes.contentEquals(arrayOf(int, int, Long::class.javaPrimitiveType))
        }
        return methods.sumOf { method ->
            redirect(listOf(method), if (method.returnsBoolean()) true else null) { args -> args[1] == COLOROS_POWER }
        }
    }

    private fun hookOriginOs(loader: ClassLoader): Int {
        val policy = loader.find("com.android.server.policy.VivoInputPolicy") ?: return 0
        val methods = policy.methods("startJoviVoiceByPowerKey") { it.returnsBoolean() && it.parameterCount == 0 }
        methods.forEach { method ->
            runtime.before(method, "power_key/${method.name}") { call ->
                if (!openAssistant()) return@before Decision.Continue
                // The original also needs to know that the key was used, or it handles the release as well.
                call.self?.let { self ->
                    runCatching {
                        self.javaClass.getDeclaredField("mPowerKeyHandledByJovi").apply { isAccessible = true }.setBoolean(self, true)
                    }
                }
                Decision.Return(true)
            }
        }
        // The class in front of it has a method of the same name, which may contain a copy of this one.
        if (methods.isNotEmpty()) {
            runtime.callersOf(loader.find("com.android.server.policy.VivoPhoneWindowManagerImpl"), "startJoviVoiceByPowerKey")
        }
        return methods.size
    }

    private fun redirect(methods: List<Method>, handled: Any?, isPowerKey: (List<Any?>) -> Boolean): Int {
        methods.forEach { method ->
            runtime.before(method, "power_key/${method.name}") { call ->
                if (isPowerKey(call.args) && openAssistant()) Decision.Return(handled) else Decision.Continue
            }
        }
        return methods.size
    }

    /** False hands the key press back to the system, so the key can never go dead. */
    private fun openAssistant(): Boolean {
        if (!runtime.isOn(flag)) return false
        val now = SystemClock.elapsedRealtime()
        // Some systems report one press through two paths.
        if (now - lastPress.get() < DEDUPE_MS) return true
        val token = Binder.clearCallingIdentity()
        try {
            val resolver = systemContext()?.contentResolver ?: return false
            if (Settings.Global.getInt(resolver, Settings.Global.DEVICE_PROVISIONED, 0) == 0) return false
            val service = assistantOfCurrentUser(resolver)
            if (service?.startsWith("$GOOGLE_APP/") != true) return false
            if (!showSession()) return false
            lastPress.set(now)
            runtime.hit(flag)
            return true
        } catch (e: Exception) {
            runtime.note("power_key/session", e)
            return false
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun assistantOfCurrentUser(resolver: ContentResolver): String? = runCatching {
        val user = Class.forName("android.app.ActivityManager").getMethod("getCurrentUser").invoke(null)
        Settings.Secure::class.java
            .getMethod("getStringForUser", ContentResolver::class.java, String::class.java, Int::class.javaPrimitiveType)
            .invoke(null, resolver, "voice_interaction_service", user) as? String
    }.getOrElse { Settings.Secure.getString(resolver, "voice_interaction_service") }

    private fun showSession(): Boolean {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "voiceinteraction") as? IBinder ?: return false
        val type = Class.forName("com.android.internal.app.IVoiceInteractionManagerService")
        val service = Class.forName("${type.name}\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        // Later versions insert an attribution tag. Everything besides the bundle and the flags may be null.
        val method = type.methods.single { it.name == "showSessionForActiveService" }
        val args = method.parameterTypes.map { p ->
            when (p) {
                Bundle::class.java -> Bundle().apply { putInt("invocation_type", LONG_PRESS_POWER) }
                Int::class.javaPrimitiveType -> WITH_ASSIST_AND_SCREENSHOT
                else -> null
            }
        }
        return method.invoke(service, *args.toTypedArray()) == true
    }

    private companion object {
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        val HYPEROS_POWER = setOf("long_press_power_key", "imperceptible_press_power_key")
        const val COLOROS_POWER = 1024
        const val LONG_PRESS_POWER = 6
        const val WITH_ASSIST_AND_SCREENSHOT = 3
        const val DEDUPE_MS = 1_000L
    }
}
