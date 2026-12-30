// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.Topic
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.HookState
import com.kizakiworks.dejima.privilege.ModuleState
import com.kizakiworks.dejima.search.openCircleToSearch
import com.kizakiworks.dejima.features.R as FeatureR

internal class TopicText(val title: String, val icon: String, val tone: Tone, val status: String) {
    /** Without anything to report, the words under the title are only a hint. */
    val news get() = status.takeIf { tone != Tone.OFF && it.isNotEmpty() }
}

@Composable
internal fun topicEntry(model: MainViewModel, topic: Topic): Entry {
    val text = topicText(model, topic)
    return Entry(
        "topic_${topic.name}", text.title, text.status, text.tone, text.icon, open = { model.show(Overlay.More(topic)) },
        details = {
            text.news?.let { StatusBand(it, text.tone) }
            TopicBody(model, topic)
        },
    )
}

@Composable
internal fun topicText(model: MainViewModel, topic: Topic): TopicText = when (topic) {
    Topic.CONNECTION -> {
        val answer by model.pushStatus.collectAsStateWithLifecycle()
        val push = answer?.getOrNull()
        TopicText(
            stringResource(R.string.connection_title), "x_conn", if (push == null) Tone.OFF else if (push.connected) Tone.GOOD else Tone.WARN,
            when {
                answer == null -> stringResource(R.string.connection_ask)
                push == null -> stringResource(R.string.connection_unknown)
                push.connected -> stringResource(R.string.connection_up)
                else -> stringResource(R.string.connection_down)
            },
        )
    }
    Topic.LIMITS -> TopicText(stringResource(R.string.limits_title), "x_limits", Tone.OFF, stringResource(R.string.limits_short))
    Topic.SEARCH -> TopicText(stringResource(R.string.search_title), "x_circle", Tone.OFF, stringResource(R.string.search_short))
    Topic.MODULE -> {
        val status by model.rootModule.status.collectAsStateWithLifecycle()
        val env by model.environment.status.collectAsStateWithLifecycle()
        val (tone, text) = when (status?.state) {
            ModuleState.ACTIVE -> if (status?.outdated == true) Tone.WARN to R.string.module_outdated else Tone.GOOD to R.string.module_active
            ModuleState.WAITING_FOR_REBOOT -> Tone.WARN to R.string.module_waiting
            ModuleState.DISABLED -> Tone.WARN to R.string.module_disabled
            ModuleState.RESCUED -> Tone.WARN to R.string.module_rescued
            else -> Tone.OFF to when {
                env.mode != WorkingMode.FULL -> R.string.lock_full
                Capability.ROOT !in env.capabilities -> R.string.module_no_root
                else -> R.string.module_missing
            }
        }
        TopicText(stringResource(R.string.module_title), "x_module", tone, stringResource(text))
    }
    Topic.HOOKS -> {
        val framework by model.hooks.framework.collectAsStateWithLifecycle()
        val status by model.environment.hookStatus.collectAsStateWithLifecycle()
        val (tone, text) = when {
            framework == null -> Tone.OFF to R.string.hook_no_framework
            status == null -> Tone.WARN to R.string.hook_waiting
            status?.safeMode == true -> Tone.WARN to R.string.hook_state_paused
            else -> Tone.GOOD to R.string.hook_loaded
        }
        TopicText(stringResource(R.string.hook_title), "x_hook", tone, stringResource(text))
    }
    Topic.INSTALL -> TopicText(stringResource(R.string.install_title), "x_apk", Tone.OFF, stringResource(R.string.install_short))
    Topic.PHONE -> TopicText(stringResource(R.string.phone_title), "x_phone", Tone.OFF, stringResource(R.string.phone_short))
}

@Composable
internal fun TopicBody(model: MainViewModel, topic: Topic) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    when (topic) {
        Topic.CONNECTION -> Connection(model)
        Topic.LIMITS -> Limits(model)
        Topic.SEARCH -> Search()
        Topic.MODULE -> Module(model)
        Topic.HOOKS -> Hooks(model)
        Topic.INSTALL -> Install(model)
        Topic.PHONE -> Phone(model)
    }
}

@Composable
private fun Connection(model: MainViewModel) {
    val context = LocalContext.current
    val env by model.environment.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val answer by model.pushStatus.collectAsStateWithLifecycle()
    BodyText(stringResource(R.string.connection_text))
    answer?.getOrNull()?.let { push ->
        Facts(
            listOfNotNull(
                push.server?.let { Fact(stringResource(R.string.connection_server), it) },
                push.since?.let { Fact(stringResource(R.string.connection_since), it) },
                push.failedLogins?.let { Fact(stringResource(R.string.connection_failures), it.toString()) },
            ),
        )
    }
    Actions {
        if (Capability.SHELL in env.capabilities) {
            LookButton(stringResource(R.string.action_check), { model.checkPush(false) }, enabled = !busy)
            LookButton(stringResource(R.string.connection_retry), { model.checkPush(true) }, enabled = !busy)
        }
        LookButton(stringResource(R.string.connection_open), {
            val page = Intent().setComponent(ComponentName("com.google.android.gms", "com.google.android.gms.gcm.GcmDiagnostics"))
            runCatching { context.startActivity(page) }.onFailure { model.show(Overlay.Message(R.string.connection_failed, null)) }
        })
    }
}

private val POWER_PAGE = ComponentName("com.miui.securitycenter", "com.miui.powercenter.legacypowerrank.PowerDetailActivity")

/** Pages of the phone itself. Brands move them around, so the first one that exists is taken. */
@Composable
private fun Limits(model: MainViewModel) {
    val context = LocalContext.current
    val autostart = remember {
        model.devices.settingsScreens.map { Intent().setComponent(ComponentName(it.packageName, it.className)) }
            .firstOrNull { page ->
                runCatching { context.packageManager.getActivityInfo(page.component!!, 0) }.getOrNull()?.let { found ->
                    found.exported && found.permission.let { it == null || context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
                } ?: false
            }
    }
    // ColorOS 16 keeps other apps out of its list. The settings themselves still lead there.
    val byHand = autostart == null && model.devices.info.romId == "coloros"
    fun open(page: Intent) = runCatching { context.startActivity(page) }.onFailure { model.show(Overlay.Message(R.string.limits_failed, null)) }
    BodyText(stringResource(R.string.limits_text))
    if (byHand) BodyText(stringResource(R.string.limits_coloros))
    if (model.devices.info.romId == "magicos") BodyText(stringResource(R.string.limits_magicos))
    Actions {
        if (autostart != null) LookButton(stringResource(R.string.limits_autostart), { open(autostart) })
        if (byHand) LookButton(stringResource(R.string.limits_settings), { open(Intent(Settings.ACTION_SETTINGS)) })
        LookButton(stringResource(R.string.limits_battery), { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })
    }
    if (model.devices.info.romId == "hyperos") PowerPages(model, ::open)
}

/** What the user sets there is kept by HyperOS itself. Its own list of apps leads to the same page, only much further down. */
@Composable
private fun PowerPages(model: MainViewModel, open: (Intent) -> Unit) {
    val apps by produceState(emptyList<Pair<String, String>>()) { value = model.pushApps() }
    if (apps.isEmpty()) return
    SmallTitle(stringResource(R.string.limits_power))
    BodyText(stringResource(R.string.limits_power_text))
    Actions {
        apps.forEach { (pkg, label) -> LookButton(label, { open(Intent().setComponent(POWER_PAGE).putExtra("package_name", pkg)) }) }
    }
}

@Composable
private fun Search() {
    val context = LocalContext.current
    BodyText(stringResource(R.string.search_text))
    LookButton(stringResource(R.string.action_try), { openCircleToSearch(context) })
}

@Composable
private fun Module(model: MainViewModel) {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val status by model.rootModule.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    BodyText(stringResource(R.string.module_text))
    env.rootProvider?.let { Facts(listOf(Fact("Root", it.displayName))) }
    if (Capability.ROOT in env.capabilities) {
        val fresh = (status?.state ?: ModuleState.NOT_INSTALLED) == ModuleState.NOT_INSTALLED
        LookButton(stringResource(if (fresh) R.string.module_install else R.string.module_reinstall), model::installModule, enabled = !busy)
    }
}

@Composable
private fun Hooks(model: MainViewModel) {
    val framework by model.hooks.framework.collectAsStateWithLifecycle()
    val status by model.environment.hookStatus.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    BodyText(stringResource(R.string.hook_text))
    val s = status
    if (framework != null && s == null) Notice(stringResource(R.string.hook_not_loaded))
    if (s?.safeMode == true) Notice(stringResource(R.string.hook_safe_mode))
    val lines = listOfNotNull(framework?.let { Fact(it.name, "${it.version} (API ${it.api})") }) +
        s?.hooks.orEmpty().filterValues { it != HookState.OFF }.toSortedMap().map { (name, state) ->
            // While paused, a restart alone changes nothing.
            val paused = s?.safeMode == true && state == HookState.NEEDS_REBOOT
            Fact(hookName(name), if (paused) stringResource(R.string.hook_state_paused) else hookState(state, s?.hits?.get(name) ?: 0))
        }
    if (lines.isNotEmpty()) Facts(lines)
    if (s?.safeMode == true) LookButton(stringResource(R.string.hook_retry), model::retryHooks, enabled = !busy)
}

@Composable
private fun hookName(flag: String): String = when (flag) {
    HookFlags.PUSH_WAKE -> stringResource(FeatureR.string.push_wake_title)
    HookFlags.PUSH_UNFREEZE -> stringResource(FeatureR.string.push_connection_title)
    HookFlags.KEEP_ASSISTANT -> stringResource(FeatureR.string.google_assistant_title)
    HookFlags.REMOVE_CN_MARKER -> stringResource(FeatureR.string.google_region_title)
    HookFlags.HIDE_DEVELOPER -> stringResource(FeatureR.string.system_developer_title)
    HookFlags.POWER_KEY_ASSISTANT -> stringResource(FeatureR.string.google_power_title)
    HookFlags.NAVIGATION_SEARCH -> stringResource(FeatureR.string.google_navigation_title)
    HookFlags.GOOGLE_PASSKEY -> stringResource(FeatureR.string.google_passkey_title)
    else -> flag
}

@Composable
private fun hookState(state: HookState, hits: Long): String = when (state) {
    HookState.ACTIVE -> stringResource(R.string.hook_state_active, hits)
    HookState.NEEDS_REBOOT -> stringResource(R.string.state_reboot)
    HookState.NOT_FOUND -> stringResource(R.string.hook_state_not_found)
    HookState.FAILED -> stringResource(R.string.hook_state_failed)
    HookState.OFF -> ""
}

@Composable
private fun Install(model: MainViewModel) {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.show(Overlay.InstallApk(uri))
    }
    BodyText(stringResource(R.string.install_text))
    if (Capability.SHELL in env.capabilities) {
        // Some file managers do not know the APK type.
        LookButton(stringResource(R.string.install_pick), { pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) })
    } else {
        BodyText(lockText(setOf(Capability.SHELL), env.mode))
    }
}

@Composable
private fun Phone(model: MainViewModel) {
    val facts by model.phoneFacts.collectAsStateWithLifecycle()
    BodyText(stringResource(R.string.phone_text))
    if (facts.isNotEmpty()) Facts(facts.map { Fact(stringResource(it.titleRes), it.value) })
    LookButton(stringResource(R.string.action_check), model::loadPhoneFacts)
}
