package com.kizakiworks.dejima.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.AppEntry
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.privilege.DisableLevel
import com.kizakiworks.dejima.privilege.PlannedStep
import com.kizakiworks.dejima.rootmodule.ModuleLayout
import com.kizakiworks.dejima.safety.StepOutcome

/** Switching off many system apps at once makes it impossible to tell which one caused a problem. */
private const val MAX_SYSTEM_APPS_PER_ROUND = 10

@Composable
fun Overlays(model: MainViewModel) {
    val overlay by model.overlay.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    when (val o = overlay) {
        null -> Unit
        is Overlay.Preview -> PreviewDialog(model, o, busy)
        is Overlay.Applied -> AppliedDialog(model, o)
        is Overlay.FixPreview -> FixDialog(model, o, busy)
        is Overlay.Fixed -> FixedDialog(model, o)
        is Overlay.Restored -> RestoredDialog(model, o, busy)
        is Overlay.Picker -> AppPicker(model, o.feature)
        is Overlay.Update -> UpdateDialog(model, o, busy)
        is Overlay.InstallApk -> InstallDialog(model, o)
        is Overlay.Message -> AlertDialog(
            onDismissRequest = model::close,
            confirmButton = { TextButton(model::close) { Text(stringResource(R.string.action_close)) } },
            title = { Text(stringResource(o.titleRes)) },
            text = o.text?.let { text -> { CodeText(text, Modifier.verticalScroll(rememberScrollState())) } },
        )
    }
}

@Composable
private fun PreviewDialog(model: MainViewModel, o: Overlay.Preview, busy: Boolean) {
    val feature = model.runtime.feature(o.plan.featureId)
    val way = o.plan.strategy
    val open = o.plan.steps.filterNot { it.alreadyOk }
    // These are put back by themselves when the phone restarts in between, and the user should hear about it.
    val restores = feature.temporary || open.any { (it.change.cell as? WatchAppCell)?.list in setOf(WatchList.DEVELOPER, WatchList.ACCESSIBILITY) }
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.apply(o.plan) }
    fun apply() {
        val missing = Build.VERSION.SDK_INT >= 33 && restores &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (missing) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else model.apply(o.plan)
    }
    AlertDialog(
        onDismissRequest = { if (!busy) model.close() },
        confirmButton = {
            Button(::apply, enabled = !busy) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = { TextButton(model::close, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(feature.titleRes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOfNotNull(feature.warningRes, way.warningRes).forEach { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (way.support == SupportLevel.POSSIBLE) BodyText(stringResource(R.string.preview_untested))
                if (way.risk != Risk.LOW) Tag(riskLabel(way.risk), emphasized = true)
                if (way.needsReboot) BodyText(stringResource(R.string.preview_reboot))
                if (restores) BodyText(stringResource(R.string.preview_restart))
                if (open.isNotEmpty() || o.plan.restores.isEmpty()) BodyText(stringResource(if (open.isEmpty()) R.string.preview_all_done else R.string.preview_text))
                PlanSteps(open)
                if (o.plan.restores.isNotEmpty()) {
                    BodyText(stringResource(R.string.preview_restores))
                    o.plan.restores.forEach { CodeText(it.id) }
                }
            }
        },
    )
}

@Composable
private fun PlanSteps(steps: List<PlannedStep>) {
    steps.forEach { step ->
        when (val cell = step.change.cell) {
            is ModuleComponentCell -> BodyText(
                stringResource(
                    when (cell.component) {
                        ModuleLayout.CN_MARKER -> R.string.step_marker
                        ModuleLayout.GOOGLE_CONFIG -> R.string.step_google_config
                        else -> R.string.step_shizuku
                    },
                ),
            )
            is HookFlagCell -> BodyText(stringResource(R.string.step_hook))
            is AppFlagCell -> BodyText(stringResource(R.string.step_app))
            is HookAppCell -> CodeText(cell.pkg)
            is WatchAppCell -> when (cell.list) {
                WatchList.ASSISTANT -> BodyText(stringResource(R.string.step_replace, cell.pkg))
                WatchList.ASSISTANT_TARGET -> BodyText(stringResource(R.string.step_open, cell.pkg))
                WatchList.DEVELOPER, WatchList.ACCESSIBILITY -> CodeText(cell.pkg)
            }
            is SettingListItemCell -> CodeText("${cell.list.id} + ${cell.item}")
            else -> CodeText(step.command.orEmpty())
        }
    }
}

@Composable
private fun FixDialog(model: MainViewModel, o: Overlay.FixPreview, busy: Boolean) = AlertDialog(
    onDismissRequest = { if (!busy) model.close() },
    confirmButton = { Button({ model.applyAll(o.plans) }, enabled = !busy) { Text(stringResource(R.string.action_apply)) } },
    dismissButton = { TextButton(model::close, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    title = { Text(stringResource(R.string.fix_action)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BodyText(stringResource(R.string.fix_text))
            o.plans.forEach { plan ->
                Text(stringResource(model.runtime.feature(plan.featureId).titleRes), style = MaterialTheme.typography.titleSmall)
                PlanSteps(plan.steps.filterNot { it.alreadyOk })
            }
        }
    },
)

@Composable
private fun FixedDialog(model: MainViewModel, o: Overlay.Fixed) = AlertDialog(
    onDismissRequest = model::close,
    confirmButton = { TextButton(model::close) { Text(stringResource(R.string.action_close)) } },
    title = { Text(stringResource(if (o.results.all { it.second.isSuccess }) R.string.applied_done else R.string.applied_partly)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            o.results.forEach { (plan, report) ->
                val state = if (report.isSuccess) HealthState.HEALTHY else HealthState.WARNING
                StatusLine(state, text = stringResource(model.runtime.feature(plan.featureId).titleRes))
                report.failed.forEach { step -> CodeText(listOfNotNull(step.change.cell.id, step.detail).joinToString("\n")) }
            }
        }
    },
)

@Composable
private fun AppliedDialog(model: MainViewModel, o: Overlay.Applied) {
    val report = o.report
    AlertDialog(
        onDismissRequest = model::close,
        confirmButton = { TextButton(model::close) { Text(stringResource(R.string.action_close)) } },
        title = {
            Text(
                stringResource(
                    when {
                        report.isSuccess -> R.string.applied_done
                        report.steps.none { it.outcome == StepOutcome.APPLIED || it.outcome == StepOutcome.UNVERIFIED } -> R.string.applied_failed
                        else -> R.string.applied_partly
                    },
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (report.isSuccess && o.plan.strategy.needsReboot) BodyText(stringResource(R.string.applied_reboot))
                if (report.steps.any { it.outcome == StepOutcome.UNVERIFIED }) BodyText(stringResource(R.string.applied_unverified))
                report.failed.forEach { step ->
                    StatusLine(HealthState.WARNING, text = step.change.cell.id)
                    step.detail?.let { CodeText(it) }
                }
                if (report.failed.isNotEmpty()) {
                    val hint = when (model.devices.info.romId) {
                        "hyperos" -> R.string.hint_hyperos
                        "coloros" -> R.string.hint_coloros
                        else -> null
                    }
                    hint?.let { BodyText(stringResource(it)) }
                }
            }
        },
    )
}

@Composable
private fun RestoredDialog(model: MainViewModel, o: Overlay.Restored, busy: Boolean) {
    val report = o.report
    val owners = report.conflicts.mapTo(mutableSetOf()) { it.entry.owner }
    val conflicts = owners.isNotEmpty()
    AlertDialog(
        onDismissRequest = model::close,
        confirmButton = {
            if (conflicts) TextButton({ model.undoAnyway(owners) }, enabled = !busy) { Text(stringResource(R.string.restore_force)) }
            else TextButton(model::close) { Text(stringResource(R.string.action_close)) }
        },
        dismissButton = if (conflicts) {
            { TextButton({ model.keepMine(owners) }, enabled = !busy) { Text(stringResource(R.string.restore_keep)) } }
        } else null,
        title = { Text(stringResource(if (report.isSuccess) R.string.restore_done else R.string.restore_partly)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val restored = report.steps.map { it.entry.owner }
                if (report.isSuccess && model.runtime.features.any { f -> f.id in restored && f.strategies.any { it.needsReboot } }) {
                    BodyText(stringResource(R.string.restore_reboot))
                }
                if (conflicts) BodyText(stringResource(R.string.restore_conflict))
                (report.conflicts + report.failed).forEach { step ->
                    CodeText(listOfNotNull(step.entry.cell.id, step.detail).joinToString("\n"))
                }
            }
        },
    )
}

@Composable
private fun UpdateDialog(model: MainViewModel, o: Overlay.Update, busy: Boolean) = AlertDialog(
    onDismissRequest = { if (!busy) model.close() },
    confirmButton = { Button({ model.installUpdate(o.release) }, enabled = !busy) { Text(stringResource(R.string.update_install)) } },
    dismissButton = { TextButton(model::close, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    title = { Text(stringResource(R.string.update_found, o.release.version)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyText(stringResource(R.string.update_text))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    },
)

@Composable
private fun InstallDialog(model: MainViewModel, o: Overlay.InstallApk) {
    var downgrade by remember { mutableStateOf(false) }
    var asPlay by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = model::close,
        confirmButton = { Button({ model.installApk(o.uri, downgrade, asPlay) }) { Text(stringResource(R.string.install_confirm)) } },
        dismissButton = { TextButton(model::close) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.install_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BodyText(stringResource(R.string.install_warning))
                CheckRow(stringResource(R.string.install_downgrade), null, downgrade) { downgrade = it }
                CheckRow(stringResource(R.string.install_as_play), null, asPlay) { asPlay = it }
            }
        },
    )
}

@Composable
private fun CheckRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, trailing: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Checkbox, onValueChange = onChange).heightIn(min = 56.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked, null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { CodeText(it) }
        }
        trailing?.let { Tag(it, emphasized = true) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPicker(model: MainViewModel, feature: Feature) {
    BackHandler(onBack = model::close)
    val before = remember(feature) { model.choices.selection(feature.selectionKey) }
    var picked by rememberSaveable(feature.id) { mutableStateOf(before) }
    var query by rememberSaveable { mutableStateOf("") }
    val apps by produceState<List<AppEntry>?>(null, feature) { value = model.appsFor(feature) }
    val limited = feature.appFilter == AppFilter.SYSTEM
    val full = limited && (picked - before).size >= MAX_SYSTEM_APPS_PER_ROUND
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(feature.titleRes), maxLines = 1) },
                navigationIcon = {
                    IconButton(model::close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = { TextButton({ model.setSelection(feature, picked) }) { Text(stringResource(R.string.action_done)) } },
            )
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.picker_search)) }, singleLine = true)
            if (full) BodyText(stringResource(R.string.picker_limit, MAX_SYSTEM_APPS_PER_ROUND), Modifier.padding(top = 8.dp))
            val list = apps
            if (list == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
                return@Column
            }
            val shown = remember(list, query, before) {
                list.filter { query.isBlank() || it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) }
                    .sortedByDescending { it.pkg in before }
            }
            if (shown.isEmpty()) BodyText(stringResource(R.string.picker_empty), Modifier.padding(top = 16.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.pkg }) { app ->
                    val on = app.pkg in picked
                    CheckRow(
                        app.label, app.pkg, on, enabled = on || !full,
                        trailing = when {
                            app.level == DisableLevel.CAREFUL -> stringResource(R.string.picker_careful)
                            app.usesPush -> stringResource(R.string.picker_push)
                            else -> null
                        },
                    ) { picked = if (it) picked + app.pkg else picked - app.pkg }
                }
            }
        }
    }
}
