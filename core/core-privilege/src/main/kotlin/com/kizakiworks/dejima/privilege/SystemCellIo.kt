// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.CommandCell
import com.kizakiworks.dejima.api.DefaultImeCell
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.ImeEnabledCell
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.PasskeyHelperCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.prefs.ComponentList
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.readWith
import com.kizakiworks.dejima.safety.CellIo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Settings access with the app's own identity. Needs WRITE_SECURE_SETTINGS, which survives a reboot once granted,
 * so originals can be put back while Shizuku is still down.
 */
@Singleton
class DirectSettings @Inject constructor(@param:ApplicationContext private val context: Context) {
    val granted: Boolean
        get() = ModeStore.isMainUser && context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun handles(cell: Cell): Boolean = granted && cell is SettingCell && cell.user == 0 && cell.namespace != SettingsNamespace.SYSTEM

    fun read(cell: SettingCell): CellRead = runCatching {
        val value = when (cell.namespace) {
            SettingsNamespace.GLOBAL -> Settings.Global.getString(context.contentResolver, cell.key)
            SettingsNamespace.SYSTEM -> Settings.System.getString(context.contentResolver, cell.key)
            SettingsNamespace.SECURE -> Settings.Secure.getString(context.contentResolver, cell.key)
        }
        // Android 17 may answer 0 to every app for these two, whatever the real value is.
        if (Build.VERSION.SDK_INT >= 37 && cell.key in REDACTED && value == "0") {
            CellRead.Unknown("hidden by Android")
        } else {
            CellRead.Known(value)
        }
    }.getOrElse { CellRead.Unknown(it.message ?: it.javaClass.simpleName) }

    fun write(cell: SettingCell, value: String?): String? = runCatching {
        val ok = when (cell.namespace) {
            SettingsNamespace.GLOBAL -> Settings.Global.putString(context.contentResolver, cell.key, value)
            else -> Settings.Secure.putString(context.contentResolver, cell.key, value)
        }
        if (ok) null else "rejected by the settings provider"
    }.getOrElse { it.message ?: it.javaClass.simpleName }

    private companion object {
        val REDACTED = setOf(Settings.Global.ADB_ENABLED, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
    }
}

@Singleton
class SystemCellIo @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val executor: ModeAwareExecutor,
    private val direct: DirectSettings,
    private val hooks: HookBridge,
    private val rootModule: RootModuleManager,
    private val environment: EnvironmentRepository,
    private val appFlags: AppFlags,
    private val watch: BackgroundWatch,
    private val standIn: StandIn,
) : CellIo {
    private fun hasRoot() = Capability.ROOT in environment.status.value.capabilities
    private fun hasShell() = Capability.SHELL in environment.status.value.capabilities

    override suspend fun read(cell: Cell): CellRead = when (cell) {
        is HookFlagCell -> CellRead.Known("1".takeIf { hooks.config.isOn(cell.flag) })
        is HookAppCell -> CellRead.Known("1".takeIf { cell.pkg in hooks.apps(cell.list) })
        is AppFlagCell -> CellRead.Known("1".takeIf { appFlags.isOn(cell.flag) })
        is WatchAppCell -> CellRead.Known("1".takeIf { cell.pkg in appFlags.tasks.apps(cell.list) })
        is SettingListItemCell -> when (val list = read(cell.list)) {
            is CellRead.Known -> CellRead.Known("1".takeIf { cell.item in ListSetting.parse(list.value) })
            is CellRead.Unknown -> list
        }
        is PasskeyHelperCell -> when (val list = read(cell.list)) {
            is CellRead.Known -> CellRead.Known("1".takeIf { PasskeyHelperSwitch.isOn(context) && ComponentList.contains(list.value, PasskeyHelperSwitch.name(context)) })
            is CellRead.Unknown -> list
        }
        // Another identity cannot look into the folder, and "not found" would pass for "switched off".
        is ModuleComponentCell -> if (hasRoot()) rootModule.readComponent(cell.component) else CellRead.Unknown("needs root")
        is CommandCell ->
            if (hasShell()) cell.readWith(executor::exec)
            else withContext(Dispatchers.IO) { readAsApp(cell) }
    }

    /** What any app may see. Enough for the check-up, and for undoing settings once that permission is granted. */
    private fun readAsApp(cell: CommandCell): CellRead = when {
        cell is SettingCell && cell.user == 0 -> direct.read(cell)
        cell is PackageStateCell && cell.user == 0 -> runCatching {
            CellRead.Known(if (context.packageManager.getApplicationInfo(cell.pkg, 0).enabled) "enabled" else "disabled")
        }.getOrElse { CellRead.Unknown("not installed") }
        cell is DozeWhitelistCell -> CellRead.Known(
            "1".takeIf { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(cell.pkg) },
        )
        cell is AppOpCell && cell.user == 0 && cell.op.toIntOrNull() == null -> readOp(cell)
        cell is DefaultImeCell -> direct.read(SettingCell(SettingsNamespace.SECURE, Settings.Secure.DEFAULT_INPUT_METHOD))
        cell is ImeEnabledCell -> runCatching {
            val enabled = context.getSystemService(InputMethodManager::class.java).enabledInputMethodList
            CellRead.Known("1".takeIf { enabled.any { ComponentName.unflattenFromString(it.id) == ComponentName.unflattenFromString(cell.imeId) } })
        }.getOrElse { CellRead.Unknown(it.message ?: it.javaClass.simpleName) }
        else -> CellRead.Unknown("needs more access")
    }

    private fun readOp(cell: AppOpCell): CellRead = runCatching {
        val uid = context.packageManager.getPackageUid(cell.pkg, 0)
        val mode = context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpRawNoThrow("android:${cell.op.lowercase()}", uid, cell.pkg)
        when (mode) {
            AppOpsManager.MODE_ALLOWED -> CellRead.Known("allow")
            AppOpsManager.MODE_IGNORED -> CellRead.Known("ignore")
            AppOpsManager.MODE_ERRORED -> CellRead.Known("deny")
            else -> CellRead.Unknown("mode $mode")
        }
    }.getOrElse { CellRead.Unknown(it.message ?: it.javaClass.simpleName) }

    /** An original that no command can express must not stop the rest from being restored. */
    override suspend fun write(cell: Cell, value: String?): String? = try {
        // Undoing runs step by step, so the previous keyboard may have failed to come back.
        if (cell is ImeEnabledCell && value != "1" && read(DefaultImeCell) == CellRead.Known(cell.imeId)) "still the current keyboard"
        else writeUnchecked(cell, value)
    } catch (e: IllegalArgumentException) {
        e.message ?: e.javaClass.simpleName
    }

    private suspend fun writeUnchecked(cell: Cell, value: String?): String? = when (cell) {
        is HookFlagCell -> withContext(Dispatchers.IO) {
            hooks.update { c -> c.copy(flags = if (value == "1") c.flags + cell.flag else c.flags - cell.flag) }
        }
        is HookAppCell -> withContext(Dispatchers.IO) { hooks.setApp(cell.list, cell.pkg, value == "1") }
        is AppFlagCell -> {
            val on = value == "1"
            val problem = when (cell.flag) {
                AppFlags.NAVIGATION_SEARCH -> watch.sync(appFlags.tasks.copy(navigation = on))
                AppFlags.POWER_KEY -> watch.sync(appFlags.tasks.copy(powerKey = on))
                AppFlags.CONNECTION_CHECK -> watch.sync(appFlags.tasks.copy(connection = on))
                else -> null
            }
            if (problem == null) withContext(Dispatchers.IO) { appFlags.set(cell.flag, on) }
            if (problem == null && hasShell()) standIn.prepare()
            problem
        }
        is WatchAppCell -> {
            val next = appFlags.tasks.with(cell.list, cell.pkg, value == "1")
            watch.sync(next) ?: withContext(Dispatchers.IO) {
                appFlags.tasks = next
                if (hasShell()) standIn.prepare()
                null
            }
        }
        is SettingListItemCell -> when (val list = read(cell.list)) {
            is CellRead.Known -> {
                val next = if (value == "1") ListSetting.add(list.value, listOf(cell.item)) else ListSetting.remove(list.value, cell.item)
                if (next == null) null else write(cell.list, next)
            }
            is CellRead.Unknown -> list.reason
        }
        is PasskeyHelperCell -> when (val list = read(cell.list)) {
            is CellRead.Known -> {
                val on = value == "1"
                val name = PasskeyHelperSwitch.name(context)
                // The system only accepts a service that is switched on, and drops one that is not.
                if (on) PasskeyHelperSwitch.set(context, true)
                val next = if (on) ComponentList.add(list.value, name) else ComponentList.remove(list.value, name)
                val problem = if (next == list.value) null else write(cell.list, next)
                PasskeyHelperSwitch.set(context, if (problem == null) on else !on)
                problem
            }
            is CellRead.Unknown -> list.reason
        }
        is ModuleComponentCell -> if (hasRoot()) rootModule.writeComponent(cell.component, value == "1") else "needs root"
        is CommandCell ->
            if (!hasShell() && direct.handles(cell)) withContext(Dispatchers.IO) { direct.write(cell as SettingCell, value) }
            else executor.exec(cell.writeCommand(value)).let { r ->
                val text = r.stderr.ifBlank { r.stdout }.trim()
                // Several framework commands print an error and still exit with 0.
                if (r.isSuccess && !text.startsWith("Error") && "Exception" !in text) null.also { cell.followUp(value)?.let { executor.exec(it) } }
                else text.take(200).ifEmpty { "exit ${r.exitCode}" }
            }
    }
}
