// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.EnvironmentStatus
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.OptionChoice
import com.kizakiworks.dejima.api.OptionSpec
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.privilege.FeatureState
import com.kizakiworks.dejima.ui.R as LookR

internal val FeatureCategory.titleRes
    get() = when (this) {
        FeatureCategory.PUSH -> R.string.tab_push
        FeatureCategory.GOOGLE -> R.string.tab_google
        FeatureCategory.SYSTEM -> R.string.tab_system
        FeatureCategory.TOOLBOX -> R.string.tab_tools
    }

/** What is missing, in a few words. */
@Composable
internal fun lockText(missing: Set<Capability>, mode: WorkingMode): String = when {
    mode == WorkingMode.NONE -> stringResource(R.string.lock_second_user)
    needsFull(missing, mode) -> stringResource(R.string.lock_full)
    else -> missing.map { missingLabel(if (it == Capability.SHELL && mode == WorkingMode.FULL) Capability.ROOT else it) }.distinct().joinToString(stringResource(R.string.list_separator))
}

@Composable
internal fun statusOf(feature: Feature, state: FeatureState, picked: Int, mode: WorkingMode, busy: Boolean, chosen: List<String> = emptyList()): String {
    if (state.pending) return stringResource(if (busy) R.string.checkup_running else R.string.health_unknown_short)
    val place = placeOf(feature, state, mode)
    val health = healthLabel(state.health.state)
    val parts = buildList {
        when (place) {
            Place.ATTENTION -> {
                add(stringResource(R.string.state_app_missing).takeIf { state.appNeeded != null } ?: if (state.leftOver) stringResource(R.string.state_left_over) else health)
                if (!state.leftOver) state.health.progress?.let { (done, all) -> add(stringResource(R.string.state_progress, done, all)) }
                if (state.locked) add(lockText(state.strategy!!.missing, mode))
            }
            Place.APPLIED -> add(
                when {
                    state.rebootPending -> stringResource(R.string.state_reboot)
                    state.health.state == HealthState.UNKNOWN -> stringResource(R.string.state_applied_unread)
                    else -> stringResource(R.string.state_applied)
                },
            )
            Place.GOOD, Place.UNSUPPORTED -> add(health)
            Place.LOCKED -> add(lockText(state.strategy!!.missing, mode))
            Place.OFF -> add(
                stringResource(
                    when {
                        state.appNeeded != null -> R.string.state_app_missing
                        state.needsSelection -> R.string.state_pick_first
                        state.health.blocks -> R.string.state_blocked
                        else -> R.string.state_inactive
                    },
                ),
            )
        }
        if (place == Place.APPLIED) addAll(chosen)
        if (feature.temporary && place != Place.UNSUPPORTED) add(stringResource(R.string.state_temporary))
        if (picked > 0 && place != Place.UNSUPPORTED) add(pluralStringResource(R.plurals.apps_picked, picked, picked))
    }
    return parts.joinToString(" · ")
}

/** What the user picked, else the default. */
internal fun OptionSpec.chosen(stored: String?): OptionChoice = choices.firstOrNull { it.value == stored } ?: choices.first()

@Composable
internal fun OptionChoice.title(): String = labelRes?.let { stringResource(it) } ?: label ?: value

/** The line of one feature, for all looks. */
@Composable
internal fun entryOf(model: MainViewModel, feature: Feature, state: FeatureState, code: String): Entry {
    val choices by model.choices.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val mode by model.mode.collectAsStateWithLifecycle()
    val picked = remember(choices, state) { if (feature.picksApps) model.picked(feature) else 0 }
    val place = placeOf(feature, state, mode)
    val pick = state.needsSelection && !state.locked && place == Place.OFF
    val open = { model.detail(feature) }
    val forward = { if (pick) model.show(Overlay.Picker(feature)) else open() }
    val steps = { model.showSteps(state.strategy?.missing.orEmpty()) }
    val context = LocalContext.current
    val app = state.appNeeded
    val switchable = app == null && !state.locked && !state.pending && place in setOf(Place.ATTENTION, Place.APPLIED, Place.OFF)
    return Entry(
        key = feature.id, title = stringResource(feature.titleRes),
        status = statusOf(feature, state, picked, mode, busy, feature.options.map { it.chosen(choices.options["${feature.id}/${it.key}"]).title() }),
        tone = place.tone, icon = feature.id, area = feature.category, code = code, locked = state.locked && (place == Place.LOCKED || place == Place.ATTENTION),
        flip = if (!switchable) null else Flip(place == Place.APPLIED, !busy) { if (place == Place.APPLIED) model.undo(feature.id) else forward() },
        act = when {
            state.pending || place == Place.GOOD || place == Place.UNSUPPORTED -> null
            app != null -> Act(stringResource(R.string.action_get_app)) { context.openPlayStore(app) }
            place == Place.APPLIED -> Act(stringResource(R.string.action_undo), !busy) { model.undo(feature.id) }
            state.locked -> Act(stringResource(R.string.action_steps), run = steps)
            else -> Act(stringResource(if (pick) R.string.action_pick else R.string.action_review), !busy) { forward() }
        },
        open = open,
        details = { FeatureDetails(model, feature, state, inline = true) },
    )
}

/** Every feature with its line and place, in the order of the catalogue. */
internal class Item(val feature: Feature, val state: FeatureState, val place: Place, val entry: Entry)

@Composable
internal fun rowsOf(model: MainViewModel, features: List<Feature>): List<Item> {
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val mode by model.mode.collectAsStateWithLifecycle()
    return features.map { f ->
        val state = states.getValue(f.id)
        Item(f, state, placeOf(f, state, mode), entryOf(model, f, state, codeOf(model.runtime.features, f)))
    }
}

/** P1, G3 and so on. The number stays with the feature as long as the catalogue does not change. */
private fun codeOf(all: List<Feature>, feature: Feature): String =
    "${feature.category.name.first()}${all.filter { it.category == feature.category }.indexOf(feature) + 1}"

@Composable
internal fun shizukuText(state: ShizukuState) = stringResource(
    when (state) {
        ShizukuState.NOT_INSTALLED -> R.string.shizuku_missing
        ShizukuState.NOT_RUNNING -> R.string.shizuku_stopped
        ShizukuState.NOT_GRANTED -> R.string.shizuku_not_granted
        ShizukuState.READY -> R.string.access_ready
    },
)

@Composable
internal fun modeUi(model: MainViewModel): ModeUi {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val full = env.mode == WorkingMode.FULL
    val gap = missingFrom(env)
    val features = model.runtime.features.filter { states.getValue(it.id).health.state != HealthState.UNSUPPORTED }
    return ModeUi(
        name = stringResource(if (full) LookR.string.mode_full else LookR.string.mode_basic),
        status = when {
            gap == null -> stringResource(R.string.access_ready)
            busy && states.values.all { it.pending } -> stringResource(R.string.checkup_running)
            env.mode == WorkingMode.NONE -> stringResource(R.string.lock_second_user)
            else -> missingLabel(gap)
        },
        ready = gap == null, full = full,
        path = listOf(env.rootGranted, env.bootModuleActive, Capability.HOOK_SYSTEM in env.capabilities, gap == null && full),
        usable = if (states.values.all { it.pending }) null else features.count { !states.getValue(it.id).let { s -> s.locked || s.pending } }, total = features.size,
        change = { if (gap == null) model.changeMode() else model.showSteps() }, changeLabel = stringResource(R.string.access_change),
    )
}

/** The first thing that keeps the chosen mode from being complete. */
internal fun missingFrom(env: EnvironmentStatus): Capability? = when {
    env.mode != WorkingMode.FULL -> Capability.SHELL.takeIf { it !in env.capabilities }
    else -> listOf(Capability.ROOT, Capability.HOOK_SYSTEM, Capability.BOOT_MODULE).firstOrNull { it !in env.capabilities }
}
