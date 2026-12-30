// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.AttributionSource
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Process
import com.kizakiworks.dejima.prefs.HookChannel
import com.kizakiworks.dejima.prefs.HookConfig
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookFlags
import java.lang.reflect.Method

/** What selected apps get to see instead of the real settings. */
object StealthRules {
    private val DEVELOPER = mapOf("development_settings_enabled" to "0", "adb_enabled" to "0", "adb_wifi_enabled" to "0")
    private val ACCESSIBILITY = mapOf(
        "enabled_accessibility_services" to "", "accessibility_enabled" to "0", "touch_exploration_enabled" to "0",
    )

    /** Every setting this caller must not see, with the value to show instead. Empty for everyone else. */
    fun hiddenFrom(config: HookConfig, uid: Int, packages: Set<String>): Map<String, String> {
        // System parts act on these values. Lying to them would really switch USB debugging off.
        if (!config.isOn(HookFlags.HIDE_DEVELOPER) || uid % 100_000 < 10_000) return emptyMap()
        val developer = if (packages.any(config.stealthApps::contains)) DEVELOPER else emptyMap()
        val accessibility = if (packages.any(config.stealthAccessibilityApps::contains)) ACCESSIBILITY else emptyMap()
        return developer + accessibility
    }

    fun concerns(key: String?) = key in DEVELOPER || key in ACCESSIBILITY

    /** Entries of a complete listing look like `name=value`. */
    fun rewriteList(entries: List<String>, hidden: Map<String, String>): List<String> = entries.map { entry ->
        val name = entry.substringBefore('=')
        hidden[name]?.let { "$name=$it" } ?: entry
    }

    /** @param askedFor the one setting the query was about, for answers that do not repeat the name */
    fun rewriteRow(columns: Array<String>, row: Array<String?>, askedFor: String?, hidden: Map<String, String>): Array<String?> {
        val name = columns.indexOf("name").takeIf { it >= 0 }?.let { row[it] } ?: askedFor
        val value = columns.indexOf("value")
        val replacement = hidden[name] ?: return row
        return if (value < 0) row else row.copyOf().also { it[value] = replacement }
    }
}

internal fun providerTransport(): Class<*> = Class.forName("android.content.ContentProvider\$Transport")

/** Leading parameters differ between Android versions; authority, method, arg and extras always come last. */
internal fun settingsCall(): Method? = providerTransport().methods("call") { m ->
    m.returnType == Bundle::class.java && m.parameterCount >= 4 && m.parameterTypes.last() == Bundle::class.java &&
        m.parameterTypes.takeLast(4).dropLast(1).all { it == String::class.java }
}.singleOrNull()

/**
 * Sits on the settings provider. It answers Dejima's own two methods and, when asked to, hides the developer
 * switches from the apps the user picked. Nothing is changed in the settings themselves.
 */
class SettingsHook(
    private val callers: Callers,
    /** In safe mode only the status channel works. */
    private val mayHide: () -> Boolean,
    private val onConfig: (HookConfig) -> Unit,
    private val status: () -> String,
) : SystemHook(HookFlags.HIDE_DEVELOPER) {
    /**
     * The app that is installed when the system comes up is the one this module belongs to. An impostor would have
     * another signature. Looked up again as long as the package manager does not answer.
     */
    @Volatile private var signer: ByteArray? = null

    private fun signer() = signer ?: callers.signerOf(HookContract.APPLICATION_ID)?.also { signer = it }

    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        signer()
        val method = settingsCall() ?: return 0
        val last = method.parameterCount - 1
        runtime.before(method, "settings") { call ->
            if (call.args[last - 3] != HookChannel.AUTHORITY) return@before Decision.Continue
            val name = call.args[last - 2] as? String ?: return@before Decision.Continue
            val key = call.args[last - 1] as? String
            val extras = call.args[last] as? Bundle
            when {
                name == HookChannel.METHOD_READ -> read(runtime)
                name == HookChannel.METHOD_STATUS || name == HookChannel.METHOD_CONFIG -> channel(name, extras)
                name.startsWith("GET_") && StealthRules.concerns(key) -> hideOne(runtime, call, key!!, extras)
                name.startsWith("LIST_") -> hideInList(runtime, call)
                else -> Decision.Continue
            }
        }
        // After repeated crashes only the status channel is worth the risk.
        if (!mayHide()) return 1
        // Optional extras: other ways to read the same values.
        runCatching { hookQuery(runtime, providerTransport()) }.onFailure { runtime.note("settings/query", it) }
        runCatching { hookAccessibility(runtime, loader) }.onFailure { runtime.note("settings/accessibility", it) }
        return 1
    }

    private fun channel(name: String, extras: Bundle?): Decision {
        if (HookContract.APPLICATION_ID !in callers.packagesOf(Binder.getCallingUid()).orEmpty()) return Decision.Continue
        if (!callers.isSignedBy(HookContract.APPLICATION_ID, signer())) return Decision.Continue
        if (name == HookChannel.METHOD_CONFIG) onConfig(HookConfig.decodeOrOff(extras?.getString(HookChannel.KEY_CONFIG)))
        return Decision.Return(Bundle().apply { putString(HookChannel.KEY_STATUS, status()) })
    }

    /** Only for the parts of the system that Dejima hooks as well. */
    private fun read(runtime: HookRuntime): Decision {
        if (callers.packagesOf(Binder.getCallingUid()).orEmpty().none { it in READERS }) return Decision.Continue
        return Decision.Return(Bundle().apply { putString(HookChannel.KEY_CONFIG, HookConfig.encode(runtime.config)) })
    }

    private fun hidden(runtime: HookRuntime): Map<String, String> {
        if (!runtime.isOn(flag) || !mayHide()) return emptyMap()
        val uid = Binder.getCallingUid()
        if (uid % 100_000 < 10_000) return emptyMap()
        return StealthRules.hiddenFrom(runtime.config, uid, callers.packagesOf(uid).orEmpty())
    }

    /** While it works for an app, the system may read a setting for itself under the identity of that app. */
    private fun Call.isFromSystem(): Boolean {
        val who = args.firstOrNull()
        // Android checks this UID, but not the name. Before Android 12 there is only the name.
        return if (Build.VERSION.SDK_INT >= 31 && who is AttributionSource) who.uid == Process.SYSTEM_UID else who == "android"
    }

    private fun hideOne(runtime: HookRuntime, call: Call, key: String, extras: Bundle?): Decision {
        if (call.isFromSystem()) return Decision.Continue
        val value = hidden(runtime)[key] ?: return Decision.Continue
        // Without generation tracking the app cannot keep a cached copy of the real value.
        val request = call.args.toTypedArray()
        request[request.lastIndex] = extras?.let { Bundle(it).apply { remove("_track_generation") } }
        return Decision.Around(request) { result ->
            runtime.hit(flag)
            // Always a copy: the provider answers every unset key with one shared object.
            Bundle(result as? Bundle ?: Bundle.EMPTY).apply { putString("value", value) }
        }
    }

    private fun hideInList(runtime: HookRuntime, call: Call): Decision {
        if (call.isFromSystem()) return Decision.Continue
        val hidden = hidden(runtime).ifEmpty { return Decision.Continue }
        return Decision.Around { result ->
            (result as? Bundle)?.let(::Bundle)?.apply {
                getStringArrayList(LIST)?.let { putStringArrayList(LIST, ArrayList(StealthRules.rewriteList(it, hidden))) }
                runtime.hit(flag)
            }
        }
    }

    private fun hookQuery(runtime: HookRuntime, transport: Class<*>) {
        val method = transport.methods("query") { it.returnType == Cursor::class.java && Uri::class.java in it.parameterTypes }
            .singleOrNull() ?: return
        val uriAt = method.parameterTypes.indexOf(Uri::class.java)
        runtime.before(method, "settings_query") { call ->
            val uri = call.args[uriAt] as? Uri
            // Work profiles put the user in front, as in 10@settings.
            if (uri?.authority?.substringAfterLast('@') != HookChannel.AUTHORITY || call.isFromSystem()) return@before Decision.Continue
            val hidden = hidden(runtime).ifEmpty { return@before Decision.Continue }
            val wanted = uri.pathSegments.getOrNull(1) ?: (call.args.firstNotNullOfOrNull { it as? Bundle })
                ?.getStringArray("android:query-arg-sql-selection-args")?.singleOrNull()
            Decision.Around { result ->
                val cursor = result as? Cursor ?: return@Around result
                runtime.hit(flag)
                rewritten(cursor, wanted, hidden)
            }
        }
    }

    private fun rewritten(cursor: Cursor, wanted: String?, hidden: Map<String, String>): Cursor {
        val columns = cursor.columnNames
        val copy = MatrixCursor(columns, cursor.count)
        cursor.use {
            it.moveToPosition(-1)
            while (it.moveToNext()) {
                val row = Array(columns.size) { i -> it.getString(i) }
                copy.addRow(StealthRules.rewriteRow(columns, row, wanted, hidden))
            }
        }
        return copy
    }

    /**
     * Most apps ask the accessibility manager for the list instead of reading the settings. Its plain on/off state
     * stays true on purpose: an app that believes it is off no longer works with the services the user relies on.
     */
    private fun hookAccessibility(runtime: HookRuntime, loader: ClassLoader) {
        val service = loader.find("com.android.server.accessibility.AccessibilityManagerService") ?: return
        service.methods("getEnabledAccessibilityServiceList").forEach { method ->
            val empty: Any = when {
                method.returnType == List::class.java -> emptyList<Any>()
                method.returnType.name == "android.content.pm.ParceledListSlice" ->
                    method.returnType.getMethod("emptyList").invoke(null) ?: return@forEach
                else -> return@forEach
            }
            runtime.before(method, "accessibility_list") {
                if ("accessibility_enabled" !in hidden(runtime)) return@before Decision.Continue
                runtime.hit(flag)
                Decision.Return(empty)
            }
        }
    }

    private companion object {
        const val LIST = "result_settings_list"
        val READERS = setOf(ModuleEntry.SYSTEM_UI, ModuleEntry.BATTERY)
    }
}
