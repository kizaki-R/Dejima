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
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.rootmodule.ModuleLayout

internal fun systemFeatures(): List<Feature> = listOf(
    Definition(
        "system_shizuku", SYSTEM, R.string.system_shizuku_title, R.string.system_shizuku_text, warningRes = R.string.system_shizuku_warning,
        diagnose = { ctx ->
            if (ctx.isInstalled(ShizukuConnection.MANAGER_PACKAGE)) null
            else Health(HealthState.UNSUPPORTED, detailRes = R.string.system_shizuku_missing)
        },
        strategies = listOf(
            Way(
                "module", R.string.way_module, setOf(Capability.ROOT, Capability.BOOT_MODULE), Risk.HIGH, needsReboot = true,
                support = {
                    if (it.isInstalled(ShizukuConnection.MANAGER_PACKAGE)) triedOnBoth(it) else SupportLevel.UNSUPPORTED
                },
            ) { listOf(Change(ModuleComponentCell(ModuleLayout.START_SHIZUKU), "1")) },
        ),
    ),
    hiding(
        "system_hide_developer", R.string.system_developer_title, R.string.system_developer_text, null, Risk.MEDIUM,
        HookList.STEALTH, WatchList.DEVELOPER, R.string.system_developer_watch, ::triedOnBoth,
    ),
    hiding(
        "system_hide_accessibility", R.string.system_accessibility_title, R.string.system_accessibility_text,
        R.string.system_accessibility_warning, Risk.HIGH,
        HookList.STEALTH_ACCESSIBILITY, WatchList.ACCESSIBILITY, R.string.system_accessibility_watch,
        { if (it.seenOnHyperOs4()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE },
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
)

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
            support = { if (it.seenOnColorOs16()) SupportLevel.VERIFIED else triedOnBoth(it) },
        ) { ctx ->
            ctx.selection(id).sorted().map { Change(WatchAppCell(watch, it), "1") } + comesBack(ctx)
        },
    ),
)
