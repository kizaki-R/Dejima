// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A piece of equipment: racks, lamps of different shapes, levers, and the way the access takes on top. */
internal object InstrumentLook : Look {
    private val frame = RoundedCornerShape(4.dp)
    private val RAIL = 36.dp

    @Composable
    override fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) {
        val p = LocalPalette.current
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val behind = if (sheet != null) Modifier.clearAndSetSemantics {} else Modifier
        Box(Modifier.fillMaxSize().background(p.back)) {
            Column(Modifier.fillMaxSize().then(behind)) {
                Head(top, insets.calculateTopPadding())
                Box(Modifier.weight(1f)) {
                    content(PaddingValues(16.dp, 0.dp, 16.dp, if (bar == null) insets.calculateBottomPadding() + 24.dp else 24.dp))
                }
                bar?.let { Bottom(it, insets.calculateBottomPadding()) }
            }
            SheetHost(sheet)
        }
    }

    @Composable
    fun Head(top: TopUi, inset: Dp) {
        val p = LocalPalette.current
        val width = barWidth(top)
        Column(Modifier.fillMaxWidth().padding(top = inset), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = width).padding(start = if (top.back != null) 4.dp else 16.dp, end = 4.dp).height(54.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                top.back?.let { RoundButton("back", stringResource(R.string.go_back), it) }
                if (top.home) Box(Modifier.weight(1f)) { Wordmark(30.dp) } else Heading(top.title, Modifier.weight(1f), 20.sp)
                top.filter?.let { f ->
                    Row(
                        Modifier.toggleable(f.on, role = Role.Checkbox) { f.run() }.heightIn(min = 44.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(18.dp).background(if (f.on) p.accent else Color.Transparent, RoundedCornerShape(2.dp)).border(1.5.dp, if (f.on) p.accent else p.off, RoundedCornerShape(2.dp)),
                            Alignment.Center,
                        ) { if (f.on) LineIcon("check", size = 14.dp, tint = p.onAccent, weight = 3f) }
                        Label(stringResource(R.string.filter_label), size = 13.sp, color = p.sub, weight = FontWeight.Medium, lines = 1)
                    }
                }
                top.refresh?.let { BusyButton(top.busy, it) }
                top.settings?.let { RoundButton("settings", stringResource(R.string.open_settings), it) }
                top.action?.let { LookButton(it.label, it.run, Modifier.padding(end = 12.dp), ButtonKind.MAIN, it.enabled) }
            }
            top.mode?.let { mode ->
                Way(mode, width)
                if (top.home) {
                    Line(Modifier.widthIn(max = width).padding(horizontal = 16.dp))
                    Row(Modifier.widthIn(max = width).padding(start = 16.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Label(mode.name, size = 13.sp, weight = FontWeight.Bold)
                        Label(mode.status, Modifier.weight(1f), 13.sp, color = p.sub, lines = 1)
                        LookButton(mode.changeLabel, mode.change, kind = ButtonKind.LINK)
                    }
                }
            }
            if (top.title.isNotEmpty()) Line(color = p.edge)
        }
    }

    /** Which parts of the access are connected, from Shizuku on the left to everything on the right. */
    @Composable
    private fun Way(mode: ModeUi, width: Dp) {
        val p = LocalPalette.current
        val names = listOf(stringResource(R.string.mode_basic), "Root", stringResource(R.string.way_module), "LSPosed", stringResource(R.string.way_ready))
        val lit = listOf(mode.ready || mode.path.any { it }) + mode.path
        val live = if (p.dark) p.goodMark else p.good
        Column(Modifier.widthIn(max = width).padding(horizontal = 16.dp).padding(bottom = 8.dp).clearAndSetSemantics {}) {
            Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                val step = size.width / 5
                val y = 15.dp.toPx()
                val r = 6.5.dp.toPx()
                fun x(i: Int) = step * (i + .5f)
                for (i in 0 until 4) {
                    val on = lit[i] && lit[i + 1]
                    val color = if (on) live else p.off
                    val from = x(i) + r
                    val to = x(i + 1) - r
                    if (on) {
                        drawLine(color, Offset(from, y), Offset(to, y), 2.dp.toPx())
                    } else {
                        val gap = from + (to - from) * .45f
                        drawLine(color, Offset(from, y), Offset(gap, y), 2.dp.toPx())
                        drawLine(color, Offset(gap, y), Offset(gap + 12.dp.toPx(), y - 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(color, Offset(gap + 14.dp.toPx(), y), Offset(to, y), 2.dp.toPx())
                    }
                }
                for (i in 0..4) {
                    if (lit[i]) drawCircle(p.goodMark, r, Offset(x(i), y))
                    drawCircle(if (lit[i]) live else p.off, r, Offset(x(i), y), style = Stroke(2.dp.toPx()))
                }
            }
            Capped(1.1f) { Row { names.forEachIndexed { i, n -> Label(n, Modifier.weight(1f), 12.sp, FontWeight.SemiBold, if (lit[i]) p.ink else p.off, 15.sp, 1, TextAlign.Center) } } }
        }
    }

    @Composable
    private fun Bottom(bar: BarUi, inset: Dp) {
        val p = LocalPalette.current
        Column(Modifier.background(p.fill)) {
            Line(color = p.edge)
            Row(Modifier.height(60.dp).selectableGroup()) {
                bar.items.forEachIndexed { i, item ->
                    val on = i == bar.selected
                    Box(Modifier.weight(1f).fillMaxHeight().background(if (on) p.back else Color.Transparent).selectable(on, role = Role.Tab) { bar.select(i) }) {
                        if (on) Box(Modifier.fillMaxWidth().height(3.dp).background(if (p.dark) p.goodMark else p.good))
                        else if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { BarLabel(item, on) }
                    }
                }
            }
            Box(Modifier.height(inset))
        }
    }

    override fun LazyListScope.checkup(ui: CheckupUi) {
        news(this@InstrumentLook, ui.news, 0.dp)
        item("verdict") {
            Column(Modifier.padding(top = 18.dp, bottom = 4.dp)) {
                Heading(ui.headline, size = 27.sp)
                ui.notes.forEach { BodyText(it, Modifier.padding(top = 3.dp)) }
                ui.main?.let { LookButton(it.label, it.run, Modifier.fillMaxWidth().padding(top = 14.dp), ButtonKind.MAIN, it.enabled, 50.dp, 16.sp) }
                ui.mainNote?.let { Label(it, Modifier.padding(top = 8.dp), 13.sp, color = LocalPalette.current.sub) }
            }
        }
        item("sections") {
            val checks = Section("checks", Zone.READY, stringResource(R.string.zone_checks), ui.checks)
            val rest = listOf(ui.applied).filter { it.act != null } + ui.sections
            Parts(listOf(checks.part { Group(it) }, Part("all", 14) { Matrix(ui.areas) }) + rest.map { s -> s.part { Group(it) } })
        }
    }

    /** Every feature as one lamp. */
    @Composable
    private fun Matrix(areas: List<AreaUi>) {
        val p = LocalPalette.current
        Column(Modifier.padding(top = 18.dp)) {
            Heading(stringResource(R.string.zone_all), Modifier.padding(bottom = 10.dp))
            Column(Modifier.fillMaxWidth().clip(frame).border(1.dp, p.edge, frame).background(p.card)) {
                areas.forEachIndexed { n, area ->
                    if (n > 0) Line(color = p.edge)
                    Spread(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Heading(area.title, size = 13.sp)
                        Label(stringResource(R.string.count_items, area.entries.size), size = 13.sp, color = p.sub)
                    }
                    area.entries.chunked(3).forEach { row ->
                        Line()
                        Row(Modifier.height(IntrinsicSize.Min)) {
                            repeat(3) { i ->
                                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
                                val e = row.getOrNull(i)
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().background(if (e == null || e.tone == Tone.LOCKED) p.inset else p.fill)
                                        .then(if (e?.open != null) Modifier.clickable(role = Role.Button, onClick = e.open) else Modifier).padding(8.dp),
                                    Arrangement.SpaceBetween,
                                ) {
                                    if (e != null) {
                                        Label(e.title, size = 13.sp, weight = FontWeight.Medium, line = 17.sp, lines = 2)
                                        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                                            Lamp(e.tone, 9.dp)
                                            Label(toneWord(e.tone), size = 12.sp, color = p.text(e.tone), lines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun LazyListScope.tab(ui: TabUi) {
        item("counts") {
            FlowRow(Modifier.padding(top = 13.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
                Counts(ui.entries).forEach { (tone, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Lamp(tone)
                        Label(text, size = 13.sp, color = LocalPalette.current.sub, lines = 1)
                    }
                }
            }
        }
        item("sections") { Parts(ui.sections.map { s -> s.part { Group(it) } }) }
    }

    @Composable
    override fun Group(section: Section) {
        val p = LocalPalette.current
        val off = section.zone == Zone.LOCKED
        // Things that are not features have no place on the wire.
        val wired = section.zone != Zone.OTHER && section.key != "checks"
        var open by rememberSaveable(section.key) { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(frame).border(1.dp, p.edge, frame).background(if (off) p.inset else p.card)) {
            Row(Modifier.heightIn(min = 44.dp).padding(start = if (wired) 0.dp else 14.dp, end = if (section.act != null) 4.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (wired) Box(Modifier.size(RAIL, 44.dp)) { Canvas(Modifier.fillMaxSize()) { source(p, off) } }
                Heading(section.title, Modifier.weight(1f), 13.sp)
                section.act?.let { LookButton(it.label, it.run, kind = ButtonKind.LINK, enabled = it.enabled) }
                    ?: section.entries.size.takeIf { it > 0 }?.let { Label(stringResource(R.string.count_items, it), size = 13.sp, color = p.sub) }
            }
            section.note?.let { BodyText(it, Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp)) }
            section.entries.forEachIndexed { i, e ->
                val unfolded = open == e.key && e.details != null
                val last = i == section.entries.lastIndex
                Line()
                Row(Modifier.height(IntrinsicSize.Min)) {
                    val act = if (e.details != null) ({ open = if (unfolded) "" else e.key }) else e.open
                    val state = if (e.details == null) null else stringResource(if (unfolded) R.string.unfolded else R.string.folded)
                    Row(
                        Modifier.weight(1f).then(if (act != null) Modifier.clickable(role = Role.Button, onClick = act) else Modifier).semantics { state?.let { stateDescription = it } }.heightIn(min = 58.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(RAIL).fillMaxHeight(), Alignment.Center) {
                            if (wired) Canvas(Modifier.fillMaxSize()) { wire(p, off, if (last && !unfolded) size.height / 2 else size.height) }
                            if (section.zone == Zone.OTHER && e.tone == Tone.OFF) LineIcon(e.icon, size = 19.dp, tint = p.sub) else Lamp(e.tone)
                        }
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Row {
                                if (e.code.isNotEmpty()) Label(e.code, Modifier.padding(end = 7.dp), 12.sp, color = p.off, line = 20.sp, mono = true)
                                Label(e.title, size = 15.sp, weight = FontWeight.Medium, line = 20.sp)
                            }
                            // The details say it again, and larger.
                            AnimatedVisibility(e.status.isNotEmpty() && !unfolded) { Label(e.status, size = 13.sp, color = p.text(e.tone), line = 18.sp) }
                        }
                        e.value?.let { Label(it, Modifier.padding(horizontal = 8.dp), 13.sp, color = p.sub) }
                        if (e.flip == null && !e.locked) Box(Modifier.size(52.dp), Alignment.Center) {
                            if (e.details != null) Chevron(unfolded, p.off) else if (e.open != null) LineIcon("right", size = 18.dp, tint = p.off)
                        }
                    }
                    if (e.flip != null || e.locked) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
                        Lever(e.flip, e.title, Modifier.fillMaxHeight())
                    }
                }
                AnimatedVisibility(unfolded) {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(RAIL).fillMaxHeight()) { if (wired && !last) Canvas(Modifier.fillMaxSize()) { wire(p, off, size.height) } }
                        Column(Modifier.weight(1f).padding(end = 14.dp, bottom = 14.dp, top = 2.dp), Arrangement.spacedBy(12.dp)) { e.details?.invoke(this) }
                    }
                }
            }
            if (section.facts.isNotEmpty()) {
                Line()
                Box(Modifier.padding(10.dp)) { Facts(section.facts) }
            }
            section.body?.let {
                Line()
                Column(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), content = it)
            }
        }
    }

    private fun DrawScope.source(p: Palette, off: Boolean) {
        val x = 18.dp.toPx()
        val r = 5.5.dp.toPx()
        val color = if (off) p.off else if (p.dark) p.goodMark else p.good
        if (!off) {
            drawLine(color, Offset(x, size.height / 2), Offset(x, size.height), 2.dp.toPx())
            drawRect(p.goodMark, Offset(x - r, size.height / 2 - r), Size(2 * r, 2 * r))
        } else {
            drawLine(color, Offset(x - 9.dp.toPx(), size.height / 2 + r), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
        }
        drawRect(color, Offset(x - r, size.height / 2 - r), Size(2 * r, 2 * r), style = Stroke(2.dp.toPx()))
    }

    private fun DrawScope.wire(p: Palette, off: Boolean, to: Float) {
        val x = 18.dp.toPx()
        val dash = if (off) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null
        drawLine(if (off) p.edge else if (p.dark) p.goodMark else p.good, Offset(x, 0f), Offset(x, to), 2.dp.toPx(), pathEffect = dash)
    }

    /** Null means that it is locked. */
    @Composable
    private fun Lever(flip: Flip?, title: String, modifier: Modifier) {
        val p = LocalPalette.current
        val angle by animateFloatAsState(if (flip?.on == true) 40f else -40f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "lever")
        val touch = if (flip == null) Modifier.clearAndSetSemantics {} else {
            Modifier.toggleable(flip.on, enabled = flip.enabled, role = Role.Switch) { flip.run() }.semantics { contentDescription = title }
        }
        Box(modifier.width(64.dp).background(if (flip == null) Color.Transparent else p.fill).then(touch), Alignment.Center) {
            Canvas(Modifier.size(56.dp, 46.dp).alpha(if (flip == null) .4f else if (flip.enabled) 1f else .5f)) {
                val pivot = Offset(size.width / 2, 32.dp.toPx())
                val r = 19.dp.toPx()
                fun slot(color: Color, width: Dp) = drawArc(color, -132f, 84f, false, pivot - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(width.toPx(), cap = StrokeCap.Round))
                slot(p.edge, 15.dp)
                slot(p.inset, 13.dp)
                val live = if (flip?.on != true) p.sub else if (p.dark) p.goodMark else p.good
                rotate(angle, pivot) {
                    drawLine(live, pivot, pivot - Offset(0f, r), 7.dp.toPx(), StrokeCap.Round)
                    drawCircle(live, 5.5.dp.toPx(), pivot - Offset(0f, r))
                }
                drawCircle(p.fill, 5.dp.toPx(), pivot)
                drawCircle(p.edge, 5.dp.toPx(), pivot, style = Stroke(1.5.dp.toPx()))
            }
            Row(Modifier.width(48.dp).align(Alignment.BottomCenter).offset(y = (-5).dp).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
                Label("0", size = 10.sp, color = p.off, mono = true)
                Label("1", size = 10.sp, color = if (flip?.on == true) p.ink else p.off, mono = true)
            }
            if (flip == null) Box(Modifier.size(28.dp).background(p.inset, RoundedCornerShape(3.dp)).border(1.25.dp, p.off, RoundedCornerShape(3.dp)), Alignment.Center) {
                LineIcon("lock", size = 18.dp, tint = p.sub)
            }
        }
    }
}

@Composable
internal fun toneWord(tone: Tone) = stringResource(
    when (tone) {
        Tone.GOOD -> R.string.health_healthy
        Tone.DONE -> R.string.tone_done
        Tone.WARN -> R.string.tone_warn
        Tone.OFF -> R.string.tone_off
        Tone.LOCKED -> R.string.tone_locked
    },
)

/** The shape tells as much as the colour: full circle, diamond, ring, ring with a bar. */
@Composable
internal fun Lamp(tone: Tone, size: Dp = 12.dp) {
    val p = LocalPalette.current
    val live = if (p.dark) p.goodMark else p.good
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        when (tone) {
            Tone.GOOD, Tone.DONE -> {
                drawCircle(p.goodMark, r)
                drawCircle(live, r - r * .13f, style = Stroke(r * .26f))
            }
            Tone.WARN -> rotate(45f) { drawRect(p.warnMark, Offset(r * .2f, r * .2f), Size(r * 1.6f, r * 1.6f)) }
            Tone.OFF, Tone.LOCKED -> {
                drawCircle(p.inset, r)
                drawCircle(p.off, r - r * .16f, style = Stroke(r * .32f))
                if (tone == Tone.LOCKED) drawLine(p.off, Offset(r * .3f, r), Offset(r * 1.7f, r), r * .34f)
            }
        }
    }
}
