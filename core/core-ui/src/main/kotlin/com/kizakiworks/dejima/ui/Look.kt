// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import com.kizakiworks.dejima.api.FeatureCategory

/** How one line is doing. Every look shows it as a shape and in words, never by colour alone. */
enum class Tone { GOOD, DONE, WARN, OFF, LOCKED }

/** What a group of lines has in common. */
enum class Zone { ATTENTION, APPLIED, READY, LOCKED, OTHER }

class Act(val label: String, val enabled: Boolean = true, val run: () -> Unit)

/** A line with a switch. Turning it on only opens the preview. */
class Flip(val on: Boolean, val enabled: Boolean, val run: () -> Unit)

/**
 * One line of a list.
 *
 * @param details shown in place by looks that unfold their lines; the others call [open] instead
 * @param code a short number such as P1
 */
class Entry(
    val key: String,
    val title: String,
    val status: String,
    val tone: Tone,
    val icon: String,
    val area: FeatureCategory? = null,
    val code: String = "",
    val value: String? = null,
    val flip: Flip? = null,
    val act: Act? = null,
    /** Cannot be used with the access there is. */
    val locked: Boolean = false,
    val open: (() -> Unit)? = null,
    val details: (@Composable ColumnScope.() -> Unit)? = null,
)

class Fact(val label: String, val value: String, val tone: Tone = Tone.OFF)

class Section(
    val key: String,
    val zone: Zone,
    val title: String,
    val entries: List<Entry> = emptyList(),
    val facts: List<Fact> = emptyList(),
    val note: String? = null,
    val act: Act? = null,
    /** Starts folded where a look can fold it. */
    val folded: Boolean = false,
    val body: (@Composable ColumnScope.() -> Unit)? = null,
)

class ModeUi(
    val name: String,
    val status: String,
    val ready: Boolean,
    val full: Boolean,
    /** Root, module, LSPosed and everything, in this order. */
    val path: List<Boolean>,
    /** Null until the first check has ended. */
    val usable: Int?,
    val total: Int,
    val change: () -> Unit,
    val changeLabel: String,
)

class AreaUi(val area: FeatureCategory, val title: String, val entries: List<Entry>)

class CheckupUi(
    val issues: Int,
    val headline: String,
    val notes: List<String>,
    val tone: Tone,
    val checks: List<Entry>,
    val main: Act?,
    val mainNote: String?,
    val applied: Section,
    val areas: List<AreaUi>,
    val sections: List<Section>,
    val mode: ModeUi,
    /** Comes first, and is only there when there is something to say. */
    val news: Section? = null,
)

class TabUi(val title: String, val entries: List<Entry>, val sections: List<Section>)

class BarItem(val title: String, val icon: String, val alerts: Int)

class BarUi(val items: List<BarItem>, val selected: Int, val select: (Int) -> Unit)

/** The part above the content. A page other than the five tabs has a way [back]. */
class TopUi(
    val title: String,
    val busy: Boolean,
    val mode: ModeUi? = null,
    val home: Boolean = false,
    val back: (() -> Unit)? = null,
    val refresh: (() -> Unit)? = null,
    val settings: (() -> Unit)? = null,
    val filter: Flip? = null,
    val action: Act? = null,
)

class SheetUi(
    val key: Any,
    val title: String,
    val close: () -> Unit,
    val status: String? = null,
    val tone: Tone = Tone.OFF,
    val icon: String? = null,
    val cancel: Act? = null,
    val confirm: Act? = null,
    val body: @Composable ColumnScope.() -> Unit,
)

/** One of the styles the user can pick. Pages say what there is to show, a look decides how. */
internal interface Look {
    /** Puts the parts on top of each other: background, content, bars and the sheet. */
    @Composable fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit)

    fun LazyListScope.checkup(ui: CheckupUi)

    fun LazyListScope.tab(ui: TabUi)

    @Composable fun Group(section: Section)
}
