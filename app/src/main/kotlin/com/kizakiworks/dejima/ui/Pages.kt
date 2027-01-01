// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.Topic
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.features.AirDrop
import com.kizakiworks.dejima.features.CarLink
import com.kizakiworks.dejima.features.Nearby
import com.kizakiworks.dejima.features.Playback
import com.kizakiworks.dejima.features.Release
import com.kizakiworks.dejima.features.SafeFix
import com.kizakiworks.dejima.features.SixGhz

@Composable
internal fun CheckupPage(model: MainViewModel, rows: List<Item>, padding: PaddingValues) {
    val busy by model.busy.collectAsStateWithLifecycle()
    val ends by model.shizukuEnds.collectAsStateWithLifecycle()
    val offer by model.updates.offer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val working by model.mode.collectAsStateWithLifecycle()
    val checks = checkupOrder(rows.filter { it.feature.partOfCheckup && !(it.place == Place.LOCKED && it.state.outOfReach(working)) }) { it.feature.id }
    val issues = checks.count { it.place == Place.ATTENTION }
    val fixable = rows.count { SafeFix.includes(it.feature, it.state) }
    val stuck = checks.count { it.place == Place.ATTENTION && it.state.locked }
    val unknown = checks.any { it.place != Place.ATTENTION && it.entry.tone != Tone.GOOD && it.entry.tone != Tone.DONE }
    val mode = modeUi(model)
    val applied = rows.filter { it.place == Place.APPLIED || it.place == Place.ATTENTION && it.state.applied }.sortedBy { it.place != Place.ATTENTION }
    val device = model.devices.info
    val nearby by model.nearby.collectAsStateWithLifecycle()
    CheckupList(
        CheckupUi(
            news = offer?.let { newVersion(model, it) },
            issues = issues,
            headline = when {
                issues > 0 -> pluralStringResource(R.plurals.checkup_issues, issues, issues)
                unknown && busy -> stringResource(R.string.checkup_running)
                unknown -> stringResource(R.string.checkup_unknown)
                else -> stringResource(R.string.checkup_good)
            },
            notes = buildList {
                if (ends) add(stringResource(R.string.checkup_usb))
                if (fixable > 0) add(stringResource(R.string.checkup_fixable, fixable))
                if (stuck > 0) add(stringResource(if (mode.full) R.string.checkup_locked else R.string.checkup_needs_full, stuck))
            },
            tone = if (issues > 0) Tone.WARN else if (unknown) Tone.OFF else Tone.GOOD,
            checks = checks.map { it.entry },
            main = when {
                fixable > 0 -> Act(stringResource(R.string.fix_action), !busy, model::previewFix)
                ends -> Act(stringResource(R.string.checkup_usb_open), !busy) { context.openDeveloperOptions("enable_adb") }
                !mode.ready && !busy -> Act(stringResource(R.string.access_finish), run = mode.change)
                else -> null
            },
            mainNote = if (fixable > 0) stringResource(R.string.fix_text) else null,
            applied = Section(
                "applied", Zone.APPLIED, stringResource(R.string.state_applied),
                // Next to what the user picked, the name of the tab would read as if that were what opens.
                applied.map { r -> r.entry.with(value = if (r.feature.options.isEmpty()) stringResource(r.feature.category.titleRes) else null) },
                note = stringResource(if (applied.isNotEmpty()) R.string.applied_hint else if (rows.all { it.state.pending }) R.string.health_unknown_short else R.string.applied_none).takeIf { applied.isEmpty() || LocalStyle.current == UiStyle.GLASS },
                act = if (applied.isEmpty()) null else Act(stringResource(R.string.undo_all_action), !busy) { model.show(Overlay.UndoAll) },
            ),
            areas = FeatureCategory.entries.map { c -> AreaUi(c, stringResource(c.titleRes), rows.filter { it.feature.category == c && it.place != Place.UNSUPPORTED }.map { it.entry }) },
            sections = listOfNotNull(
                Section(
                    "device", Zone.OTHER, stringResource(R.string.device_title),
                    // Every other look shows the mode at the top already.
                    entries = if (LocalStyle.current != UiStyle.LIST) emptyList() else listOf(
                        Entry("mode", mode.name, mode.status, if (mode.ready) Tone.GOOD else Tone.WARN, "x_module", open = mode.change),
                    ),
                    facts = listOf(
                        Fact(stringResource(R.string.device_model), "${device.manufacturer} ${device.model}"),
                        Fact(stringResource(R.string.device_system), device.systemLabel),
                        Fact("Android", android.os.Build.VERSION.RELEASE),
                        Fact(
                            stringResource(R.string.device_region),
                            stringResource(
                                when (device.region) {
                                    RomRegion.CHINA -> R.string.region_china
                                    RomRegion.GLOBAL -> R.string.region_global
                                    RomRegion.UNKNOWN -> R.string.region_unknown
                                },
                            ),
                        ),
                    ),
                ),
                nearby?.let { nearbySection(it) },
            ),
            mode = mode,
        ),
        padding,
    )
}

/** Only for information. Nothing here counts as something to deal with. */
@Composable
private fun nearbySection(nearby: Nearby) = Section(
    "nearby", Zone.OTHER, stringResource(R.string.nearby_title), note = stringResource(R.string.nearby_note),
    facts = listOf(
        Fact(
            stringResource(R.string.nearby_6ghz),
            when (nearby.sixGhz) {
                SixGhz.CONNECTED -> stringResource(R.string.six_connected)
                SixGhz.FOUND -> nearby.band?.let { stringResource(R.string.six_found_band, it) } ?: stringResource(R.string.six_found)
                SixGhz.REGION -> stringResource(R.string.six_region)
                SixGhz.CLOSED -> stringResource(R.string.six_closed)
                SixGhz.WIFI_OFF -> stringResource(R.string.six_wifi_off)
                SixGhz.NOT_FOUND -> stringResource(R.string.six_not_found)
                SixGhz.UNKNOWN -> stringResource(R.string.nearby_unknown)
            },
        ),
        Fact(
            stringResource(R.string.nearby_airdrop),
            stringResource(
                when (nearby.airDrop) {
                    AirDrop.READY -> R.string.nearby_ready
                    AirDrop.DRIVER_ONLY -> R.string.airdrop_driver_only
                    AirDrop.NOT_FOUND -> R.string.nearby_not_found
                    AirDrop.UNKNOWN -> R.string.nearby_unknown
                },
            ),
        ),
        Fact(
            stringResource(R.string.nearby_auto),
            stringResource(
                when (nearby.car) {
                    CarLink.READY -> R.string.nearby_ready
                    CarLink.STUB -> R.string.auto_stub
                    CarLink.NO_ACCESS -> R.string.auto_no_access
                    CarLink.DISABLED -> R.string.auto_disabled
                    CarLink.MISSING -> R.string.auto_missing
                },
            ),
        ),
        Fact(
            stringResource(R.string.nearby_netflix),
            stringResource(
                when (nearby.widevine.playback) {
                    Playback.HD -> R.string.netflix_hd
                    Playback.SD -> R.string.netflix_sd
                    Playback.SETUP -> R.string.netflix_setup
                    Playback.BROKEN -> R.string.netflix_broken
                    Playback.UNKNOWN -> R.string.nearby_unknown
                },
            ),
        ),
    ),
)

/** Stays until the user takes the version or passes it over, and is in nobody's way. */
@Composable
private fun newVersion(model: MainViewModel, release: Release) = Section("update", Zone.OTHER, stringResource(R.string.update_found, release.version)) {
    Actions {
        LookButton(stringResource(R.string.update_action), { model.show(Overlay.Update(release)) }, kind = ButtonKind.MAIN)
        LookButton(stringResource(R.string.update_skip), { model.updates.skip(release) })
    }
}

private fun Entry.with(value: String?) = Entry(key, title, status, tone, icon, area, code, value, flip, act, locked, open, details)

@Composable
internal fun FeaturePage(model: MainViewModel, category: FeatureCategory, all: List<Item>, onlyUsable: Boolean, padding: PaddingValues) {
    val style = LocalStyle.current
    val mode by model.mode.collectAsStateWithLifecycle()
    val rows = all.filter { it.feature.category == category }
    val shown = rows.filter { !onlyUsable || !it.state.locked && it.place != Place.UNSUPPORTED }
    val shelves = shelves(style).flatMap { shelf ->
        val items = shown.filter { r ->
            // On the instrument a line without power is dead, whatever else is wrong with it.
            val place = if (style.geek && r.place == Place.ATTENTION && r.entry.locked) Place.LOCKED else r.place
            place in shelf.places
        }
        if (shelf.zone == Zone.LOCKED) {
            // One group for each thing that is missing.
            return@flatMap items.groupBy { lockText(it.state.strategy!!.missing, mode) }.map { (text, group) ->
                Section("${shelf.key} $text", shelf.zone, text, group.map { it.entry }, act = Act(stringResource(R.string.action_steps)) { model.showSteps(group.first().state.strategy!!.missing) }, folded = true)
            }
        }
        val title = when (shelf.key) {
            "attention" -> stringResource(R.string.shelf_attention)
            "applied" -> stringResource(R.string.state_applied)
            "good" -> healthLabel(HealthState.HEALTHY)
            "off" -> stringResource(if (style == UiStyle.LIST) R.string.shelf_ready else R.string.state_inactive)
            "ready", "live" -> stringResource(R.string.shelf_ready)
            else -> stringResource(R.string.shelf_unsupported)
        }
        if (items.isEmpty()) emptyList() else listOf(Section(shelf.key, shelf.zone, title, items.map { it.entry }, folded = shelf.zone == Zone.OTHER))
    }
    val topics = when (category) {
        FeatureCategory.PUSH -> listOf(Topic.CONNECTION, Topic.LIMITS)
        FeatureCategory.GOOGLE -> listOf(Topic.SEARCH)
        FeatureCategory.SYSTEM -> listOf(Topic.MODULE, Topic.HOOKS)
        FeatureCategory.TOOLBOX -> listOf(Topic.INSTALL, Topic.PHONE)
    }
    val more = Section(
        "more", Zone.OTHER, stringResource(if (category == FeatureCategory.PUSH) R.string.shelf_connection else R.string.shelf_more), topics.map { topicEntry(model, it) },
    )
    // What cannot be used comes last.
    val (usable, rest) = shelves.partition { it.zone != Zone.LOCKED && it.zone != Zone.OTHER }
    TabList(TabUi(stringResource(category.titleRes), rows.filter { it.place != Place.UNSUPPORTED }.map { it.entry }, usable + more + rest), padding)
}
