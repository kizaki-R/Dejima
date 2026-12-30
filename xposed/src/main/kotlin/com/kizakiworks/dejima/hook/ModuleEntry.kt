// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Message
import android.util.Log
import com.kizakiworks.dejima.prefs.HookConfig
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookState
import com.kizakiworks.dejima.prefs.HookStatus
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.util.Objects
import java.util.concurrent.atomic.AtomicBoolean

class ModuleEntry : XposedModule() {
    private val batteryDone = AtomicBoolean()
    private val systemUiDone = AtomicBoolean()

    private fun switchedOff(): Boolean = (systemProperty(HookContract.KILL_SWITCH_PROP) == "1").also {
        if (it) log(Log.WARN, HookContract.LOG_TAG, "switched off by ${HookContract.KILL_SWITCH_PROP}")
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        // Whatever goes wrong here must never reach system_server.
        try {
            if (switchedOff()) return
            SystemServer(HookRuntime(this), param.classLoader, moduleApplicationInfo.sourceDir).start()
        } catch (t: Throwable) {
            log(Log.ERROR, HookContract.LOG_TAG, "start failed", t)
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        // The battery package shares a process with others, so it is usually not the first one to load.
        when (param.packageName) {
            BATTERY -> once(batteryDone, "battery component") { ColorOsBatteryHook(Callers()).install(it, param.classLoader) }
            SYSTEM_UI -> once(systemUiDone, "system interface") { NavigationSearchHook().install(it, param.classLoader) }
        }
    }

    private fun once(done: AtomicBoolean, name: String, install: (HookRuntime) -> Int) {
        if (!done.compareAndSet(false, true)) return
        try {
            if (switchedOff() || BootGuard(File(BootGuard.PATH), "").isBlocked()) return
            val runtime = HookRuntime(this)
            runtime.loadConfig { runtime.accept(it) }
            val count = install(runtime)
            runtime.log(Log.INFO, "$name: $count hooks")
        } catch (t: Throwable) {
            log(Log.ERROR, HookContract.LOG_TAG, "$name: hook failed", t)
        }
    }

    companion object {
        const val BATTERY = "com.oplus.battery"
        const val SYSTEM_UI = "com.android.systemui"
    }
}

/** @param module where Dejima is installed, which changes with every update */
private class SystemServer(private val runtime: HookRuntime, private val loader: ClassLoader, private val module: String) {
    private val worker = object : Handler(HandlerThread("dejima").apply { start() }.looper) {
        /** Everything Dejima does later runs through here. An error that gets out would take the whole system down. */
        override fun dispatchMessage(msg: Message) {
            try {
                super.dispatchMessage(msg)
            } catch (t: Throwable) {
                runtime.note("worker", t)
            }
        }
    }
    private val callers = Callers()
    private val guard = BootGuard(File(BootGuard.PATH), BootGuard.currentBootId())
    @Volatile private var level = BootLevel.NOTHING
    private val installed = mutableSetOf<SystemHook>()

    private val hooks = listOf(CnMarkerHook(), PushWakeHook(callers), PushUnfreezeHook(worker), PowerKeyHook(worker), AssistantGuardHook(callers), PasskeyHook())
    private val settings = SettingsHook(callers, mayHide = { level == BootLevel.FULL }, onConfig = { worker.post { update(it) } }, status = ::statusText)

    fun start() {
        val readable = runtime.loadConfig { next -> worker.post { update(next) } }
        level = guard.onStart(if (readable) Objects.hash(runtime.config, module, Build.FINGERPRINT) else null)
        if (level == BootLevel.NOTHING) {
            runtime.log(Log.WARN, "not loading: earlier starts did not finish")
        } else {
            installWanted(booting = true)
        }
        worker.post(::waitForBoot)
    }

    /** The status channel is only needed by the app, so it stays out of the critical part of the start. */
    private fun waitForBoot() {
        if (!systemReady()) {
            worker.postDelayed(::waitForBoot, 3_000)
            return
        }
        guard.onFinished()
        if (level == BootLevel.NOTHING) return
        install(settings)
        worker.postDelayed(guard::onStable, STABLE_AFTER_MS)
    }

    private fun update(next: HookConfig) {
        if (runtime.accept(next)) installWanted(booting = false)
    }

    @Synchronized
    private fun installWanted(booting: Boolean) {
        hooks.forEach { hook ->
            val wanted = runtime.isOn(hook.flag)
            val present = hook in installed
            when {
                // A restart would not help here, so the reason stays visible.
                hook.bootOnly && !booting && wanted && runtime.state(hook.flag) in FAILURES -> Unit
                // A boot-only hook has already done its work, in either direction.
                hook.bootOnly && !booting && wanted != present -> runtime.setState(hook.flag, HookState.NEEDS_REBOOT)
                !wanted -> runtime.setState(hook.flag, HookState.OFF)
                present -> runtime.setState(hook.flag, HookState.ACTIVE)
                level != BootLevel.FULL -> runtime.setState(hook.flag, HookState.NEEDS_REBOOT)
                else -> install(hook)
            }
        }
        if (settings in installed) {
            runtime.setState(settings.flag, hidingState())
        }
    }

    private fun hidingState() = when {
        !runtime.isOn(settings.flag) -> HookState.OFF
        level != BootLevel.FULL -> HookState.NEEDS_REBOOT
        else -> HookState.ACTIVE
    }

    @Synchronized
    private fun install(hook: SystemHook) {
        if (hook in installed) return
        val state = try {
            if (hook.install(runtime, loader) > 0) {
                installed += hook
                if (hook === settings) hidingState() else if (runtime.isOn(hook.flag)) HookState.ACTIVE else HookState.OFF
            } else {
                HookState.NOT_FOUND
            }
        } catch (t: Throwable) {
            runtime.note(hook.flag, t)
            HookState.FAILED
        }
        runtime.setState(hook.flag, state)
        runtime.log(Log.INFO, "${hook.flag}: $state")
    }

    private fun statusText() = HookStatus.encode(runtime.status(safeMode = level != BootLevel.FULL))

    private companion object {
        /** As long as the root module waits. Whoever has this much time between crashes can switch the feature off. */
        const val STABLE_AFTER_MS = 60_000L
        val FAILURES = setOf(HookState.NOT_FOUND, HookState.FAILED)
    }
}

internal fun systemProperty(name: String): String? = runCatching {
    Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as? String
}.getOrNull()

/**
 * The property alone is not enough: it stays set when only system_server restarts, and then says "ready" while the
 * new process has no services yet.
 */
internal fun systemReady(): Boolean = systemProperty("sys.boot_completed") == "1" && runCatching {
    val check = Class.forName("android.os.ServiceManager").getMethod("checkService", String::class.java)
    listOf("package", "activity", "content", "notification").all { check.invoke(null, it) != null }
}.getOrDefault(false)
