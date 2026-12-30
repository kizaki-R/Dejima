// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.database.ContentObserver
import android.net.Uri
import android.os.Binder
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.ListSetting

/**
 * Keeps the connection of Google Play services alive where the system would cut or freeze it.
 *
 * What each brand does was learned from the MIT licensed projects PushGuard (waleed46shah), fcmfix-coloros
 * (ByteJuno) and mos-fcmfix-magicos (superboyyy); see NOTICE.
 */
class PushUnfreezeHook(private val worker: Handler) : SystemHook(HookFlags.PUSH_UNFREEZE) {
    private lateinit var runtime: HookRuntime

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        this.runtime = runtime
        return listOf(::hookColorOs, ::hookMagicOs, ::watchHyperOs).sumOf { part ->
            runCatching { part(loader) }.onFailure { runtime.note("push_unfreeze/${part.name}", it) }.getOrDefault(0)
        }
    }

    private fun hookColorOs(loader: ClassLoader): Int {
        val scene = loader.find("com.android.server.hans.scene.OplusBgSceneManager") ?: return 0
        val getter = scene.methods("isGmsRestricted") { it.returnsBoolean() && it.parameterCount == 0 }
        val writers = scene.methods("updateGmsRestrict") { it.returnType == Void.TYPE }
        (getter + writers).forEach { method ->
            runtime.before(method, "push_unfreeze/${method.name}") {
                if (!runtime.isOn(flag)) return@before Decision.Continue
                runtime.hit(flag)
                Decision.Return(if (method.returnsBoolean()) false else null)
            }
        }
        return getter.size + writers.size
    }

    /** At night PowerGenie turns on the battery saver firewall, which only lets a fixed list of apps go online. */
    private fun hookMagicOs(loader: ClassLoader): Int {
        if (loader.find("com.android.server.am.HnFreezerController") == null &&
            loader.find("com.android.server.pg.PGManagerService") == null
        ) return 0
        val service = loader.find("com.android.server.net.NetworkManagementService")
            ?: loader.find("com.android.server.NetworkManagementService") ?: return 0
        val int = Int::class.javaPrimitiveType
        val bool = Boolean::class.javaPrimitiveType
        val methods = service.methods("setFirewallChainEnabled") {
            it.returnType == Void.TYPE && it.parameterTypes.contentEquals(arrayOf(int, bool))
        }
        methods.forEach { method ->
            runtime.before(method, "push_unfreeze/firewall") { call ->
                // Android's own battery saver comes from this process and must keep working.
                val foreign = Binder.getCallingPid() != Process.myPid()
                if (!runtime.isOn(flag) || !foreign || call.args[0] != CHAIN_POWERSAVE || call.args[1] != true) {
                    return@before Decision.Continue
                }
                runtime.hit(flag)
                Decision.Return(null)
            }
        }
        return methods.size
    }

    /** PowerKeeper rewrites the list after every app install, so it has to be completed again each time. */
    private fun watchHyperOs(loader: ClassLoader): Int {
        if (loader.find("com.miui.server.greeze.AurogonImmobulusMode") == null &&
            loader.find("com.miui.server.greeze.GreezeManagerService") == null
        ) return 0
        val limiter = RateLimit(maxPerHour = 30, minGapMs = 2_000)
        worker.post(object : Runnable {
            override fun run() {
                val resolver = processContext()?.contentResolver
                if (resolver == null || !systemReady()) {
                    worker.postDelayed(this, 10_000)
                    return
                }
                fun complete() {
                    if (!runtime.isOn(flag)) return
                    val now = Settings.System.getString(resolver, ListSetting.HYPEROS_NO_FREEZE)
                    val next = ListSetting.add(now, listOf(PushTrust.GMS, PushTrust.GSF) + runtime.config.pushApps) ?: return
                    if (!limiter.tryAcquire(SystemClock.elapsedRealtime())) {
                        runtime.note("hyperos_list", "another component keeps rewriting the list")
                        return
                    }
                    Settings.System.putString(resolver, ListSetting.HYPEROS_NO_FREEZE, next)
                    runtime.hit(flag)
                }
                val guarded = { runCatching { complete() }.onFailure { runtime.note("hyperos_list", it) } }
                val observer = object : ContentObserver(worker) {
                    override fun onChange(selfChange: Boolean, uri: Uri?) {
                        // PowerKeeper writes in bursts; wait until it is done.
                        worker.postDelayed({ guarded() }, 2_500)
                    }
                }
                try {
                    resolver.registerContentObserver(Settings.System.getUriFor(ListSetting.HYPEROS_NO_FREEZE), false, observer)
                } catch (e: Exception) {
                    runtime.note("hyperos_observer", e)
                    worker.postDelayed(this, 30_000)
                    return
                }
                guarded()
            }
        })
        return 1
    }

    private companion object { const val CHAIN_POWERSAVE = 3 }
}

/** Runs inside the ColorOS battery component, which cuts Google off whenever its own reachability test fails. */
class ColorOsBatteryHook(private val callers: Callers) : SystemHook(HookFlags.PUSH_UNFREEZE) {
    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        val manager = loader.find("android.net.OplusNetworkingControlManager") ?: return 0
        val int = Int::class.javaPrimitiveType
        val methods = manager.methods("setUidPolicy") { it.parameterTypes.contentEquals(arrayOf(int, int)) }
        methods.forEach { method ->
            runtime.before(method, "push_unfreeze/uid_policy") { call ->
                if (call.args[1] != REJECT_ALL) return@before Decision.Continue
                runtime.refresh()
                if (!runtime.isOn(flag)) return@before Decision.Continue
                val packages = callers.packagesOf(call.args[0] as Int).orEmpty()
                if (packages.none { it in GOOGLE }) return@before Decision.Continue
                runtime.hit(flag)
                // The call still goes through with "no limit", which also clears an earlier block.
                Decision.WithArgs(arrayOf(call.args[0], NO_LIMIT))
            }
        }
        return methods.size
    }

    private companion object {
        const val REJECT_ALL = 4
        const val NO_LIMIT = 0
        val GOOGLE = setOf(PushTrust.GMS, PushTrust.GSF, "com.android.vending")
    }
}

class RateLimit(private val maxPerHour: Int, private val minGapMs: Long) {
    private val times = ArrayDeque<Long>()

    @Synchronized
    fun tryAcquire(now: Long): Boolean {
        while (times.isNotEmpty() && now - times.first() > 3_600_000) times.removeFirst()
        if (times.size >= maxPerHour || times.isNotEmpty() && now - times.last() < minGapMs) return false
        times.addLast(now)
        return true
    }
}
