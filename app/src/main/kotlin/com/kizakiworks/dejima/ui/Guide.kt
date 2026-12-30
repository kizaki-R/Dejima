// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.privilege.ModuleState
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.ui.R as LookR
import kotlinx.coroutines.delay

private const val SHIZUKU_SITE = "https://shizuku.rikka.app/download/"
private const val PLATFORM_TOOLS = "https://developer.android.com/tools/releases/platform-tools"

internal enum class BasicStep { INSTALL, DEBUGGING, START, ALLOW }

/** The switches in the developer options. [wireless] is null where the phone does not say. */
internal data class Debugging(val developer: Boolean, val usb: Boolean, val wireless: Boolean?) {
    fun ready(byPhone: Boolean) = usb && (!byPhone || wireless != false)
}

/** Where the user is, worked out from the phone alone, so that leaving and coming back changes nothing. */
internal fun basicStep(shizuku: ShizukuState, debugging: Debugging, byPhone: Boolean): BasicStep? = when (shizuku) {
    ShizukuState.NOT_INSTALLED -> BasicStep.INSTALL
    ShizukuState.NOT_RUNNING -> if (debugging.ready(byPhone)) BasicStep.START else BasicStep.DEBUGGING
    ShizukuState.NOT_GRANTED -> BasicStep.ALLOW
    ShizukuState.READY -> null
}

internal fun Context.show(address: String) = runCatching { startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }

/** Names the Play Store, because on mainland phones a store link opens the brand's own store. */
internal fun Context.openPlayStore(pkg: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri()).setPackage("com.android.vending")) }
        .onFailure { show("https://play.google.com/store/apps/details?id=$pkg") }
}

private fun Context.openShizuku() = runCatching { startActivity(packageManager.getLaunchIntentForPackage(ShizukuConnection.MANAGER_PACKAGE)) }

/** Scrolls to [row] where the settings app of the brand allows it. */
internal fun Context.openDeveloperOptions(row: String) = runCatching {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", row)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", row) }),
    )
}

private fun Context.copy(text: String) = getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

private fun Context.debugging(): Debugging {
    fun read(key: String) = runCatching { Settings.Global.getInt(contentResolver, key, 0) == 1 }.getOrNull()
    return Debugging(read(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) != false, read(Settings.Global.ADB_ENABLED) != false, read("adb_wifi_enabled"))
}

/** What is left to do for the mode in use, and what to know once everything is done. */
@Composable
internal fun SetupPage(model: MainViewModel, padding: PaddingValues) {
    val mode by model.mode.collectAsStateWithLifecycle()
    val env by model.environment.status.collectAsStateWithLifecycle()
    val steps = if (mode == WorkingMode.FULL) fullSteps(model) else basicSteps(model)
    val busy by model.busy.collectAsStateWithLifecycle()
    PageList(padding) {
        if (steps.any { !it.done }) {
            item("steps") { Column(Modifier.padding(top = 8.dp)) { StepList(steps) } }
            item("change") { LookButton(stringResource(R.string.access_change), { model.changeMode() }, Modifier.fillMaxWidth().padding(top = 12.dp), ButtonKind.LINK) }
            return@PageList
        }
        val full = mode == WorkingMode.FULL
        item("ready") {
            ReadyHead(
                stringResource(R.string.guide_ready, stringResource(if (full) LookR.string.mode_full else LookR.string.mode_basic)),
                stringResource(R.string.guide_ready_text, steps.size),
            )
        }
        if (!full) item("later") {
            val limited = remember(env) { model.shizukuLimited() }
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                if (limited) brandHint(model)?.let { Notice(it) }
                Group(
                    Section(
                        "later", Zone.OTHER, stringResource(R.string.guide_later),
                        listOf(
                            Entry("start", stringResource(R.string.guide_later_start), stringResource(R.string.guide_later_start_text), Tone.OFF, "refresh"),
                            Entry("wireless", stringResource(R.string.guide_later_wireless), stringResource(R.string.guide_later_wireless_text), Tone.OFF, "refresh"),
                            Entry("stay", stringResource(R.string.guide_later_stay), stringResource(R.string.guide_later_stay_text), Tone.OFF, "check"),
                        ),
                    ),
                )
                if (Capability.SHELL in env.capabilities && !env.hasSecureSettings) Group(
                    Section("keep", Zone.OTHER, stringResource(R.string.guide_keep)) {
                        BodyText(stringResource(R.string.permission_text))
                        LookButton(stringResource(R.string.permission_grant), model::keepSettingsPermission, enabled = !busy)
                    },
                )
            }
        }
        item("go") { LookButton(stringResource(R.string.guide_finish), model::finishGuide, Modifier.fillMaxWidth().padding(top = 24.dp), ButtonKind.MAIN, height = 52.dp) }
    }
}

@Composable
internal fun brandHint(model: MainViewModel): String? = when (model.devices.info.romId) {
    // Not once the switch is on. Then something else is the reason.
    "hyperos" -> if (model.devices.prop("persist.security.adbinput") == "1") null else stringResource(R.string.hint_hyperos)
    "coloros" -> stringResource(R.string.hint_coloros)
    else -> null
}

@Composable
private fun basicSteps(model: MainViewModel): List<StepUi> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val env by model.environment.status.collectAsStateWithLifecycle()
    // Android 10 can only be reached with a cable.
    val wireless = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    var byPhone by rememberSaveable { mutableStateOf(wireless) }
    val debugging by produceState(remember { context.debugging() }) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = context.debugging()
                model.lookForShizuku()
                delay(1_000)
            }
        }
    }
    val now = basicStep(env.shizuku, debugging, byPhone)
    // The window is the same one the button opens. Asking once saves a tap.
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(env.shizuku) {
        if (env.shizuku == ShizukuState.NOT_GRANTED && !asked) {
            asked = true
            model.requestShizuku()
        }
    }
    fun done(step: BasicStep) = now == null || step < now
    val go = stringResource(R.string.guide_go)
    val ready = stringResource(R.string.access_ready)
    val ways: @Composable () -> Unit = {
        if (wireless) Options(
            null,
            listOf(
                Option(stringResource(R.string.guide_by_phone), byPhone) { byPhone = true },
                Option(stringResource(R.string.guide_by_computer), !byPhone) { byPhone = false },
            ),
            true,
        )
    }
    fun step(step: BasicStep, title: String, note: String, body: @Composable ColumnScope.() -> Unit) = StepUi(title, if (done(step)) ready else note, done(step), body)
    return listOf(
        step(BasicStep.INSTALL, stringResource(R.string.guide_install), "") {
            BodyText(stringResource(R.string.guide_install_text))
            LookButton(stringResource(R.string.shizuku_get), { context.show(SHIZUKU_SITE) }, Modifier.fillMaxWidth(), ButtonKind.MAIN, height = 50.dp)
            Waiting(stringResource(R.string.guide_install_wait))
        },
        step(BasicStep.DEBUGGING, stringResource(if (byPhone) R.string.guide_debug_phone else R.string.guide_debug_computer), stringResource(R.string.guide_debug_note)) {
            ways()
            Instructions(
                listOfNotNull(
                    (stringResource(if (model.devices.info.romId == "hyperos") R.string.guide_developer_hyperos else R.string.guide_developer) to
                        Act(go) { runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) } }).takeIf { !debugging.developer },
                    stringResource(if (byPhone) R.string.guide_debug_phone_do else R.string.guide_debug_computer_do) to
                        Act(go, debugging.developer) { context.openDeveloperOptions(if (byPhone && debugging.usb) "toggle_adb_wireless" else "enable_adb") },
                ),
            )
            brandHint(model)?.let { Notice(it) }
            Waiting(stringResource(R.string.guide_debug_wait))
        },
        step(BasicStep.START, stringResource(R.string.guide_start_shizuku), stringResource(R.string.guide_start_note)) {
            ways()
            var pair by rememberSaveable { mutableStateOf(!model.wasReady) }
            val shizuku = Act(go) { context.openShizuku() }
            when {
                !byPhone -> Instructions(
                    listOf(
                        stringResource(R.string.guide_pc_tools) to Act(stringResource(R.string.guide_copy)) { context.copy(PLATFORM_TOOLS) },
                        stringResource(R.string.guide_pc_connect) to null,
                        stringResource(R.string.guide_pc_command) to shizuku,
                    ),
                )
                pair -> Instructions(
                    listOf(
                        stringResource(R.string.guide_pair_open) to shizuku,
                        stringResource(R.string.guide_pair_code) to Act(go) { context.openDeveloperOptions("toggle_adb_wireless") },
                        stringResource(R.string.guide_pair_enter) to null,
                        stringResource(R.string.guide_pair_start) to null,
                    ),
                )
                else -> {
                    BodyText(stringResource(R.string.guide_again_text))
                    Instructions(listOf(stringResource(R.string.guide_again_start) to shizuku))
                    LookButton(stringResource(R.string.guide_again_pair), { pair = true }, kind = ButtonKind.LINK)
                }
            }
            if (byPhone && pair) BodyText(stringResource(R.string.guide_pair_help))
            Waiting(stringResource(R.string.guide_start_wait))
        },
        step(BasicStep.ALLOW, stringResource(R.string.guide_allow), stringResource(R.string.guide_allow_note)) {
            BodyText(stringResource(R.string.guide_allow_text))
            Actions {
                LookButton(stringResource(R.string.access_grant), model::requestShizuku, kind = ButtonKind.MAIN)
                LookButton(stringResource(R.string.shizuku_open), { context.openShizuku() })
            }
        },
    )
}

@Composable
private fun fullSteps(model: MainViewModel): List<StepUi> {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val module by model.rootModule.status.collectAsStateWithLifecycle()
    val framework by model.hooks.framework.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val root = Capability.ROOT in env.capabilities
    val state = module?.state?.takeIf { root }
    val installed = state != null && state != ModuleState.NOT_INSTALLED && state != ModuleState.RESCUED
    val live = installed && env.bootModuleActive && env.systemHookLoaded
    val ready = stringResource(R.string.access_ready)
    return listOf(
        StepUi(stringResource(R.string.step_root), if (root) env.rootProvider?.displayName ?: ready else stringResource(R.string.step_root_text), root) {
            BodyText(stringResource(R.string.guide_root_text))
            LookButton(stringResource(R.string.hook_retry), model::refresh, Modifier.fillMaxWidth(), ButtonKind.MAIN, !busy, 50.dp)
        },
        StepUi(stringResource(R.string.step_module), if (installed) ready else stringResource(R.string.step_module_text), installed) {
            BodyText(stringResource(R.string.guide_module_text))
            LookButton(stringResource(R.string.module_install), model::installModule, Modifier.fillMaxWidth(), ButtonKind.MAIN, !busy, 50.dp)
        },
        StepUi(stringResource(R.string.step_lsposed), framework?.let { "${it.name} ${it.version}" } ?: stringResource(R.string.step_lsposed_text), framework != null) {
            Instructions(listOf(R.string.guide_lsposed_open, R.string.guide_lsposed_enable, R.string.guide_lsposed_scope).map { stringResource(it) to null })
            Waiting(stringResource(R.string.guide_lsposed_wait))
        },
        StepUi(stringResource(R.string.step_restart), if (live) ready else stringResource(R.string.guide_restart_note), live) {
            BodyText(stringResource(R.string.guide_restart_text))
        },
    )
}
