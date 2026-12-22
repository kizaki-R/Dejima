package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory.PUSH
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.HookList
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.StandbyBucketCell
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.privilege.AppFlags

internal const val PUSH_APPS = "push_apps"

internal fun pushFeatures(): List<Feature> = listOf(
    Definition(
        "push_google", PUSH, R.string.push_google_title, R.string.push_google_text, partOfCheckup = true,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL), support = ::googleInstalled) { ctx ->
                // Play services holds the connection. The framework needs no battery exemption and has none on other phones.
                // An exempt app is always in the best standby bucket, so there is nothing to set for that.
                listOf(Change(DozeWhitelistCell(Google.GMS), "1")) +
                    listOf(Google.GMS, Google.GSF).filter(ctx::isInstalled).flatMap(::allowBackground)
            },
        ),
    ),
    Definition(
        "push_apps_background", PUSH, R.string.push_apps_title, R.string.push_apps_text,
        picksApps = true, selectionKey = PUSH_APPS,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL)) { ctx ->
                ctx.selection(PUSH_APPS).sorted().flatMap { pkg -> background(pkg) + autostart(ctx, pkg) }
            },
        ),
    ),
    Definition(
        "push_connection", PUSH, R.string.push_connection_title, R.string.push_connection_text,
        selectionKey = PUSH_APPS, warningRes = R.string.push_connection_warning,
        strategies = listOf(
            Way("list", R.string.way_hyperos_list, setOf(Capability.SHELL), support = { it.brandSupport("hyperos") }) { ctx ->
                val list = system(ListSetting.HYPEROS_NO_FREEZE)
                (listOf(Google.GMS, Google.GSF) + ctx.selection(PUSH_APPS).sorted())
                    .map { Change(SettingListItemCell(list, it), "1") } + Change(AppFlagCell(AppFlags.LIST_GUARD), "1")
            },
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = { it.brandSupport("hyperos", "coloros", "magicos") },
            ) { ctx -> hookApps(ctx) + Change(HookFlagCell(HookFlags.PUSH_UNFREEZE), "1") },
        ),
    ),
    Definition(
        "push_wake", PUSH, R.string.push_wake_title, R.string.push_wake_text, picksApps = true, selectionKey = PUSH_APPS,
        strategies = listOf(
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM, support = { SupportLevel.POSSIBLE },
            ) { ctx -> hookApps(ctx) + Change(HookFlagCell(HookFlags.PUSH_WAKE), "1") },
        ),
    ),
)

private fun googleInstalled(ctx: FeatureContext) =
    if (ctx.isInstalled(Google.GMS)) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED

private fun allowBackground(pkg: String) = listOf(
    Change(AppOpCell(pkg, "RUN_ANY_IN_BACKGROUND"), "allow"),
    Change(AppOpCell(pkg, "RUN_IN_BACKGROUND"), "allow"),
)

private fun background(pkg: String) =
    listOf(Change(DozeWhitelistCell(pkg), "1")) + allowBackground(pkg) + Change(StandbyBucketCell(pkg), "active")

/** Xiaomi's autostart switch is an app op that only has a number. Skipped where the system does not know it. */
private suspend fun autostart(ctx: FeatureContext, pkg: String): List<Change> {
    if (ctx.device.romId != "hyperos") return emptyList()
    val cell = AppOpCell(pkg, "10008")
    return if (ctx.read(cell) is CellRead.Known) listOf(Change(cell, "allow")) else emptyList()
}

private fun hookApps(ctx: FeatureContext) = ctx.selection(PUSH_APPS).sorted().map { Change(HookAppCell(HookList.PUSH, it), "1") }
