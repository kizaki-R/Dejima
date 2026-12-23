package com.kizakiworks.dejima.ui

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.OptionSpec
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookState
import com.kizakiworks.dejima.privilege.CircleToSearch
import com.kizakiworks.dejima.privilege.FeatureState
import com.kizakiworks.dejima.privilege.ModuleState

@Composable
fun FeaturePage(model: MainViewModel, category: FeatureCategory, insets: PaddingValues) {
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val onlyUsable by model.onlyUsable.collectAsStateWithLifecycle()
    // Things that cannot work on this phone go to the end instead of vanishing without a reason.
    val features = model.runtime.features.filter { it.category == category }
        .sortedBy { states[it.id]?.health?.state == HealthState.UNSUPPORTED }
        .filter { !onlyUsable || states[it.id]?.strategy?.run { missing.isEmpty() && support.canApply } == true || states[it.id]?.applied == true }
    PanelGrid(pagePadding(insets)) {
        fullWidth("filter") {
            Row {
                FilterChip(onlyUsable, { model.setOnlyUsable(!onlyUsable) }, { Text(stringResource(R.string.filter_usable)) })
            }
        }
        if (features.isEmpty()) fullWidth("empty") { BodyText(stringResource(R.string.filter_empty)) }
        when (category) {
            FeatureCategory.PUSH -> {
                item("diagnostics") { ConnectionPanel(model) }
                item("limits") { LimitsPanel(model) }
            }
            FeatureCategory.GOOGLE -> item("search") { SearchPanel() }
            FeatureCategory.SYSTEM -> {
                item("module") { ModulePanel(model) }
                item("hooks") { HookPanel(model) }
            }
            FeatureCategory.TOOLBOX -> Unit
        }
        items(features, key = { it.id }) { FeatureCard(model, it, states[it.id] ?: FeatureState()) }
        if (category == FeatureCategory.TOOLBOX) {
            item("install") { InstallPanel(model) }
            item("phone") { PhonePanel(model) }
        }
    }
}

@Composable
private fun FeatureCard(model: MainViewModel, feature: Feature, state: FeatureState) {
    val choices by model.choices.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val mode by model.mode.collectAsStateWithLifecycle()
    val way = state.strategy
    val locked = way?.missing.orEmpty()
    val available = way != null && way.support.canApply
    Panel {
        PanelTitle(stringResource(feature.titleRes))
        // An optional extra that is not in use is no problem. One that was applied and got lost is.
        val unused = !feature.partOfCheckup && !state.applied && state.health.state == HealthState.WARNING
        when {
            state.needsSelection -> StatusLine(HealthState.UNKNOWN, text = stringResource(R.string.state_pick_first))
            unused -> StatusLine(HealthState.UNKNOWN, text = stringResource(R.string.state_inactive))
            else -> StatusLine(state.health.state)
        }
        state.health.detailRes?.let { BodyText(stringResource(it)) }
        state.health.progress?.takeUnless { unused }?.let { (done, all) -> BodyText(stringResource(R.string.state_progress, done, all)) }
        state.health.detail?.let { CodeText(it) }
        BodyText(stringResource(feature.descriptionRes))
        if (state.rebootPending) Tag(stringResource(R.string.state_reboot), emphasized = true)
        if (way != null) Tags {
            if (state.applied) Tag(stringResource(R.string.state_applied))
            Tag(supportLabel(way.support), emphasized = way.support == SupportLevel.POSSIBLE)
            Tag(riskLabel(way.risk))
            Tag(stringResource(way.titleRes))
            if (feature.temporary) Tag(stringResource(R.string.state_temporary))
        }
        if (available && state.alternatives.size > 1) {
            ChipRow(R.string.option_way) {
                state.alternatives.forEach {
                    FilterChip(it.id == way.id, { model.chooseWay(feature, it.id) }, { Text(stringResource(it.titleRes)) }, enabled = !busy)
                }
            }
        }
        if (available) feature.options.forEach { OptionRow(model, feature, it, choices.options["${feature.id}/${it.key}"], !busy) }
        if (locked.isNotEmpty()) BodyText(lockedText(locked, mode))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val picked = choices.selections[feature.selectionKey].orEmpty().size
            if (feature.picksApps && available) {
                OutlinedButton({ model.show(Overlay.Picker(feature)) }, enabled = !busy) {
                    Text(if (picked == 0) stringResource(R.string.action_pick) else pluralStringResource(R.plurals.apps_picked, picked, picked))
                }
            }
            val done = state.health.state == HealthState.HEALTHY || state.health.state == HealthState.NOT_NEEDED
            if (available && locked.isEmpty() && !state.needsSelection && (state.leftOver || !done && !state.rebootPending)) {
                Button({ model.preview(feature.id) }, enabled = !busy) {
                    Text(stringResource(if (state.applied) R.string.action_apply_again else R.string.action_review))
                }
            }
            if (state.applied) TextButton({ model.undo(feature.id) }, enabled = !busy) { Text(stringResource(R.string.action_undo)) }
        }
    }
}

@Composable
private fun lockedText(missing: Set<Capability>, mode: WorkingMode): String = missing
    // Shizuku is of no use in root mode.
    .map { capabilityLabel(if (it == Capability.SHELL && mode == WorkingMode.ROOT) Capability.ROOT else it) }
    .distinct().joinToString(stringResource(R.string.list_separator))

@Composable
private fun OptionRow(model: MainViewModel, feature: Feature, spec: OptionSpec, stored: String?, enabled: Boolean) {
    val selected = spec.choices.firstOrNull { it.value == stored } ?: spec.choices.first()
    ChipRow(spec.titleRes) {
        spec.choices.forEach { choice ->
            FilterChip(
                choice == selected, { model.setOption(feature, spec.key, choice.value) },
                { Text(choice.labelRes?.let { stringResource(it) } ?: choice.label ?: choice.value) }, enabled = enabled,
            )
        }
    }
}

@Composable
private fun ChipRow(titleRes: Int, chips: @Composable () -> Unit) {
    Column {
        Text(stringResource(titleRes), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

@Composable
private fun ConnectionPanel(model: MainViewModel) {
    val context = LocalContext.current
    val env by model.environment.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val status by model.pushStatus.collectAsStateWithLifecycle()
    Panel {
        PanelTitle(stringResource(R.string.connection_title))
        status?.let { answer ->
            val push = answer.getOrNull()
            when {
                push == null -> StatusLine(HealthState.UNKNOWN, text = stringResource(R.string.connection_unknown))
                push.connected -> StatusLine(HealthState.HEALTHY, text = stringResource(R.string.connection_up))
                else -> StatusLine(HealthState.CRITICAL, text = stringResource(R.string.connection_down))
            }
            push?.server?.let { FactRow(stringResource(R.string.connection_server), it) }
            push?.since?.let { FactRow(stringResource(R.string.connection_since), it) }
            push?.failedLogins?.let { FactRow(stringResource(R.string.connection_failures), it.toString()) }
        }
        BodyText(stringResource(R.string.connection_text))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Capability.SHELL in env.capabilities) {
                OutlinedButton({ model.checkPush(false) }, enabled = !busy) { Text(stringResource(R.string.action_check)) }
                OutlinedButton({ model.checkPush(true) }, enabled = !busy) { Text(stringResource(R.string.connection_retry)) }
            }
            OutlinedButton({
                val page = Intent().setComponent(ComponentName("com.google.android.gms", "com.google.android.gms.gcm.GcmDiagnostics"))
                runCatching { context.startActivity(page) }.onFailure { model.show(Overlay.Message(R.string.connection_failed, null)) }
            }) { Text(stringResource(R.string.connection_open)) }
        }
    }
}

/** Pages of the phone itself. Brands move them around, so the first one that exists is taken. */
@Composable
private fun LimitsPanel(model: MainViewModel) {
    val context = LocalContext.current
    val autostart = remember {
        model.devices.settingsScreens.map { Intent().setComponent(ComponentName(it.packageName, it.className)) }
            .firstOrNull { page -> runCatching { context.packageManager.getActivityInfo(page.component!!, 0).exported }.getOrDefault(false) }
    }
    fun open(page: Intent) = runCatching { context.startActivity(page) }.onFailure { model.show(Overlay.Message(R.string.limits_failed, null)) }
    Panel {
        PanelTitle(stringResource(R.string.limits_title))
        BodyText(stringResource(R.string.limits_text))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (autostart != null) OutlinedButton({ open(autostart) }) { Text(stringResource(R.string.limits_autostart)) }
            OutlinedButton({ open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) { Text(stringResource(R.string.limits_battery)) }
        }
    }
}

@Composable
private fun SearchPanel() {
    val context = LocalContext.current
    Panel {
        PanelTitle(stringResource(R.string.search_title))
        BodyText(stringResource(R.string.search_text))
        OutlinedButton({
            if (CircleToSearch.start() != CircleToSearch.Result.STARTED) {
                Toast.makeText(context, R.string.search_failed, Toast.LENGTH_LONG).show()
            }
        }) { Text(stringResource(R.string.action_try)) }
    }
}

@Composable
private fun ModulePanel(model: MainViewModel) {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val status by model.rootModule.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    Panel {
        PanelTitle(stringResource(R.string.module_title))
        BodyText(stringResource(R.string.module_text))
        if (Capability.ROOT !in env.capabilities) {
            BodyText(stringResource(if (env.mode == WorkingMode.ROOT) R.string.module_no_root else R.string.module_root_mode))
            return@Panel
        }
        val state = status?.state ?: ModuleState.NOT_INSTALLED
        val (health, text) = when (state) {
            ModuleState.ACTIVE ->
                if (status?.outdated == true) HealthState.WARNING to R.string.module_outdated else HealthState.HEALTHY to R.string.module_active
            ModuleState.WAITING_FOR_REBOOT -> HealthState.WARNING to R.string.module_waiting
            ModuleState.DISABLED -> HealthState.WARNING to R.string.module_disabled
            ModuleState.RESCUED -> HealthState.CRITICAL to R.string.module_rescued
            ModuleState.NOT_INSTALLED -> HealthState.UNKNOWN to R.string.module_missing
        }
        StatusLine(health, text = stringResource(text))
        env.rootProvider?.let { FactRow(stringResource(R.string.fact_root), it.displayName) }
        OutlinedButton(model::installModule, enabled = !busy) {
            Text(stringResource(if (state == ModuleState.NOT_INSTALLED) R.string.module_install else R.string.module_reinstall))
        }
    }
}

@Composable
private fun HookPanel(model: MainViewModel) {
    val framework by model.hooks.framework.collectAsStateWithLifecycle()
    val status by model.environment.hookStatus.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    Panel {
        PanelTitle(stringResource(R.string.hook_title))
        BodyText(stringResource(R.string.hook_text))
        val s = status
        when {
            framework == null -> StatusLine(HealthState.UNKNOWN, text = stringResource(R.string.hook_no_framework))
            s == null -> StatusLine(HealthState.WARNING, text = stringResource(R.string.hook_not_loaded))
            s.safeMode -> StatusLine(HealthState.CRITICAL, text = stringResource(R.string.hook_safe_mode))
            else -> StatusLine(HealthState.HEALTHY, text = stringResource(R.string.hook_loaded))
        }
        framework?.let { FactRow(it.name, "${it.version} (API ${it.api})") }
        s?.hooks?.filterValues { it != HookState.OFF }?.toSortedMap()?.forEach { (name, state) ->
            // While paused, a restart alone changes nothing.
            val paused = s.safeMode && state == HookState.NEEDS_REBOOT
            FactRow(hookName(name), if (paused) stringResource(R.string.hook_state_paused) else hookState(state, s.hits[name] ?: 0))
        }
        if (s?.safeMode == true) OutlinedButton(model::retryHooks, enabled = !busy) { Text(stringResource(R.string.hook_retry)) }
    }
}

@Composable
private fun hookName(flag: String): String = when (flag) {
    com.kizakiworks.dejima.prefs.HookFlags.PUSH_WAKE -> stringResource(com.kizakiworks.dejima.features.R.string.push_wake_title)
    com.kizakiworks.dejima.prefs.HookFlags.PUSH_UNFREEZE -> stringResource(com.kizakiworks.dejima.features.R.string.push_connection_title)
    com.kizakiworks.dejima.prefs.HookFlags.KEEP_ASSISTANT -> stringResource(com.kizakiworks.dejima.features.R.string.google_assistant_title)
    com.kizakiworks.dejima.prefs.HookFlags.REMOVE_CN_MARKER -> stringResource(com.kizakiworks.dejima.features.R.string.google_region_title)
    com.kizakiworks.dejima.prefs.HookFlags.HIDE_DEVELOPER -> stringResource(com.kizakiworks.dejima.features.R.string.system_developer_title)
    com.kizakiworks.dejima.prefs.HookFlags.POWER_KEY_ASSISTANT -> stringResource(com.kizakiworks.dejima.features.R.string.google_power_title)
    com.kizakiworks.dejima.prefs.HookFlags.NAVIGATION_SEARCH -> stringResource(com.kizakiworks.dejima.features.R.string.google_navigation_title)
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
private fun InstallPanel(model: MainViewModel) {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.show(Overlay.InstallApk(uri))
    }
    Panel {
        PanelTitle(stringResource(R.string.install_title))
        BodyText(stringResource(R.string.install_text))
        if (Capability.SHELL in env.capabilities) {
            // Some file managers do not know the APK type.
            OutlinedButton({ pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }) {
                Text(stringResource(R.string.install_pick))
            }
        } else {
            BodyText(lockedText(setOf(Capability.SHELL), env.mode))
        }
    }
}

@Composable
private fun PhonePanel(model: MainViewModel) {
    val facts by model.phoneFacts.collectAsStateWithLifecycle()
    Panel {
        PanelTitle(stringResource(R.string.phone_title))
        BodyText(stringResource(R.string.phone_text))
        facts.forEach { FactRow(stringResource(it.titleRes), it.value) }
        OutlinedButton(model::loadPhoneFacts) { Text(stringResource(R.string.action_check)) }
    }
}
