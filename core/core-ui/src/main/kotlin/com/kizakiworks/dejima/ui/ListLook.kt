// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** White boxes with one line per feature and a switch at its end. Lines unfold in place. */
internal object ListLook : Look {
    private val box = RoundedCornerShape(20.dp)

    @Composable
    override fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) =
        FloatingStage(bar, sheet, 58.dp, 16.dp, {}, { Top(top) }, content)

    @Composable
    private fun BoxScope.Top(top: TopUi) {
        val p = LocalPalette.current
        StatusShade(p.back, if (top.back == null) 60.dp else 14.dp, title = top.back == null)
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 6.dp).widthIn(max = barWidth(top)).fillMaxWidth().padding(horizontal = 16.dp).height(46.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (top.back != null) {
                Row(
                    Modifier.glass(Pill).clip(Pill).clickable(role = Role.Button, onClickLabel = stringResource(R.string.go_back), onClick = top.back).height(46.dp).padding(start = 10.dp, end = 20.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    LineIcon("back", size = 21.dp, weight = 2.2f)
                    Heading(top.title, size = 17.sp)
                }
            } else {
                Heading(top.title, Modifier.padding(start = 16.dp), 24.sp)
            }
            Box(Modifier.weight(1f))
            InColor(p.link) {
                top.refresh?.let { BusyButton(top.busy, it) }
                top.settings?.let { RoundButton("settings", stringResource(R.string.open_settings), it) }
                top.action?.let { LookButton(it.label, it.run, kind = ButtonKind.MAIN, enabled = it.enabled) }
            }
        }
    }

    override fun LazyListScope.checkup(ui: CheckupUi) {
        news(this@ListLook, ui.news, 16.dp)
        item("checks") {
            val p = LocalPalette.current
            val zone = when (ui.tone) {
                Tone.WARN -> p.attention
                Tone.GOOD, Tone.DONE -> p.ready
                else -> p.other
            }
            // With nothing to do the three lines only repeat the headline.
            var all by rememberSaveable { mutableStateOf(false) }
            val shown = ui.checks.filter { all || it.tone == Tone.WARN }
            Column(Modifier.fillMaxWidth().clip(box).background(zone.back)) {
                Row(Modifier.clickable { all = !all }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val (back, front, icon) = when (ui.tone) {
                        Tone.WARN -> Triple(p.warnMark, p.onWarn, "alert")
                        Tone.GOOD, Tone.DONE -> Triple(p.goodMark, p.onGood, "check")
                        else -> Triple(p.accent, p.onAccent, "tab_checkup")
                    }
                    Box(Modifier.size(36.dp).background(back, RoundedCornerShape(12.dp)), Alignment.Center) { LineIcon(icon, size = 21.dp, tint = front, weight = 2.2f) }
                    Column(Modifier.weight(1f)) {
                        Heading(ui.headline, size = 18.sp)
                        if (ui.main == null) ui.notes.forEach { Label(it, size = 14.sp, color = p.sub) }
                    }
                    Chevron(all, zone.text)
                }
                Lines(shown, if (p.dark) p.line else zone.text.copy(alpha = .16f), inset = p.card, first = true)
                ui.main?.let { act ->
                    Line(Modifier.padding(horizontal = 16.dp), zone.text.copy(alpha = .16f))
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { ui.notes.forEachIndexed { i, it -> Label(it, size = 14.sp, weight = if (i == 0) FontWeight.Medium else FontWeight.Normal, color = if (i == 0) p.ink else zone.text) } }
                        LookButton(act.label, act.run, kind = ButtonKind.MAIN, enabled = act.enabled)
                    }
                }
            }
        }
        item("sections") { Parts((listOf(ui.applied) + ui.sections).map { s -> s.part { Group(it) } }) }
    }

    override fun LazyListScope.tab(ui: TabUi) {
        item("bars") {
            val p = LocalPalette.current
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 2.dp), Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { ui.entries.sortedBy { order(it.tone) }.forEach { Bar(it.tone, Modifier.weight(1f)) } }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Counts(ui.entries).forEach { (tone, text) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Bar(tone, Modifier.size(8.dp))
                            Label(text, size = 13.sp, color = p.sub, lines = 1)
                        }
                    }
                }
            }
        }
        item("sections") { Parts(ui.sections.map { s -> s.part { Group(it) } }) }
    }

    private fun order(tone: Tone) = when (tone) {
        Tone.GOOD, Tone.DONE -> 0
        Tone.WARN -> 1
        Tone.OFF -> 2
        Tone.LOCKED -> 3
    }

    @Composable
    private fun Bar(tone: Tone, modifier: Modifier) {
        val p = LocalPalette.current
        Box(
            modifier.heightIn(min = 8.dp).then(
                when (tone) {
                    Tone.GOOD, Tone.DONE -> Modifier.background(p.goodMark, Pill)
                    Tone.WARN -> Modifier.background(p.warnMark, Pill)
                    Tone.OFF -> Modifier.border(1.5.dp, p.off, Pill)
                    Tone.LOCKED -> Modifier.background(p.off.copy(alpha = .45f), Pill)
                },
            ),
        )
    }

    @Composable
    override fun Group(section: Section) {
        val p = LocalPalette.current
        val warn = section.zone == Zone.ATTENTION
        var open by rememberSaveable(section.key) { mutableStateOf(!section.folded) }
        Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            if (!section.folded) Spread(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 34.dp)) {
                Heading(section.title, Modifier.weight(1f), 14.sp, if (warn) p.warn else p.sub, if (warn) FontWeight.Bold else FontWeight.Medium)
                section.act?.let { LookButton(it.label, it.run, kind = ButtonKind.LINK, enabled = it.enabled, height = 40.dp) }
            }
            Column(Modifier.fillMaxWidth().clip(box).background(if (warn) p.attention.back else p.card)) {
                if (section.folded) Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Tile("lock", p.other)
                    Column(Modifier.weight(1f)) {
                        Heading(section.title, size = 16.sp, weight = FontWeight.Medium)
                        Label(stringResource(R.string.count_items, section.entries.size), color = p.sub)
                    }
                    Chevron(open, p.sub)
                }
                AnimatedVisibility(open) {
                    Column {
                        section.note?.let { Label(it, Modifier.padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 4.dp), color = p.sub, line = 21.sp) }
                        Lines(section.entries, if (warn && !p.dark) p.attention.text.copy(alpha = .16f) else p.line, if (warn) p.card else p.inset, first = section.folded)
                        if (section.facts.isNotEmpty()) Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { Facts(section.facts) }
                        section.body?.let { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), content = it) }
                        section.act?.takeIf { section.folded }?.let {
                            LookButton(it.label, it.run, Modifier.padding(start = 56.dp, bottom = 10.dp), ButtonKind.LINK)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.Lines(entries: List<Entry>, line: Color, inset: Color, first: Boolean) {
        val p = LocalPalette.current
        var open by rememberSaveable { mutableStateOf("") }
        entries.forEachIndexed { i, e ->
            val unfolded = open == e.key && e.details != null
            if (i > 0 || first) Line(Modifier.padding(start = 64.dp, end = 16.dp), line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val act = if (e.details != null) ({ open = if (unfolded) "" else e.key }) else e.open
                val state = if (e.details == null) null else stringResource(if (unfolded) R.string.unfolded else R.string.folded)
                Row(
                    Modifier.weight(1f).then(if (act != null) Modifier.clickable(role = Role.Button, onClick = act) else Modifier)
                        .semantics { state?.let { stateDescription = it } }.heightIn(min = 60.dp).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Tile(e.icon, p.areas[e.area] ?: p.other)
                    Column(Modifier.weight(1f)) {
                        Label(e.title, size = 16.sp, line = 23.sp)
                        // The details say it again, and larger.
                        AnimatedVisibility(e.status.isNotEmpty() && !unfolded) { Label(e.status, color = p.text(e.tone)) }
                    }
                    e.value?.let { Label(it, color = p.sub) }
                    if (e.flip == null) {
                        if (e.locked) LineIcon("lock", Modifier.padding(end = 8.dp), 21.dp, p.sub)
                        else if (e.details != null) Box(Modifier.padding(end = 8.dp)) { Chevron(unfolded, p.sub) }
                        else if (e.open != null) LineIcon("right", Modifier.padding(end = 8.dp), 20.dp, p.sub)
                    }
                }
                e.flip?.let { Toggle(it, e.title) }
            }
            AnimatedVisibility(unfolded) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).background(inset, RoundedCornerShape(12.dp)).padding(14.dp),
                    Arrangement.spacedBy(12.dp),
                ) { e.details?.invoke(this) }
            }
        }
    }

    @Composable
    private fun Tile(icon: String, tint: Tint) = Box(Modifier.size(36.dp).background(tint.back, RoundedCornerShape(12.dp)), Alignment.Center) {
        LineIcon(icon, size = 20.dp, tint = tint.text, weight = 2.1f)
    }
}

@Composable
internal fun Chevron(open: Boolean, tint: Color) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    LineIcon("down", Modifier.rotate(turn), 20.dp, tint, 2f)
}
