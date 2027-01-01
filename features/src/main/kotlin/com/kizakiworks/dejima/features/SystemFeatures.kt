// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory.SYSTEM
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.HookList
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PackageSuspendCell
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SixGhz
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.rootmodule.ModuleLayout

internal fun systemFeatures(): List<Feature> = listOf(
    hiding(
        "system_hide_developer", R.string.system_developer_title, R.string.system_developer_text, null, Risk.MEDIUM,
        HookList.STEALTH, WatchList.DEVELOPER, R.string.system_developer_watch,
        ::triedOnAll,
    ),
    hiding(
        "system_hide_accessibility", R.string.system_accessibility_title, R.string.system_accessibility_text,
        R.string.system_accessibility_warning, Risk.HIGH,
        HookList.STEALTH_ACCESSIBILITY, WatchList.ACCESSIBILITY, R.string.system_accessibility_watch,
        { if (it.seenOnHyperOs4() || it.seenOnColorOs16()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE },
    ),
    Definition(
        "system_debloat", SYSTEM, R.string.system_debloat_title, R.string.system_debloat_text,
        picksApps = true, appFilter = AppFilter.SYSTEM, warningRes = R.string.system_debloat_warning,
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL), Risk.MEDIUM,
                support = { if (it.seenOnHyperOs4()) SupportLevel.UNSUPPORTED else SupportLevel.STANDARD }, changes = ::disabled,
            ),
            // HyperOS 4 refuses this to Shizuku for every app that belongs to the system, whatever the developer options say.
            Way(
                "root", R.string.way_shell, setOf(Capability.ROOT), Risk.MEDIUM,
                support = { if (it.seenOnHyperOs4()) SupportLevel.VERIFIED else SupportLevel.UNSUPPORTED }, changes = ::disabled,
            ),
            Way(
                "freeze", R.string.way_freeze, setOf(Capability.SHELL), Risk.MEDIUM, warningRes = R.string.system_debloat_freeze,
                support = { if (it.seenOnHyperOs4()) SupportLevel.VERIFIED else SupportLevel.UNSUPPORTED },
            ) { ctx ->
                ctx.selection("system_debloat").filter(ctx::mayDisable).sorted().flatMap { pkg ->
                    BACKGROUND_OPS.map { Change(AppOpCell(pkg, it), "ignore") } + Change(PackageSuspendCell(pkg), "1")
                }
            },
        ),
    ),
    Definition(
        "system_shizuku", SYSTEM, R.string.system_shizuku_title, R.string.system_shizuku_text, warningRes = R.string.system_shizuku_warning,
        diagnose = { it.missing(ShizukuConnection.MANAGER_PACKAGE, R.string.system_shizuku_missing) },
        strategies = listOf(
            Way(
                "module", R.string.way_module, setOf(Capability.ROOT, Capability.BOOT_MODULE), Risk.HIGH, needsReboot = true,
                support = {
                    if (it.isInstalled(ShizukuConnection.MANAGER_PACKAGE)) triedOnAll(it) else SupportLevel.UNSUPPORTED
                },
            ) { listOf(Change(ModuleComponentCell(ModuleLayout.START_SHIZUKU), "1")) },
        ),
    ),
    Definition(
        SIX_GHZ, SYSTEM, R.string.system_six_title, R.string.system_six_text, warningRes = R.string.system_six_warning,
        // The switch alone says nothing, because a system update can keep the module from using its copy.
        diagnose = { ctx ->
            val closed = ctx.env.sixGhz == SixGhz.CONFIG || ctx.env.sixGhz == SixGhz.DRIVER
            if (closed && ctx.env.bootModuleOld) Health(HealthState.WARNING, detailRes = R.string.system_six_module, blocks = true)
            else when (ctx.env.sixGhz) {
                SixGhz.NONE -> Health(HealthState.UNSUPPORTED)
                SixGhz.OPEN -> if (ctx.undoneSinceStart(SIX_GHZ)) Health(HealthState.WARNING) else Health(HealthState.HEALTHY, detailRes = R.string.system_six_open)
                SixGhz.CONFIG -> Health(HealthState.WARNING, detailRes = R.string.system_six_config)
                SixGhz.DRIVER -> Health(HealthState.WARNING, detailRes = R.string.system_six_driver)
                SixGhz.NEEDS_ROOT -> Health(HealthState.UNKNOWN, detailRes = R.string.system_six_unseen)
            }
        },
        strategies = listOf(
            Way(
                "module", R.string.way_module, setOf(Capability.ROOT, Capability.BOOT_MODULE), Risk.HIGH, needsReboot = true,
                support = { ctx ->
                    when (ctx.env.sixGhz) {
                        SixGhz.NONE -> SupportLevel.UNSUPPORTED
                        SixGhz.OPEN -> if (ctx.undoneSinceStart(SIX_GHZ)) SupportLevel.POSSIBLE else SupportLevel.NOT_NEEDED
                        SixGhz.DRIVER -> SupportLevel.VERIFIED
                        SixGhz.CONFIG, SixGhz.NEEDS_ROOT -> SupportLevel.POSSIBLE
                    }
                },
            ) { listOf(Change(ModuleComponentCell(ModuleLayout.SIX_GHZ), "1")) },
        ),
    ),
)

private const val SIX_GHZ = "system_six_ghz"

private val BACKGROUND_OPS = listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND", "WAKE_LOCK")

private fun disabled(ctx: FeatureContext) =
    ctx.selection("system_debloat").filter(ctx::mayDisable).sorted().map { Change(PackageStateCell(it), "disabled") }

private fun hiding(
    id: String, title: Int, text: Int, warning: Int?, risk: Risk, list: HookList, watch: WatchList, watchWarning: Int,
    hookSupport: (FeatureContext) -> SupportLevel,
) = Definition(
    id, SYSTEM, title, text, picksApps = true, warningRes = warning,
    strategies = listOf(
        Way("hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), risk, support = hookSupport) { ctx: FeatureContext ->
            ctx.selection(id).sorted().map { Change(HookAppCell(list, it), "1") } + Change(HookFlagCell(HookFlags.HIDE_DEVELOPER), "1")
        },
        Way(
            "watch", R.string.way_watch, setOf(Capability.SHELL), risk, warningRes = watchWarning,
            support = ::triedOnAll,
        ) { ctx ->
            ctx.selection(id).sorted().map { Change(WatchAppCell(watch, it), "1") } + comesBack(ctx)
        },
    ),
)
