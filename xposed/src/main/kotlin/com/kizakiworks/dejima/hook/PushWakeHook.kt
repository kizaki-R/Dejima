// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.Intent
import android.os.Binder
import android.os.Build
import com.kizakiworks.dejima.prefs.HookFlags
import java.lang.reflect.Method

/**
 * Lets Google's push messages start the apps the user picked, even after those apps were stopped.
 *
 * The first part is plain Android: the broadcast entry point gets FLAG_INCLUDE_STOPPED_PACKAGES. HyperOS and
 * ColorOS have extra gates behind it. Their names were learned from the MIT licensed projects fcmfix (kooritea) and
 * fcmfix-coloros (ByteJuno); see NOTICE.
 */
class PushWakeHook(private val callers: Callers) : SystemHook(HookFlags.PUSH_WAKE) {
    private lateinit var runtime: HookRuntime

    /** The app a verified push is addressed to while the entry call is running on this thread. */
    private val current = ThreadLocal<String?>()

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        this.runtime = runtime
        val entry = hookEntry(loader)
        if (entry == 0) return 0
        listOf(::hookHyperOs, ::hookColorOsStartup, ::hookColorOsProxy).forEach { part ->
            runCatching { part(loader) }.onFailure { runtime.note("push_wake/${part.name}", it) }
        }
        return entry
    }

    private fun hookEntry(loader: ClassLoader): Int {
        val ams = loader.find("com.android.server.am.ActivityManagerService") ?: return 0
        val name = if (Build.VERSION.SDK_INT == 29) "broadcastIntent" else "broadcastIntentWithFeature"
        val method = ams.methods(name) { m ->
            m.returnType == Int::class.javaPrimitiveType && m.parameterTypes.count { it == Intent::class.java } == 1 &&
                m.parameterTypes.last() == Int::class.javaPrimitiveType
        }.singleOrNull() ?: return 0
        val index = method.parameterTypes.indexOf(Intent::class.java)
        runtime.before(method, "push_wake") { call ->
            val intent = call.args[index] as? Intent
            val target = wanted(intent)
            // The caller is only known here; further inside the call the identity has been cleared.
            if (target == null || !callers.isGms(Binder.getCallingUid())) return@before Decision.Continue
            intent!!.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            runtime.hit(flag)
            current.set(target)
            Decision.Around(cleanup = current::remove)
        }
        return 1
    }

    private fun wanted(intent: Intent?): String? =
        PushTrust.targetOf(intent)?.takeIf { runtime.isOn(flag) && it in runtime.config.pushApps }

    /** For gates that run later from the queue, where only the record tells who sent the broadcast. */
    private fun trusted(args: List<Any?>): Boolean {
        if (!runtime.isOn(flag)) return false
        val record = args.firstOrNull { it?.javaClass?.name == RECORD }
        if (record != null) {
            return wanted(record.field("intent") as? Intent) != null && callers.isKnownGms(record.field("callingUid") as Int)
        }
        val intent = args.firstOrNull { it is Intent } as? Intent
        return wanted(intent).let { it != null && it == current.get() }
    }

    private fun allow(methods: List<Method>, result: Any?) = methods.forEach { method ->
        runtime.before(method, "push_wake/${method.name}") { call ->
            if (trusted(call.args)) Decision.Return(result) else Decision.Continue
        }
    }

    private fun Method.takesRecord() = parameterTypes.any { it.name == RECORD }
    private fun Method.takesIntent() = parameterTypes.any { it == Intent::class.java }

    private fun hookHyperOs(loader: ClassLoader) {
        // The gate moved twice: MIUI 12, MIUI 13 and 14, HyperOS.
        val queues = HYPEROS_QUEUES.mapNotNull(loader::find)
        val start = queues.flatMap { queue -> queue.methods("checkApplicationAutoStart") { it.returnsBoolean() && it.takesRecord() } }
        val restricted = queues.flatMap { queue -> queue.methods("checkReceiverIfRestricted") { it.returnsBoolean() && it.takesRecord() } }
        // Said even when nothing was found, because then the switch is on without any effect.
        if (queues.isEmpty() && systemProperty("ro.miui.ui.version.name").isNullOrEmpty()) return
        allow(start, true)
        allow(restricted, false)
        runtime.note("hyperos", "autostart=${start.size} restricted=${restricted.size}")
    }

    private fun hookColorOsStartup(loader: ClassLoader) {
        val manager = loader.find("com.android.server.am.OplusAppStartupManager")
        if (manager == null) {
            if (!systemProperty("ro.build.version.oplusrom").isNullOrEmpty()) runtime.note("coloros", "startup manager not found")
            return
        }
        val receivers = (manager.methods("shouldPreventSendReceiverReal") + manager.methods("shouldPreventSendReceiver"))
            .filter { it.returnsBoolean() && (it.takesRecord() || it.takesIntent()) }
        // Despite its name this returns true to block the start.
        val process = manager.methods("validStartProcessFromBroadcast") { it.returnsBoolean() && it.takesRecord() }
        allow(receivers + process, false)

        val classify = loader.find("com.android.server.am.OplusAppStartupManager\$OplusStartupStrategy")
            ?.methods("isAppClassifyRestricted") { it.returnsBoolean() && it.parameterTypes.map(Class<*>::getName) == CLASSIFY }
            .orEmpty()
        classify.forEach { method ->
            runtime.before(method, "push_wake/classify") { call ->
                val ok = wanted(call.args[5] as? Intent) != null && callers.isKnownGms(call.args[3] as Int)
                if (ok) Decision.Return(false) else Decision.Continue
            }
        }
        runtime.note("coloros", "receivers=${receivers.size} process=${process.size} classify=${classify.size}")
    }

    private fun hookColorOsProxy(loader: ClassLoader) {
        val proxy = loader.find("com.android.server.am.OplusProxyBroadcast") ?: return
        val methods = proxy.methods("shouldProxy") { it.returnType.isEnum && (it.takesRecord() || it.takesIntent()) }
        methods.forEach { method ->
            val direct = method.returnType.enumConstants?.firstOrNull { (it as Enum<*>).name == "NOT_INCLUDE" }
            if (direct != null) allow(listOf(method), direct)
        }
        runtime.note("coloros_proxy", "methods=${methods.size}")
    }

    private companion object {
        const val RECORD = "com.android.server.am.BroadcastRecord"
        val HYPEROS_QUEUES = listOf("BroadcastQueueModernStubImpl", "BroadcastQueueImpl", "BroadcastQueueInjector")
            .map { "com.android.server.am.$it" }
        val CLASSIFY = listOf(
            "java.lang.String", "java.lang.String", "java.lang.String", "int", "int", "android.content.Intent",
        )
    }
}
