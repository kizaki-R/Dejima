// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Process
import android.util.Log
import com.kizakiworks.dejima.prefs.HookChannel
import com.kizakiworks.dejima.prefs.HookConfig
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookState
import com.kizakiworks.dejima.prefs.HookStatus
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** One switch the user can turn on. Installing must check signatures and never guess. */
abstract class SystemHook(val flag: String) {
    /** Only works when installed while the system starts. */
    open val bootOnly: Boolean get() = false

    /** @return the number of methods that were hooked; 0 means this system has none of them */
    abstract fun install(runtime: HookRuntime, loader: ClassLoader): Int
}

/** Shared state of all hooks inside one process. */
class HookRuntime(private val xposed: XposedInterface) {
    @Volatile
    var config = HookConfig()
        private set

    private val hits = ConcurrentHashMap<String, AtomicLong>()
    private val states = ConcurrentHashMap<String, HookState>()
    private val notes = ConcurrentHashMap<String, String>()

    // The framework only keeps a weak reference to preference listeners.
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Unreadable settings leave every hook off. @return false if they could not be read */
    fun loadConfig(onChange: (HookConfig) -> Unit): Boolean {
        try {
            val prefs = xposed.getRemotePreferences(HookContract.PREFS_GROUP)
            config = HookConfig.decodeOrOff(prefs.getString(HookContract.KEY_CONFIG, null))
            listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ ->
                onChange(HookConfig.decodeOrOff(p.getString(HookContract.KEY_CONFIG, null)))
            }.also(prefs::registerOnSharedPreferenceChangeListener)
            return true
        } catch (t: Throwable) {
            note("config", t)
            return false
        }
    }

    /** The same change can arrive through the channel and through the framework, and an older one may come last. */
    @Synchronized
    fun accept(next: HookConfig): Boolean {
        if (next.revision <= config.revision) return false
        config = next
        return true
    }

    /**
     * For hooks outside system_server. LSPosed no longer tells a running process about changes once the module was
     * updated, but system_server hears of them from the app itself and can be asked.
     */
    fun refresh() {
        runCatching {
            val answer = processContext()?.contentResolver?.call(Uri.parse("content://${HookChannel.AUTHORITY}"), HookChannel.METHOD_READ, null, null)
            answer?.getString(HookChannel.KEY_CONFIG)?.let { accept(HookConfig.decodeOrOff(it)) }
        }.onFailure { note("refresh", it) }
    }

    fun isOn(flag: String) = config.isOn(flag)

    fun hit(flag: String) {
        hits.getOrPut(flag) { AtomicLong() }.incrementAndGet()
    }

    fun state(flag: String): HookState? = states[flag]

    fun setState(flag: String, state: HookState) {
        states[flag] = state
    }

    /** First occurrence only. A hook that fails on every call must not flood the log. */
    fun note(where: String, error: Throwable) {
        val text = "$where: ${error.javaClass.simpleName}: ${error.message}".take(300)
        if (notes.size < MAX_NOTES && notes.putIfAbsent(where, text) == null) log(Log.WARN, text)
    }

    fun note(where: String, text: String) {
        if (notes.size < MAX_NOTES && notes.putIfAbsent(where, "$where: $text") == null) log(Log.INFO, "$where: $text")
    }

    fun log(level: Int, text: String) = xposed.log(level, HookContract.LOG_TAG, text)

    fun status(safeMode: Boolean) = HookStatus(
        moduleVersion = MODULE_VERSION, configRevision = config.revision, safeMode = safeMode,
        hooks = states.toMap(), hits = hits.mapValues { it.value.get() }, notes = notes.values.sorted(),
    )

    /**
     * [decide] runs before the original method. An error in it is recorded and the call continues unchanged, so
     * the worst case is the behaviour of the unmodified system.
     */
    fun before(method: Method, id: String, decide: (Call) -> Decision) {
        val builder = xposed.hook(method).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
        if (xposed.apiVersion >= XposedInterface.API_102) builder.setId("dejima:$id:${method.parameterCount}")
        builder.intercept { chain ->
            val decision = try {
                decide(Call(chain.thisObject, chain.args))
            } catch (t: Throwable) {
                note(id, t)
                Decision.Continue
            }.let { if (it is Decision.Return && !method.canReturn(it.value)) Decision.Continue else it }
            when (decision) {
                Decision.Continue -> chain.proceed()
                is Decision.Return -> decision.value
                is Decision.WithArgs -> chain.proceed(decision.args)
                is Decision.Around -> try {
                    decision.after(chain.proceed(decision.args ?: chain.args.toTypedArray()))
                } finally {
                    decision.cleanup()
                }
            }
        }
    }

    /** Short methods may have been compiled into their callers, where a hook does not see them. */
    fun callersOf(type: Class<*>?, name: String) = type?.methods(name).orEmpty().forEach { method ->
        runCatching { xposed.deoptimize(method) }.onFailure { note("deoptimize/$name", it) }
    }

    private companion object {
        const val MAX_NOTES = 40
        const val MODULE_VERSION = 1
    }
}

class Call(val self: Any?, val args: List<Any?>)

sealed interface Decision {
    data object Continue : Decision

    /** Skip the original method. */
    class Return(val value: Any?) : Decision
    class WithArgs(val args: Array<Any?>) : Decision

    /** [after] must not throw; it receives and returns the result of the original method. */
    class Around(
        val args: Array<Any?>? = null,
        val cleanup: () -> Unit = {},
        val after: (Any?) -> Any? = { it },
    ) : Decision
}

internal fun ClassLoader.find(name: String): Class<*>? =
    try { Class.forName(name, false, this) } catch (_: ClassNotFoundException) { null }

internal fun Class<*>.methods(name: String, match: (Method) -> Boolean = { true }): List<Method> =
    declaredMethods.filter { it.name == name && !it.isBridge && !java.lang.reflect.Modifier.isAbstract(it.modifiers) && match(it) }

internal fun Method.returnsBoolean() = returnType == Boolean::class.javaPrimitiveType

/** A value of the wrong type would crash the caller, not the hook. */
internal fun Method.canReturn(value: Any?): Boolean = when {
    returnType == Void.TYPE -> true
    value == null -> !returnType.isPrimitive
    returnType.isPrimitive -> returnType.kotlin.javaObjectType.isInstance(value)
    else -> returnType.isInstance(value)
}

private val fields = ConcurrentHashMap<Pair<Class<*>, String>, java.lang.reflect.Field>()

/** Runs for every delivered broadcast, so the lookup is done once per class. */
internal fun Any.field(name: String): Any? {
    fields[javaClass to name]?.let { return it.get(this) }
    var type: Class<*>? = javaClass
    while (type != null) {
        try {
            val field = type.getDeclaredField(name).apply { isAccessible = true }
            fields[javaClass to name] = field
            return field.get(this)
        } catch (_: NoSuchFieldException) {
            type = type.superclass
        }
    }
    throw NoSuchFieldException(name)
}

/**
 * The process-wide context; null while the process is still starting. The system's own context names the package
 * "android", which Android accepts from the system user only. The system interface has a user of its own, so it needs
 * the context of its app.
 */
internal fun processContext(): Context? = runCatching {
    val type = Class.forName("android.app.ActivityThread")
    if (Process.myUid() != Process.SYSTEM_UID) return type.getMethod("currentApplication").invoke(null) as? Context
    val thread = type.getMethod("currentActivityThread").invoke(null) ?: return null
    type.getMethod("getSystemContext").invoke(thread) as? Context
}.getOrNull()
