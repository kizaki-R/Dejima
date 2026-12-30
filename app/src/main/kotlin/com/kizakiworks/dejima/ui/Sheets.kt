// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.AppLanguage
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.PasskeyHelperCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.privilege.FeatureState
import com.kizakiworks.dejima.privilege.Plan
import com.kizakiworks.dejima.privilege.PlannedStep
import com.kizakiworks.dejima.rootmodule.ModuleLayout
import com.kizakiworks.dejima.privilege.BackgroundWatch
import com.kizakiworks.dejima.safety.ApplyReport
import com.kizakiworks.dejima.safety.StepOutcome

/** The panel that belongs to what is on top. Null for the app list, which takes the whole screen. */
@Composable
internal fun sheetOf(model: MainViewModel, overlay: Overlay): SheetUi? {
    val busy by model.busy.collectAsStateWithLifecycle()
    val changing by model.changing.collectAsStateWithLifecycle()
    // Closing does not cancel what is already being changed, so the button must not say so.
    val cancel = Act(stringResource(if (changing) R.string.action_close else R.string.action_cancel), run = model::leave)
    return when (overlay) {
        is Overlay.Picker -> null
        is Overlay.Detail -> detailSheet(model, overlay.feature, busy, changing)
        is Overlay.More -> topicText(model, overlay.topic).let { text ->
            SheetUi(overlay, text.title, model::close, text.news, text.tone, text.icon) { TopicBody(model, overlay.topic) }
        }
        is Overlay.Applied -> {
            val report = overlay.report
            val title = when {
                report.isSuccess -> R.string.applied_done
                report.steps.none { it.outcome == StepOutcome.APPLIED || it.outcome == StepOutcome.UNVERIFIED } -> R.string.applied_failed
                else -> R.string.applied_partly
            }
            message(model, overlay, title, if (report.isSuccess) Tone.GOOD else Tone.WARN) { AppliedBody(model, overlay) }
        }
        is Overlay.FixPreview -> SheetUi(
            overlay, stringResource(R.string.fix_action), model::leave, cancel = cancel, confirm = Act(stringResource(R.string.action_apply), !busy) { model.applyAll(overlay.plans) },
        ) {
            BodyText(stringResource(R.string.fix_text))
            overlay.plans.forEach { plan ->
                SmallTitle(stringResource(model.runtime.feature(plan.featureId).titleRes))
                Steps(plan.steps.filterNot { it.alreadyOk }.map { stepText(it) })
            }
        }
        is Overlay.Fixed -> {
            val good = overlay.results.all { it.second.isSuccess }
            message(model, overlay, if (good) R.string.applied_done else R.string.applied_partly, if (good) Tone.GOOD else Tone.WARN) {
                overlay.results.forEach { (plan, report) ->
                    SmallTitle(stringResource(model.runtime.feature(plan.featureId).titleRes))
                    BodyText(stringResource(if (report.isSuccess) R.string.applied_done else R.string.applied_partly))
                    FailedSteps(report)
                }
            }
        }
        is Overlay.Restored -> {
            val report = overlay.report
            val owners = report.conflicts.mapTo(mutableSetOf()) { it.entry.owner }
            val title = stringResource(if (report.isSuccess) R.string.restore_done else R.string.restore_partly)
            SheetUi(
                overlay, title, model::close,
                cancel = Act(stringResource(R.string.restore_keep), !busy) { model.keepMine(owners) }.takeIf { owners.isNotEmpty() },
                confirm = if (owners.isNotEmpty()) Act(stringResource(R.string.restore_force), !busy) { model.undoAnyway(owners) } else Act(stringResource(R.string.action_close), run = model::close),
            ) {
                val restored = report.steps.map { it.entry.owner }
                if (report.isSuccess && model.runtime.features.any { f -> f.id in restored && f.strategies.any { it.needsReboot } }) BodyText(stringResource(R.string.restore_reboot))
                if (owners.isNotEmpty()) BodyText(stringResource(R.string.restore_conflict))
                (report.conflicts + report.failed).forEach { step -> CodeText(listOfNotNull(step.entry.cell.id, step.detail).joinToString("\n")) }
            }
        }
        is Overlay.Update -> SheetUi(
            overlay, stringResource(R.string.update_found, overlay.release.version), model::leave, cancel = cancel,
            confirm = Act(stringResource(R.string.update_install), !busy) { model.installUpdate(overlay.release) },
        ) {
            BodyText(stringResource(R.string.update_text))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        is Overlay.InstallApk -> {
            var downgrade by remember { mutableStateOf(false) }
            var asPlay by remember { mutableStateOf(false) }
            SheetUi(
                overlay, stringResource(R.string.install_title), model::close, icon = "x_apk", cancel = cancel,
                confirm = Act(stringResource(R.string.install_confirm)) { model.installApk(overlay.uri, downgrade, asPlay) },
            ) {
                Notice(stringResource(R.string.install_warning))
                CheckLine(stringResource(R.string.install_downgrade), null, downgrade) { downgrade = it }
                CheckLine(stringResource(R.string.install_as_play), null, asPlay) { asPlay = it }
            }
        }
        Overlay.UndoAll -> SheetUi(
            overlay, stringResource(R.string.undo_all_title_ask), model::leave, cancel = cancel, confirm = Act(stringResource(R.string.undo_all_action), !busy, model::undoAll),
        ) { BodyText(stringResource(R.string.undo_all_confirm)) }
        Overlay.Language -> SheetUi(overlay, stringResource(R.string.settings_language), model::close, icon = "tool_language", cancel = cancel) {
            val activity = LocalActivity.current
            val context = LocalContext.current
            val current = AppLanguage.current(context)
            Options(
                null,
                AppLanguage.entries.map { one ->
                    Option(one.title(), one == current) {
                        model.close()
                        if (AppLanguage.set(context, one)) activity?.recreate()
                    }
                },
                true,
            )
        }
        Overlay.Troubled -> SheetUi(overlay, stringResource(R.string.feedback_features), model::close, confirm = Act(stringResource(R.string.action_done), run = model::close)) { TroubledBody(model) }
        is Overlay.MailApps -> SheetUi(overlay, stringResource(R.string.mail_pick), model::close, cancel = cancel) {
            val context = LocalContext.current
            Notice(stringResource(R.string.mail_attach_first))
            CodeText(model.reportName())
            overlay.apps.forEach { app -> LookButton(app.label, { model.mailWith(context, app) }, Modifier.fillMaxWidth(), height = 50.dp) }
        }
        is Overlay.Message -> message(model, overlay, overlay.titleRes, Tone.OFF) { overlay.text?.let { CodeText(it) } }
    }
}

@Composable
private fun message(model: MainViewModel, key: Any, title: Int, tone: Tone, body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    SheetUi(key, stringResource(title), model::close, tone = tone, confirm = Act(stringResource(R.string.action_close), run = model::close), body = body)

@Composable
private fun detailSheet(model: MainViewModel, feature: Feature, busy: Boolean, changing: Boolean): SheetUi {
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val choices by model.choices.state.collectAsStateWithLifecycle()
    val mode by model.mode.collectAsStateWithLifecycle()
    val plan by model.plan.collectAsStateWithLifecycle()
    val state = states.getValue(feature.id)
    val apply = applier(model)
    val ready = plan
    val context = LocalContext.current
    val app = state.appNeeded
    return SheetUi(
        // The number of apps is on the button below.
        feature.id, stringResource(feature.titleRes), model::leave, statusOf(feature, state, 0, mode, busy), placeOf(feature, state, mode).tone, feature.id,
        cancel = Act(stringResource(if (canApply(state) && !changing) R.string.action_cancel else R.string.action_close), run = model::leave),
        confirm = when {
            app != null -> Act(stringResource(R.string.action_get_app)) { context.openPlayStore(app) }
            canApply(state) -> Act(stringResource(if (state.applied) R.string.action_apply_again else R.string.action_apply), !busy && ready?.hasWork == true) { ready?.let(apply) }
            state.applied -> Act(stringResource(R.string.action_undo), !busy) { model.undo(feature.id) }
            state.locked -> Act(stringResource(R.string.action_steps)) { model.showSteps(state.strategy!!.missing) }
            state.needsSelection && state.strategy != null -> Act(stringResource(R.string.action_pick), !busy) { model.show(Overlay.Picker(feature)) }
            else -> null
        },
    ) {
        FeatureDetails(model, feature, state, inline = false)
        ready?.let { PlanBody(it, feature) }
    }
}

/** These are put back by themselves when the phone restarts in between, and the user should hear about it. */
private fun Plan.mayNotify(feature: Feature, mode: WorkingMode) =
    feature.temporary || steps.any { !it.alreadyOk && (it.change.cell as? WatchAppCell)?.list in setOf(WatchList.DEVELOPER, WatchList.ACCESSIBILITY) } ||
        // Without root these stand still after a restart until Shizuku runs, which is worth a reminder.
        mode == WorkingMode.BASIC && steps.any { !it.alreadyOk && (it.change.cell is WatchAppCell || it.change.cell is AppFlagCell) }

@Composable
private fun applier(model: MainViewModel): (Plan) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<Plan?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        waiting?.let(model::apply)
        waiting = null
    }
    return { plan ->
        val missing = Build.VERSION.SDK_INT >= 33 && plan.mayNotify(model.runtime.feature(plan.featureId), model.mode.value) &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (missing) {
            waiting = plan
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            model.apply(plan)
        }
    }
}

@Composable
private fun FailedSteps(report: ApplyReport) {
    if (report.failed.any { it.detail == BackgroundWatch.NOT_STARTED }) BodyText(stringResource(R.string.applied_no_background))
    report.failed.forEach { step -> CodeText(listOfNotNull(step.change.cell.id, step.detail).joinToString("\n")) }
}

@Composable
private fun PlanBody(plan: Plan, feature: Feature) {
    val open = plan.steps.filterNot { it.alreadyOk }
    if (!plan.hasWork) BodyText(stringResource(R.string.preview_all_done))
    if (open.isNotEmpty()) {
        BodyText(stringResource(R.string.preview_text))
        Steps(open.map { stepText(it) })
    }
    if (plan.restores.isNotEmpty()) {
        BodyText(stringResource(R.string.preview_restores))
        Steps(plan.restores.map { it.id to true })
    }
    if (plan.strategy.needsReboot) Notice(stringResource(R.string.preview_reboot), serious = false)
    if (plan.mayNotify(feature, WorkingMode.FULL)) Notice(stringResource(R.string.preview_restart), serious = false)
}

private val Plan.hasWork get() = steps.any { !it.alreadyOk } || restores.isNotEmpty()

/** What a step does, and whether that is a command. */
@Composable
private fun stepText(step: PlannedStep): Pair<String, Boolean> = when (val cell = step.change.cell) {
    is ModuleComponentCell -> stringResource(
        when (cell.component) {
            ModuleLayout.CN_MARKER -> R.string.step_marker
            ModuleLayout.GOOGLE_CONFIG -> R.string.step_google_config
            else -> R.string.step_shizuku
        },
    ) to false
    is HookFlagCell -> stringResource(R.string.step_hook) to false
    is AppFlagCell -> stringResource(R.string.step_app) to false
    is PasskeyHelperCell -> stringResource(R.string.step_passkey_helper) to false
    is HookAppCell -> cell.pkg to true
    is WatchAppCell -> when (cell.list) {
        WatchList.ASSISTANT -> stringResource(R.string.step_replace, cell.pkg) to false
        WatchList.ASSISTANT_TARGET, WatchList.POWER_TARGET ->
            stringResource(R.string.step_open, if (cell.pkg == WatchList.CIRCLE_TO_SEARCH) stringResource(R.string.search_title) else cell.pkg) to false
        WatchList.DEVELOPER, WatchList.ACCESSIBILITY -> stringResource(R.string.step_watch, cell.pkg) to false
        WatchList.WAKE -> stringResource(R.string.step_wake, cell.pkg) to false
    }
    is SettingListItemCell -> stringResource(R.string.step_no_freeze, cell.item) to false
    else -> step.command.orEmpty() to true
}

/** What a feature does and how it is set. In place it also has the buttons that a sheet keeps at its foot. */
@Composable
internal fun FeatureDetails(model: MainViewModel, feature: Feature, state: FeatureState, inline: Boolean) {
    val choices by model.choices.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val way = state.strategy
    val available = way != null && way.support.canApply && way.missing.isEmpty()
    if (inline) {
        val mode by model.mode.collectAsStateWithLifecycle()
        StatusBand(statusOf(feature, state, 0, mode, busy), placeOf(feature, state, mode).tone)
    }
    BodyText(stringResource(feature.descriptionRes))
    state.health.detailRes?.let { Notice(stringResource(it), serious = state.health.state == HealthState.WARNING || state.health.state == HealthState.CRITICAL) }
    val getApp = state.health.getApp
    // The button says it better than the name of a package.
    if (getApp == null) state.health.detail?.let { CodeText(it) }
    // A sheet has it at its foot when nothing else can be done.
    else if (inline || state.appNeeded == null) Actions { LookButton(stringResource(R.string.action_get_app), { context.openPlayStore(getApp) }) }
    if (!state.applied || canApply(state)) listOfNotNull(feature.warningRes, way?.warningRes).forEach { Notice(stringResource(it)) }
    if (available && state.alternatives.size > 1) {
        Options(stringResource(R.string.option_way), state.alternatives.map { a -> Option(stringResource(a.titleRes), a.id == way.id) { model.chooseWay(feature, a.id) } }, !busy)
    }
    if (available) feature.options.forEach { spec ->
        val stored = choices.options["${feature.id}/${spec.key}"]
        val selected = spec.choices.firstOrNull { it.value == stored } ?: spec.choices.first()
        Options(
            stringResource(spec.titleRes),
            spec.choices.map { c -> Option(c.labelRes?.let { stringResource(it) } ?: c.label ?: c.value, c == selected) { model.setOption(feature, spec.key, c.value) } }, !busy,
        )
    }
    if (way != null && way.support.canApply) {
        Facts(
            listOfNotNull(
                // Already shown above when there is a choice.
                Fact(stringResource(R.string.option_way), stringResource(way.titleRes)).takeIf { !available || state.alternatives.size < 2 },
                Fact(stringResource(R.string.fact_risk), riskLabel(way.risk), if (way.risk == Risk.LOW) Tone.OFF else Tone.WARN),
                Fact(stringResource(R.string.fact_support), supportLabel(way.support), if (way.support == SupportLevel.POSSIBLE) Tone.WARN else Tone.OFF),
            ),
        )
        if (way.support == SupportLevel.POSSIBLE && canApply(state)) BodyText(stringResource(R.string.preview_untested))
    }
    val picked = remember(choices, state) { if (feature.picksApps) model.picked(feature) else 0 }
    val choose = feature.picksApps && available && (inline || !state.needsSelection)
    // An item that lost its setting can be put back in place or given up.
    val undo = state.applied && (inline || canApply(state) || state.appNeeded != null)
    val look = inline && canApply(state)
    val steps = inline && state.locked && Capability.APP !in way!!.missing
    if (choose || undo || look || steps) Actions {
        if (choose) {
            LookButton(
                if (picked == 0) stringResource(R.string.action_pick) else pluralStringResource(R.plurals.apps_picked, picked, picked),
                { model.show(Overlay.Picker(feature)) }, enabled = !busy,
            )
        }
        if (look) LookButton(stringResource(R.string.action_review), { model.detail(feature) }, kind = ButtonKind.MAIN, enabled = !busy)
        if (undo) LookButton(stringResource(R.string.action_undo), { model.undo(feature.id) }, enabled = !busy)
        if (steps) LookButton(stringResource(R.string.action_steps), { model.showSteps(way!!.missing) })
    }
}

@Composable
private fun AppliedBody(model: MainViewModel, o: Overlay.Applied) {
    val report = o.report
    if (report.isSuccess && o.plan.strategy.needsReboot) BodyText(stringResource(R.string.applied_reboot))
    if (report.steps.any { it.outcome == StepOutcome.UNVERIFIED }) BodyText(stringResource(R.string.applied_unverified))
    FailedSteps(report)
    if (report.failed.isNotEmpty()) {
        brandHint(model)?.let { Notice(it) }
    }
}
