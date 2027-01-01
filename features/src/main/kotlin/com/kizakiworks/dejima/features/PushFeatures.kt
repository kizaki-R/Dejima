// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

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
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.privilege.AppFlags

internal const val PUSH_APPS = "push_apps"

internal fun pushFeatures(): List<Feature> = listOf(
    Definition(
        "push_night", PUSH, R.string.push_night_title, R.string.push_night_text, partOfCheckup = true,
        warningRes = R.string.push_night_warning,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL), support = ::nightSupport) { nightSwitches(it) },
            Way(
                "permission", R.string.way_permission, setOf(Capability.SECURE_SETTINGS),
                // One of the two on MagicOS is a system setting, which that permission does not cover.
                support = { if (it.device.romId == "magicos") SupportLevel.UNSUPPORTED else nightSupport(it) },
            ) { nightSwitches(it) },
        ),
    ),
    Definition(
        "push_connection", PUSH, R.string.push_connection_title, R.string.push_connection_text,
        selectionKey = PUSH_APPS, warningRes = R.string.push_connection_warning,
        strategies = listOf(
            Way("list", R.string.way_hyperos_list, setOf(Capability.SHELL), support = { if (it.seenOnHyperOs4()) SupportLevel.VERIFIED else it.brandSupport("hyperos") }) { ctx ->
                (standsIn(ctx) + unfrozen(listOf(Google.GMS, Google.GSF) + ctx.selection(PUSH_APPS))).distinct()
            },
            Way(
                "hook", R.string.way_hook, setOf(Capability.SHELL, Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = { if (it.seenOnHyperOs4()) SupportLevel.VERIFIED else it.brandSupport("hyperos", "coloros", "magicos") },
            ) { ctx ->
                // The hook only keeps the list complete. Dejima has to write the entries itself to be able to take them out
                // again, which happens in reverse order: first the hook has to stop.
                val entries = if (ctx.device.romId == "hyperos") unfrozen(listOf(Google.GMS, Google.GSF) + ctx.selection(PUSH_APPS)) else emptyList()
                entries + hookApps(ctx) + Change(HookFlagCell(HookFlags.PUSH_UNFREEZE), "1")
            },
        ),
    ),
    Definition(
        "push_apps_background", PUSH, R.string.push_apps_title, R.string.push_apps_text,
        picksApps = true, selectionKey = PUSH_APPS,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL)) { ctx ->
                ctx.selection(PUSH_APPS).sorted().flatMap { pkg -> background(pkg) + autostart(ctx, pkg) } +
                    keepUnfrozen(ctx, ctx.selection(PUSH_APPS))
            },
        ),
    ),
    Definition(
        "push_wake", PUSH, R.string.push_wake_title, R.string.push_wake_text, picksApps = true, selectionKey = PUSH_APPS,
        strategies = listOf(
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = ::triedOnAll,
            ) { ctx -> hookApps(ctx) + Change(HookFlagCell(HookFlags.PUSH_WAKE), "1") },
            Way(
                // The hook comes first, because it also gets past the brand's own list of apps that may start.
                "watch", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM, support = ::wakeSupport, warningRes = R.string.push_wake_watch,
            ) { ctx ->
                val apps = ctx.selection(PUSH_APPS).sorted()
                standsIn(ctx) + apps.flatMap { autostart(ctx, it) } + apps.map { Change(WatchAppCell(WatchList.WAKE, it), "1") }
            },
        ),
    ),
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
        "push_check", PUSH, R.string.push_check_title, R.string.push_check_text, warningRes = R.string.push_check_warning,
        strategies = listOf(
            Way(
                "watch", R.string.way_watch, setOf(Capability.SHELL),
                support = { if (it.isInstalled(Google.GMS)) it.brandSupport("coloros", "hyperos", "magicos", "originos") else SupportLevel.UNSUPPORTED },
            ) { ctx -> standsIn(ctx) + Change(AppFlagCell(AppFlags.CONNECTION_CHECK), "1") },
        ),
    ),
)

/**
 * Mainland systems guess when the user sleeps and then turn Wi-Fi off, for up to seven hours. These are the brands' own
 * switches for that. On ColorOS 16, HyperOS 4 and MagicOS 11 the settings pages write exactly these values, and what
 * turns Wi-Fi off follows them at once.
 */
private fun nightSwitches(ctx: FeatureContext): List<Change> = when (ctx.device.romId) {
    // "Sleep standby optimisation". Not set counts as on.
    "coloros" -> listOf(Change(secure("deepsleep_switch_state"), "0"))
    // "Overnight battery saver". Not set counts as on.
    "hyperos" -> listOf(Change(secure("sec_pc_config_scenario_policies_open"), "0"))
    // "Stay connected while asleep"
    "magicos" -> listOf(Change(system("power_saving_on"), "0"), Change(global("wifi_sleep_policy"), "2"))
    // Android's own rule. Never offered, because other systems do not turn Wi-Fi off.
    else -> listOf(Change(global("wifi_sleep_policy"), "2"))
}

private fun nightSupport(ctx: FeatureContext) =
    if (ctx.seenOnMagicOs11() || ctx.seenOnHyperOs4() || ctx.seenOnColorOs16()) SupportLevel.VERIFIED
    else ctx.brandSupport("coloros", "hyperos", "magicos")

private fun wakeSupport(ctx: FeatureContext) = when {
    !ctx.isInstalled(Google.GMS) -> SupportLevel.UNSUPPORTED
    ctx.seenOnMagicOs11() || ctx.seenOnHyperOs4() || ctx.seenOnColorOs16() -> SupportLevel.VERIFIED
    else -> SupportLevel.STANDARD
}

private fun googleInstalled(ctx: FeatureContext) =
    if (ctx.isInstalled(Google.GMS)) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED

private fun allowBackground(pkg: String) = listOf(
    Change(AppOpCell(pkg, "RUN_ANY_IN_BACKGROUND"), "allow"),
    Change(AppOpCell(pkg, "RUN_IN_BACKGROUND"), "allow"),
)

private fun background(pkg: String) =
    listOf(Change(DozeWhitelistCell(pkg), "1")) + allowBackground(pkg) + Change(StandbyBucketCell(pkg), "active")

/**
 * HyperOS freezes apps a few seconds after their last use, whatever Android itself allows them. Seen on HyperOS 4:
 * neither the battery exemption nor autostart keeps it from that, only its own list of apps without restrictions.
 */
internal fun keepUnfrozen(ctx: FeatureContext, apps: Collection<String>): List<Change> =
    if (ctx.device.romId != "hyperos" || apps.isEmpty()) emptyList() else unfrozen(apps)

private fun unfrozen(apps: Collection<String>): List<Change> =
    apps.sorted().map { Change(SettingListItemCell(system(ListSetting.HYPEROS_NO_FREEZE), it), "1") } + Change(AppFlagCell(AppFlags.LIST_GUARD), "1")

/** Xiaomi's autostart switch is an app op that only has a number. Skipped where the system does not know it. */
private suspend fun autostart(ctx: FeatureContext, pkg: String) = hyperOsSwitch(ctx, pkg, "10008")

/** Without it HyperOS lets an assistant answer, but keeps its panel from opening while another app is in use. */
internal suspend fun showsPanel(ctx: FeatureContext, pkg: String): List<Change> =
    if (pkg in WatchList.PANEL_ASSISTANTS) hyperOsSwitch(ctx, pkg, "10021") else emptyList()

private suspend fun hyperOsSwitch(ctx: FeatureContext, pkg: String, op: String): List<Change> {
    if (ctx.device.romId != "hyperos") return emptyList()
    val cell = AppOpCell(pkg, op)
    return if (ctx.read(cell) is CellRead.Known) listOf(Change(cell, "allow")) else emptyList()
}

/**
 * Without autostart HyperOS starts Dejima neither after a restart nor when Shizuku calls it, so everything that runs in
 * the background would wait until someone opens the app. Started, it is frozen after five seconds, even in the middle
 * of a job, and then never hears that Shizuku is there.
 */
internal suspend fun comesBack(ctx: FeatureContext): List<Change> =
    autostart(ctx, HookContract.APPLICATION_ID) + keepUnfrozen(ctx, listOf(HookContract.APPLICATION_ID))

/**
 * For what Dejima goes on doing by itself while Shizuku is stopped. HyperOS 4 puts off the alarms of ordinary apps by
 * three days once the screen is off, except for those that Android marked as exempt. That mark is given when the alarm
 * is set, so the exemption has to come before anything that sets one.
 */
private suspend fun standsIn(ctx: FeatureContext): List<Change> =
    (if (ctx.device.romId == "hyperos") listOf(Change(DozeWhitelistCell(HookContract.APPLICATION_ID), "1")) else emptyList()) + comesBack(ctx)

private fun hookApps(ctx: FeatureContext) = ctx.selection(PUSH_APPS).sorted().map { Change(HookAppCell(HookList.PUSH, it), "1") }
