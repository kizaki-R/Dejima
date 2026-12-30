// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One of the two modes. */
class ModeCard(val name: String, val needs: String, val text: String, val count: Int, val inUse: Boolean, val selected: Boolean, val select: () -> Unit)

@Composable
fun ModeCards(cards: List<ModeCard>) {
    val style = LocalStyle.current
    if (style == UiStyle.GLASS || style == UiStyle.BLOCKS) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(8.dp)) { cards.forEach { Tile(it) } }
    } else {
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) { cards.forEach { Wide(it) } }
    }
}

@Composable
private fun RowScope.Tile(card: ModeCard) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(26.dp)
    val back = when {
        LocalStyle.current == UiStyle.GLASS -> if (card.selected) p.card else Color.Transparent
        card.selected -> p.ready.back
        else -> p.card
    }
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(back).border(if (card.selected) 2.5.dp else 1.5.dp, if (card.selected) p.accent else p.line, shape)
            .selectable(card.selected, role = Role.RadioButton, onClick = card.select).padding(16.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        Label(card.name, size = 20.sp, weight = FontWeight.ExtraBold)
        Label(card.needs, size = 13.sp, color = p.sub, weight = FontWeight.Medium)
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(5.dp), Alignment.Bottom) {
            Label("${card.count}", size = 30.sp, weight = FontWeight.ExtraBold, line = 34.sp)
            Label(stringResource(R.string.mode_features), Modifier.padding(bottom = 4.dp), 14.sp)
        }
        Label(card.text, size = 13.sp, color = p.sub, line = 19.sp)
        if (card.inUse) InUse()
    }
}

@Composable
private fun ColumnScope.InUse() {
    val p = LocalPalette.current
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        LineIcon("check", size = 15.dp, tint = p.text(Tone.GOOD), weight = 2.6f)
        Label(stringResource(R.string.mode_in_use), size = 13.sp, color = p.text(Tone.GOOD), weight = FontWeight.Bold)
    }
}

@Composable
private fun Wide(card: ModeCard) {
    val p = LocalPalette.current
    val flat = LocalStyle.current.geek
    val shape = RoundedCornerShape(if (flat) 4.dp else 20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(p.card)
            .border(if (card.selected) 2.dp else 1.dp, if (!card.selected) p.edge.copy(alpha = if (flat) 1f else .12f) else if (flat) p.good else p.accent, shape)
            .selectable(card.selected, role = Role.RadioButton, onClick = card.select).padding(16.dp),
        Arrangement.spacedBy(5.dp),
    ) {
        Spread {
            Label(card.name, size = 18.sp, weight = FontWeight.Bold)
            if (card.inUse) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (flat) Lamp(Tone.GOOD)
                Label(stringResource(R.string.mode_in_use), size = 13.sp, weight = FontWeight.Bold, color = p.good)
            }
        }
        Label(card.needs, size = 14.sp, weight = FontWeight.Medium)
        Label(card.text, color = p.sub, line = 21.sp)
        Label("${card.count} ${stringResource(R.string.mode_features)}", size = 13.sp, color = p.sub)
    }
}

/** The look and the brightness together. A tap shows on the whole screen, so the drawings can stay small. */
@Composable
fun ThemeChooser(style: UiStyle, pickStyle: (UiStyle) -> Unit, theme: ThemeChoice, pickTheme: (ThemeChoice) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(14.dp)) {
        val columns = if (windowWidth() >= 600.dp) UiStyle.entries.size else 3
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(10.dp)) {
            UiStyle.entries.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    row.forEach { one -> StyleCard(one, one == style, Modifier.weight(1f)) { pickStyle(one) } }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        Brightness(theme, pickTheme)
    }
}

@Composable
private fun StyleCard(one: UiStyle, on: Boolean, modifier: Modifier, pick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (LocalStyle.current.geek) 4.dp else 14.dp)
    Column(
        modifier.clip(shape).selectable(on, role = Role.RadioButton, onClick = pick).padding(bottom = 4.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(.82f).clip(shape).border(if (on) 2.5.dp else 1.dp, if (on) p.accent else p.line, shape)) {
            scale(size.width / 90f, Offset.Zero) { sketch(one, one.palette(p.dark)) }
        }
        Capped(1.2f) {
            Label(
                stringResource(one.titleRes), size = 13.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium,
                color = if (on) p.link else p.sub, lines = 2, align = TextAlign.Center,
            )
        }
    }
}

/** Follows the phone, light or dark, in one row. */
@Composable
private fun Brightness(theme: ThemeChoice, pick: (ThemeChoice) -> Unit) {
    val p = LocalPalette.current
    val flat = LocalStyle.current.geek
    val outer = if (flat) RoundedCornerShape(4.dp) else Pill
    val inner = if (flat) RoundedCornerShape(2.dp) else Pill
    val icons = LocalDensity.current.fontScale <= 1.25f
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(outer).background(p.fill).padding(3.dp).selectableGroup()) {
        ThemeChoice.entries.forEach { one ->
            val on = one == theme
            val color = if (on) p.onAccent else p.ink
            Row(
                Modifier.weight(if (one == ThemeChoice.SYSTEM) 1.35f else 1f).fillMaxHeight().clip(inner).background(if (on) p.accent else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { pick(one) }.heightIn(min = 42.dp).padding(horizontal = 6.dp),
                Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                if (icons) LineIcon(one.icon, size = 17.dp, tint = color)
                Capped(1.3f) { Label(stringResource(one.titleRes), size = 14.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, color = color, lines = 1) }
            }
        }
    }
}

/** On a sheet of 90 by 160. */
private fun DrawScope.sketch(style: UiStyle, p: Palette) {
    fun bar(x: Float, y: Float, w: Float, h: Float, color: Color, round: Float = h / 2) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(round))
    drawRect(p.back, Offset.Zero, Size(90f, 161f))
    when (style) {
        UiStyle.GLASS -> {
            val wave = Path().apply { moveTo(0f, 66f); cubicTo(30f, 48f, 55f, 80f, 90f, 58f); lineTo(90f, 161f); lineTo(0f, 161f); close() }
            drawPath(wave, p.head)
            drawPath(wave, Color.White.copy(alpha = if (p.dark) .08f else .5f), style = Stroke(1f))
            bar(8f, 12f, 40f, 6f, p.ink)
            listOf(p.islandEnd, p.warnMark, p.islandEnd).forEachIndexed { i, c ->
                drawArc(c, -143f + 36.5f * i, 34f, false, Offset(20f, 36f), Size(50f, 50f), style = Stroke(20f))
            }
            repeat(3) { drawCircle(p.goodMark, 3.5f, Offset(13f, 101f + it * 13)); bar(21f, 99f + it * 13, 46f - 8 * it, 4f, p.ink) }
            bar(8f, 140f, 74f, 14f, p.glass.copy(alpha = .8f))
            bar(10f, 142f, 18f, 10f, p.accent.copy(alpha = .3f))
        }
        UiStyle.LIST -> {
            bar(10f, 11f, 26f, 6f, p.ink)
            bar(6f, 25f, 78f, 42f, p.attention.back, 8f)
            bar(12f, 32f, 9f, 9f, p.warnMark, 3f)
            bar(26f, 34f, 38f, 5f, p.ink)
            bar(48f, 51f, 30f, 10f, p.accent)
            bar(6f, 74f, 78f, 58f, p.card, 8f)
            p.areas.values.take(3).forEachIndexed { i, t ->
                bar(12f, 81f + i * 17, 9f, 9f, t.back, 3f)
                bar(26f, 83f + i * 17, 28f, 4f, p.ink)
                bar(64f, 82f + i * 17, 14f, 8f, p.accent)
                drawCircle(p.onAccent, 2.8f, Offset(74f, 86f + i * 17))
            }
            bar(8f, 140f, 74f, 14f, p.card)
            bar(10f, 142f, 18f, 10f, p.accent.copy(alpha = .3f))
        }
        UiStyle.INSTRUMENT, UiStyle.INSTRUMENT_GLASS -> {
            bar(8f, 11f, 24f, 6f, p.ink, 1f)
            drawLine(p.off, Offset(10f, 27f), Offset(80f, 27f), 1.4f)
            listOf(12f, 34f, 56f, 78f).forEachIndexed { i, x -> drawCircle(if (i == 0) p.goodMark else p.off, 3f, Offset(x, 27f)) }
            listOf(38f, 88f).forEachIndexed { n, y ->
                bar(6f, y, 78f, 44f, p.card, 2f)
                drawRoundRect(p.edge, Offset(6f, y), Size(78f, 44f), CornerRadius(2f), Stroke(.8f))
                drawLine(p.goodMark, Offset(14f, y + 4), Offset(14f, y + 34), 1.4f)
                repeat(2) { i ->
                    drawCircle(if (i + n == 1) p.warnMark else p.goodMark, 3f, Offset(14f, y + 13 + i * 19))
                    bar(22f, y + 11 + i * 19, 30f, 4f, p.ink, 1f)
                    bar(64f, y + 4 + i * 20, 18f, 17f, p.fill, 0f)
                    drawLine(if (i == 0) p.goodMark else p.sub, Offset(73f, y + 17 + i * 20), Offset(if (i == 0) 78f else 68f, y + 9 + i * 20), 3f, StrokeCap.Round)
                }
            }
            if (style == UiStyle.INSTRUMENT) {
                drawRect(p.fill, Offset(0f, 141f), Size(90f, 20f))
                drawRect(p.goodMark, Offset(0f, 141f), Size(18f, 2f))
            } else {
                // The card cuts the sheet off at 110, and this bar is what tells the two apart.
                bar(5f, 86f, 80f, 17f, p.glass.copy(alpha = .8f))
                drawRoundRect(Color.White.copy(alpha = if (p.dark) .45f else .9f), Offset(5f, 86f), Size(80f, 17f), CornerRadius(8.5f), Stroke(1f))
                bar(7f, 88f, 21f, 13f, p.accent.copy(alpha = if (p.dark) .4f else .8f))
                repeat(3) { drawCircle(p.ink, 2f, Offset(38f + it * 17, 94.5f)) }
            }
        }
        UiStyle.BLOCKS -> {
            bar(0f, -12f, 90f, 62f, p.head, 9f)
            bar(8f, 12f, 30f, 6f, p.onHead)
            bar(8f, 37f, 52f, 6f, p.accent)
            drawCircle(p.card, 10f, Offset(74f, 22f))
            drawArc(p.goodMark, -80f, 200f, false, Offset(67f, 15f), Size(14f, 14f), style = Stroke(2.6f, cap = StrokeCap.Round))
            listOf(p.attention, p.done, p.ready).forEachIndexed { i, t ->
                bar(4f, 54f + i * 29, 82f, 27f, t.back, 7f)
                bar(9f, 57f + i * 29, 20f, 3f, t.text)
                bar(7f, 63f + i * 29, 76f, 15f, if (p.dark) p.card else Color.White, 5f)
                drawCircle(t.text.copy(alpha = .4f), 4f, Offset(15f, 70.5f + i * 29))
                bar(23f, 69f + i * 29, 32f, 3.5f, p.ink)
            }
            bar(8f, 142f, 74f, 13f, p.sheet)
            bar(10f, 144f, 18f, 9f, p.accent.copy(alpha = .3f))
        }
    }
}
