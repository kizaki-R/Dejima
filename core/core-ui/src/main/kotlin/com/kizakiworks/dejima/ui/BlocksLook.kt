// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pale areas of colour, one for each kind of line, with white cards on them. */
internal object BlocksLook : Look {
    private val SIDE = 8.dp
    private val area = RoundedCornerShape(26.dp)
    private val card = RoundedCornerShape(18.dp)

    @Composable
    override fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) =
        FloatingStage(bar, sheet, 0.dp, SIDE, {}, { Top(top) }) { insets ->
            val status = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
            val paged = !tabbed(top)
            // The five tabs bring their own head, which starts at the very top.
            content(PaddingValues(SIDE, if (paged) status + 66.dp else 0.dp, SIDE, insets.calculateBottomPadding()))
        }

    /** The mode page on the first start has neither a way back nor a mode to show. */
    private fun tabbed(top: TopUi) = top.back == null && top.mode != null

    @Composable
    private fun BoxScope.Top(top: TopUi) {
        val p = LocalPalette.current
        StatusShade(if (tabbed(top)) p.head else p.back, 14.dp, title = true)
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 8.dp).widthIn(max = barWidth(top)).fillMaxWidth().padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (top.back == null && !tabbed(top)) Heading(top.title, Modifier.padding(start = 4.dp), 22.sp, weight = FontWeight.ExtraBold)
                top.back?.let {
                    Row(
                        Modifier.glass(Pill).clip(Pill).clickable(role = Role.Button, onClickLabel = stringResource(R.string.go_back), onClick = it).height(46.dp).padding(start = 12.dp, end = 20.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        LineIcon("back", size = 21.dp, weight = 2.2f)
                        Label(top.title, size = 17.sp, weight = FontWeight.Bold, lines = 1)
                    }
                }
            }
            if (top.refresh != null || top.settings != null) Row(Modifier.glass(Pill)) {
                top.refresh?.let { BusyButton(top.busy, it) }
                top.settings?.let { RoundButton("settings", stringResource(R.string.open_settings), it) }
            }
            top.action?.let { LookButton(it.label, it.run, kind = ButtonKind.MAIN, enabled = it.enabled) }
        }
    }

    /** The head reaches both edges of the screen although the list has a margin. */
    @Composable
    private fun Head(content: @Composable () -> Unit) {
        val p = LocalPalette.current
        val status = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        Box(
            Modifier.layout { measurable, constraints ->
                val extra = SIDE.roundToPx() * 2
                val placed = measurable.measure(Constraints.fixedWidth(constraints.maxWidth + extra))
                layout(constraints.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
            }.background(p.head, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).padding(top = status + 8.dp, start = 20.dp, end = 20.dp, bottom = 18.dp),
        ) { InColor(p.onHead) { Column { content() } } }
    }

    override fun LazyListScope.checkup(ui: CheckupUi) {
        item("head") {
            val p = LocalPalette.current
            Head {
                Box(Modifier.height(46.dp), Alignment.CenterStart) { Wordmark(32.dp) }
                Row(Modifier.padding(top = 8.dp).heightIn(min = 100.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Heading(ui.headline, size = 24.sp, weight = FontWeight.ExtraBold)
                        ui.notes.forEach { Label(it, Modifier.padding(top = 4.dp), color = p.headSub) }
                    }
                    Ring(ui.checks)
                }
                ui.main?.let { LookButton(it.label, it.run, Modifier.fillMaxWidth().padding(top = 14.dp), ButtonKind.MAIN, it.enabled, 52.dp, 16.sp) }
            }
        }
        news(this@BlocksLook, ui.news, 0.dp)
        item("sections") {
            val open = Section("open", Zone.ATTENTION, stringResource(R.string.zone_attention), ui.checks.filter { it.tone == Tone.WARN })
            Parts(
                listOf(open).filter { it.entries.isNotEmpty() }.map { s -> s.part { Group(it) } } +
                    Part("applied", 2) { if (ui.applied.entries.isEmpty()) Group(ui.applied) else Tiles(ui.applied) } +
                    Part("mode", 3) { Mode(ui.mode) } +
                    ui.sections.map { s -> s.part { Group(it) } },
                SIDE,
            )
        }
    }

    @Composable
    private fun Mode(mode: ModeUi) {
        Area(Section("mode", Zone.READY, stringResource(R.string.zone_mode), act = Act(mode.changeLabel, run = mode.change))) {
            Column(Modifier.fillMaxWidth().clip(card).background(inner()).padding(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(mode.name, size = 15.sp, weight = FontWeight.Bold)
                    Label(mode.status, size = 13.sp, color = if (mode.ready) p().good else p().warn)
                }
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(8.dp).clip(Pill).background(p().fill)) {
                        Box(Modifier.fillMaxWidth((mode.usable ?: 0) / mode.total.coerceAtLeast(1).toFloat()).height(8.dp).background(p().goodMark, Pill))
                    }
                    Label(mode.usable?.let { stringResource(R.string.mode_usable, it, mode.total) } ?: "—", size = 13.sp, color = p().sub)
                }
            }
        }
    }

    @Composable private fun p() = LocalPalette.current

    /** Cards on a coloured area let a little of it through in the dark. */
    @Composable private fun inner() = if (p().dark) p().ink.copy(alpha = .055f) else p().card

    @Composable
    private fun Ring(checks: List<Entry>) {
        val p = LocalPalette.current
        val good = checks.count { it.tone == Tone.GOOD || it.tone == Tone.DONE }
        val known = checks.any { it.tone != Tone.OFF }
        Box(Modifier.size(100.dp).background(if (p.dark) p.back.copy(alpha = .5f) else p.card, CircleShape), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(9.dp)) {
                val part = 360f / checks.size.coerceAtLeast(1)
                checks.forEachIndexed { i, e ->
                    val color = when (e.tone) {
                        Tone.GOOD, Tone.DONE -> p.goodMark
                        Tone.WARN -> p.warnMark
                        else -> p.track
                    }
                    drawArc(color, -90f + part * i + 9, part - 18, false, Offset.Zero, Size(size.width, size.height), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Label(if (known) "$good/${checks.size}" else "—", size = 21.sp, weight = FontWeight.ExtraBold, line = 24.sp)
                if (known) Label(stringResource(R.string.health_healthy), size = 13.sp, color = p.headSub, line = 16.sp)
            }
        }
    }

    override fun LazyListScope.tab(ui: TabUi) {
        item("head") {
            val p = LocalPalette.current
            Head {
                Box(Modifier.height(46.dp), Alignment.CenterStart) { Heading(ui.title, size = 27.sp, weight = FontWeight.ExtraBold) }
                Label(Counts(ui.entries).joinToString(stringResource(R.string.comma)) { it.second }, color = p.headSub)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(4.dp)) {
                    ui.entries.sortedBy { ORDER.indexOf(it.tone) }.forEach { e ->
                        val color = when (e.tone) {
                            Tone.WARN -> p.warnMark
                            Tone.DONE -> p.done.text
                            Tone.GOOD -> p.goodMark
                            Tone.LOCKED -> p.locked.text.copy(alpha = .75f)
                            Tone.OFF -> null
                        }
                        Box(Modifier.weight(1f).height(8.dp).then(if (color == null) Modifier.border(2.dp, p.off, Pill) else Modifier.background(color, Pill)))
                    }
                }
            }
        }
        item("sections") {
            // Which kind to show. Everything else on the page stays.
            var pick by rememberSaveable(ui.title) { mutableStateOf("") }
            val zones = ui.sections.filter { it.zone != Zone.OTHER }
            val chosen = zones.firstOrNull { it.key == pick }
            Column {
                if (zones.size > 1) Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(7.dp)) {
                    Chip(stringResource(R.string.zone_every), zones.sumOf { it.entries.size }, chosen == null) { pick = "" }
                    zones.forEach { Chip(it.title, it.entries.size, it == chosen) { pick = it.key } }
                }
                Parts((if (chosen != null) listOf(chosen) else ui.sections).map { s -> s.part { Group(it) } }, SIDE)
            }
        }
    }

    @Composable
    private fun Chip(label: String, count: Int, on: Boolean, pick: () -> Unit) {
        val p = LocalPalette.current
        Row(
            Modifier.heightIn(min = 40.dp).clip(Pill).background(if (on) p.soft else p.card).border(1.5.dp, if (on) p.accent else p.line, Pill)
                .clickable(role = Role.Button, onClick = pick).padding(horizontal = 14.dp, vertical = 8.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Label(label, size = 14.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) p.link else p.ink)
            Label("$count", size = 13.sp, weight = FontWeight.Bold, color = if (on) p.link else p.sub)
        }
    }

    @Composable
    private fun Area(section: Section, content: @Composable () -> Unit) {
        val zone = p().zone(section.zone)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(area).background(zone.back).padding(start = SIDE, end = SIDE, bottom = SIDE)) {
            Spread(Modifier.heightIn(min = 44.dp).padding(start = 14.dp, end = 4.dp)) {
                Heading(section.title, Modifier.weight(1f), 15.sp, zone.text)
                section.act?.let { LookButton(it.label, it.run, kind = ButtonKind.LINK, enabled = it.enabled) }
            }
            section.note?.let { Label(it, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp), color = p().sub, line = 21.sp) }
            content()
        }
    }

    @Composable
    override fun Group(section: Section) = Area(section) {
        val p = p()
        val zone = p.zone(section.zone)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            section.entries.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().clip(card).background(inner()).then(if (e.open != null) Modifier.clickable(role = Role.Button, onClick = e.open) else Modifier).heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    val quiet = section.zone == Zone.READY && e.tone == Tone.OFF
                    val round = if (quiet) p.fill else if (p.dark) zone.text.copy(alpha = .13f) else zone.back
                    Box(Modifier.size(42.dp).background(round, CircleShape), Alignment.Center) { LineIcon(e.icon, size = 22.dp, tint = if (quiet) p.sub else zone.text, weight = 1.9f) }
                    Column(Modifier.weight(1f)) {
                        Label(e.title, size = 15.sp, weight = FontWeight.Bold, line = 21.sp)
                        if (e.status.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            val color = if (e.tone == Tone.DONE) p.done.text else p.text(e.tone)
                            mark(e.tone)?.let { LineIcon(it, size = 14.dp, tint = color, weight = 2.4f) }
                            Label(e.status, size = 13.sp, color = color, line = 18.sp)
                        }
                    }
                    e.value?.let { Label(it, size = 13.sp, color = p.sub) }
                    // With large text the button would squeeze the title, and the group has the same button above.
                    val act = e.act.takeUnless { section.act != null && LocalDensity.current.fontScale > 1.25f }
                    if (act != null) SmallPill(act, section.zone == Zone.ATTENTION && !e.locked) else if (e.open != null) LineIcon("right", size = 20.dp, tint = p.sub, weight = 2f)
                }
            }
            if (section.facts.isNotEmpty()) Box(Modifier.clip(card).background(inner()).padding(horizontal = 16.dp, vertical = 10.dp)) { Facts(section.facts) }
            section.body?.let { Column(Modifier.fillMaxWidth().clip(card).background(inner()).padding(16.dp), Arrangement.spacedBy(12.dp), content = it) }
        }
    }

    private fun mark(tone: Tone) = when (tone) {
        Tone.GOOD, Tone.DONE -> "check"
        Tone.WARN -> "alert"
        Tone.LOCKED -> "lock"
        Tone.OFF -> null
    }

    @Composable
    private fun SmallPill(act: Act, main: Boolean) {
        val p = p()
        Box(
            Modifier.clip(Pill).background(if (main) p.accent else p.fill).clickable(enabled = act.enabled, role = Role.Button, onClick = act.run).heightIn(min = 36.dp).padding(horizontal = 13.dp, vertical = 6.dp),
            Alignment.Center,
        ) { Label(act.label, size = 13.sp, weight = FontWeight.Bold, color = if (main) p.onAccent else p.ink, lines = 1) }
    }

    /** What is in use, side by side. */
    @Composable
    private fun Tiles(section: Section) = Area(section) {
        val zone = p().zone(section.zone)
        Row(Modifier.clip(card).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            section.entries.forEach { e ->
                Column(
                    Modifier.size(142.dp, TILE).clip(card).background(inner()).then(if (e.open != null) Modifier.clickable(role = Role.Button, onClick = e.open) else Modifier).padding(14.dp),
                    Arrangement.SpaceBetween,
                ) {
                    Spread {
                        LineIcon(e.icon, size = 22.dp, tint = zone.text)
                        e.value?.let { Label(it, size = 13.sp, color = p().sub, lines = 1) }
                    }
                    Label(e.title, Modifier.width(114.dp), 15.sp, FontWeight.Bold, line = 20.sp, lines = 3)
                }
            }
        }
    }

    private val TILE: Dp = 122.dp
    private val ORDER = listOf(Tone.WARN, Tone.DONE, Tone.GOOD, Tone.OFF, Tone.LOCKED)
}
