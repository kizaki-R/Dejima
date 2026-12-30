// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.AppLocaleCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.DefaultImeCell
import com.kizakiworks.dejima.api.DensityCell
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory.TOOLBOX
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.ImeEnabledCell
import com.kizakiworks.dejima.api.NotificationListenerCell
import com.kizakiworks.dejima.api.OptionChoice
import com.kizakiworks.dejima.api.OptionSpec
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.privilege.AppFlags

private fun choices(vararg values: String) = values.map { OptionChoice(it, it) }

private val DNS = OptionSpec(
    "host", R.string.option_server, choices("dns.google", "one.one.one.one", "dns.quad9.net", "dns.adguard-dns.com"),
)
private val NTP = OptionSpec("host", R.string.option_server, choices("time.google.com", "time.cloudflare.com", "pool.ntp.org"))
private val LANGUAGE = OptionSpec(
    "locale", R.string.option_language,
    listOf(
        OptionChoice("zh-Hant-TW", "繁體中文（台灣）"), OptionChoice("zh-Hant-HK", "繁體中文（香港）"), OptionChoice("en-US", "English (US)"),
        OptionChoice("ja-JP", "日本語"), OptionChoice("ko-KR", "한국어"), OptionChoice("zh-Hans-CN", "简体中文"),
    ),
)

/** Google Maps offers its timeline import only on screens that count as a tablet. */
private const val TABLET_DP = 640

internal fun toolboxFeatures(): List<Feature> = listOf(
    Definition(
        "tool_developer_notices", TOOLBOX, R.string.tool_notices_title, R.string.tool_notices_text,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL), support = {
                if (it.seenOnHyperOs4() || it.seenOnColorOs16()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE
            }) { ctx ->
                comesBack(ctx) + listOf(
                    // Undone the other way round, so the notices can be brought back while there is still access.
                    Change(NotificationListenerCell("${HookContract.APPLICATION_ID}/.notices.NoticeListener"), "1"),
                    Change(AppFlagCell(AppFlags.DEVELOPER_NOTICES), "1"),
                )
            },
        ),
    ),
    Definition(
        "tool_keyboard", TOOLBOX, R.string.tool_keyboard_title, R.string.tool_keyboard_text,
        diagnose = { it.missing(Google.KEYBOARD.substringBefore('/'), R.string.tool_keyboard_missing) },
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL),
                support = { if (it.hasService(Google.KEYBOARD)) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED },
            ) {
                // The short form is how Android prints this keyboard.
                listOf(Change(ImeEnabledCell(Google.KEYBOARD), "1"), Change(DefaultImeCell, Google.KEYBOARD))
            },
        ),
    ),
    Definition(
        "tool_keyboard_hide", TOOLBOX, R.string.tool_keyboard_hide_title, R.string.tool_keyboard_hide_text,
        picksApps = true, appFilter = AppFilter.KEYBOARD,
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL)) { ctx ->
                // Without a current keyboard nothing could be typed any more.
                val current = (ctx.read(DefaultImeCell) as? CellRead.Known)?.value
                ctx.selection("tool_keyboard_hide").sorted().flatMap(ctx::keyboards).filter { it != current }
                    .map { Change(ImeEnabledCell(it), null) }
            },
        ),
    ),
    Definition(
        "tool_language", TOOLBOX, R.string.tool_language_title, R.string.tool_language_text, picksApps = true, options = listOf(LANGUAGE),
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL),
                support = { if (it.device.sdk >= 33) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED },
            ) { ctx ->
                val locale = ctx.choice("tool_language", LANGUAGE)
                ctx.selection("tool_language").sorted().map { Change(AppLocaleCell(it), locale) }
            },
        ),
    ),
    Definition(
        "tool_dns", TOOLBOX, R.string.tool_dns_title, R.string.tool_dns_text, options = listOf(DNS),
        warningRes = R.string.tool_dns_warning,
        strategies = settingWays { ctx ->
            listOf(Change(global("private_dns_specifier"), ctx.choice("tool_dns", DNS)), Change(global("private_dns_mode"), "hostname"))
        },
    ),
    Definition(
        "tool_tablet_view", TOOLBOX, R.string.tool_tablet_title, R.string.tool_tablet_text,
        warningRes = R.string.tool_tablet_warning, temporary = true,
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL), Risk.MEDIUM,
                support = { if (it.device.shortEdgePx > 0) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED },
            ) { ctx -> listOf(Change(DensityCell, tabletDensity(ctx.device.shortEdgePx).toString())) },
        ),
    ),
    Definition(
        "tool_time", TOOLBOX, R.string.tool_time_title, R.string.tool_time_text, options = listOf(NTP),
        // Mainland HyperOS puts its own server back each time it sets the clock. That one can be reached from anywhere.
        diagnose = { if (it.seenOnHyperOs4()) Health(HealthState.NOT_NEEDED, detailRes = R.string.tool_time_fixed) else null },
        strategies = settingWays(support = { if (it.seenOnHyperOs4()) SupportLevel.NOT_NEEDED else SupportLevel.STANDARD }) { ctx ->
            listOf(Change(global("ntp_server"), ctx.choice("tool_time", NTP)))
        },
    ),
    Definition(
        "tool_connectivity", TOOLBOX, R.string.tool_connectivity_title, R.string.tool_connectivity_text,
        diagnose = { if (it.fixedConnectivityCheck) Health(HealthState.UNSUPPORTED, detailRes = R.string.tool_connectivity_fixed) else null },
        strategies = settingWays(
            support = {
                when {
                    it.fixedConnectivityCheck -> SupportLevel.UNSUPPORTED
                    it.device.romId == "generic" -> SupportLevel.STANDARD
                    else -> SupportLevel.POSSIBLE
                }
            },
        ) {
            listOf(
                Change(global("captive_portal_https_url"), "https://www.google.com/generate_204"),
                Change(global("captive_portal_http_url"), "http://connectivitycheck.gstatic.com/generate_204"),
            )
        },
    ),
)

/** Rounded down, because one dp too few would miss the tablet layout. */
internal fun tabletDensity(shortEdgePx: Int): Int = (shortEdgePx * 160 / TABLET_DP).coerceIn(72, 1200)
