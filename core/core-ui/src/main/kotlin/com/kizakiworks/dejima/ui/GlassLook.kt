// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import android.graphics.RuntimeShader
import android.icu.text.BreakIterator
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Water behind, a pale panel under everything that is read, and glass for what floats. The check-up is a fan. */
internal object GlassLook : Look {
    @Composable
    override fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) =
        FloatingStage(bar, sheet, 66.dp, 20.dp, { Water() }, { Capsules(top) }, content)

    @Composable
    private fun BoxScope.Capsules(top: TopUi) {
        val p = LocalPalette.current
        StatusShade(p.head, 64.dp)
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 8.dp).widthIn(max = barWidth(top)).fillMaxWidth().padding(horizontal = 16.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            val mode = top.mode
            when {
                top.back != null -> Row(
                    Modifier.weight(1f, false).glass(Pill).clip(Pill).clickable(role = Role.Button, onClickLabel = stringResource(R.string.go_back), onClick = top.back).height(46.dp).padding(start = 12.dp, end = 20.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    LineIcon("back", size = 21.dp, weight = 2.2f)
                    Label(top.title, size = 17.sp, weight = FontWeight.Bold, lines = 1)
                }
                mode != null -> Row(
                    Modifier.glass(Pill).clip(Pill).clickable(onClickLabel = mode.changeLabel, role = Role.Button, onClick = mode.change).height(46.dp).padding(start = 10.dp, end = 15.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Disc(if (mode.ready) Tone.GOOD else Tone.WARN, 25.dp)
                    Label(mode.name, size = 15.sp, weight = FontWeight.Bold, lines = 1)
                    Label(mode.status, size = 13.sp, weight = FontWeight.Medium, color = p.sub, lines = 1)
                }
                else -> Heading(top.title, Modifier.weight(1f).padding(start = 4.dp), 24.sp, weight = FontWeight.Black)
            }
            if (top.refresh != null || top.settings != null || top.filter != null) Row(Modifier.glass(Pill)) {
                top.filter?.let { f ->
                    RoundButton(
                        "filter", stringResource(R.string.filter_label), f.run,
                        if (f.on) Modifier.padding(4.dp).size(38.dp).background(p.accent, Pill) else Modifier, tint = if (f.on) p.onAccent else p.ink,
                    )
                }
                top.refresh?.let { BusyButton(top.busy, it) }
                top.settings?.let { RoundButton("settings", stringResource(R.string.open_settings), it) }
            }
            top.action?.let { act ->
                Box(Modifier.glass(Pill, p.accent.copy(alpha = .86f)).clip(Pill).clickable(enabled = act.enabled, role = Role.Button, onClick = act.run).heightIn(min = 46.dp).padding(horizontal = 20.dp), Alignment.Center) {
                    Label(act.label, size = 15.sp, weight = FontWeight.Bold, color = p.onAccent)
                }
            }
        }
    }

    override fun LazyListScope.checkup(ui: CheckupUi) {
        news(this@GlassLook, ui.news, 24.dp)
        item("head") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(ui.headline, Modifier.fillMaxWidth(), size = 31.sp, weight = FontWeight.Black)
                Capped(1.15f) { Fan(ui.checks) }
                ui.main?.let { act ->
                    Box(
                        Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth().clip(Pill).background(LocalPalette.current.accent.copy(alpha = if (act.enabled) .92f else .5f))
                            .clickable(enabled = act.enabled, role = Role.Button, onClick = act.run).heightIn(min = 54.dp),
                        Alignment.Center,
                    ) { Label(act.label, size = 17.sp, weight = FontWeight.Bold, color = LocalPalette.current.onAccent) }
                }
                (listOfNotNull(ui.mainNote) + ui.notes).forEach {
                    Label(it, Modifier.fillMaxWidth().padding(top = 10.dp), 13.5.sp, color = LocalPalette.current.sub, align = TextAlign.Center)
                }
            }
        }
        item("sections") { Parts((listOf(ui.applied) + ui.sections).map { s -> s.part { Group(it) } }, 32.dp) }
    }

    override fun LazyListScope.tab(ui: TabUi) {
        item("head") {
            Row(Modifier.fillMaxWidth().heightIn(min = 116.dp), Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                    Heading(ui.title, size = 31.sp, weight = FontWeight.Black)
                    Counts(ui.entries).forEach { (tone, text) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Disc(tone, 20.dp)
                            Label(text, size = 14.5.sp, weight = FontWeight.Medium)
                        }
                    }
                }
                MiniFan(ui.entries.map { it.tone })
            }
        }
        item("sections") { Parts(ui.sections.map { s -> s.part { Group(it) } }, 32.dp) }
    }

    @Composable
    override fun Group(section: Section) {
        val p = LocalPalette.current
        Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
            Spread(Modifier.padding(start = 4.dp).heightIn(min = 32.dp)) {
                Heading(section.title, Modifier.weight(1f), 20.sp, weight = FontWeight.ExtraBold)
                section.act?.let { LookButton(it.label, it.run, kind = ButtonKind.LINK, enabled = it.enabled, size = 15.sp) }
            }
            // A note with nothing below it is all there is to say, so it goes on the panel itself.
            val alone = section.entries.isEmpty() && section.facts.isEmpty() && section.body == null
            if (!alone) section.note?.let { Label(it, Modifier.padding(start = 4.dp, top = 2.dp), 13.5.sp, color = p.sub, line = 21.sp) }
            Panel(section, section.note.takeIf { alone })
        }
    }

    /** The waves behind would run through the words without it. */
    @Composable
    private fun Panel(section: Section, only: String?) {
        val p = LocalPalette.current
        val side = Modifier.padding(horizontal = 16.dp)
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(22.dp)).background(p.panel).padding(vertical = 5.dp)) {
            only?.let { Label(it, side.padding(vertical = 9.dp), 15.sp, color = p.sub) }
            section.entries.forEachIndexed { i, e ->
                if (i > 0) Line(Modifier.padding(start = 55.dp, end = 16.dp))
                Row(
                    Modifier.fillMaxWidth().then(if (e.open != null) Modifier.clickable(role = Role.Button, onClick = e.open) else Modifier).heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 9.dp),
                    Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
                ) {
                    if (section.zone == Zone.OTHER && e.tone == Tone.OFF) Box(Modifier.size(26.dp), Alignment.Center) { LineIcon(e.icon, size = 23.dp) } else Disc(e.tone)
                    Column(Modifier.weight(1f)) {
                        Label(e.title, size = 16.5.sp, weight = FontWeight.SemiBold)
                        if (e.status.isNotEmpty()) {
                            Label(e.status, size = 13.5.sp, color = if (e.tone == Tone.WARN) p.warn else p.sub, weight = if (e.tone == Tone.WARN) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                    e.value?.let { Label(it, size = 14.sp, color = p.sub) }
                    if (e.open != null) LineIcon("right", size = 18.dp, tint = p.sub, weight = 2.2f)
                }
            }
            if (section.facts.isNotEmpty()) Column(side.padding(vertical = 6.dp)) { Facts(section.facts) }
            section.body?.let { Column(side.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), content = it) }
        }
    }

    /** The island of the app icon, with one slat for each part of the check-up. */
    @Composable
    private fun Fan(checks: List<Entry>) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), Alignment.TopCenter) {
        val p = LocalPalette.current
        val zoom = (maxWidth / 350.dp).coerceAtMost(1.15f)
        val tones = checks.map { it.tone }
        // A name may be as wide as its slat is where the name stands.
        val wide = (2 * NAME_AT * sin(FAN.spread / checks.size.coerceAtLeast(1) / 2 * PI / 180)).toFloat().coerceAtMost(76f)
        Box(Modifier.size(350.dp * zoom, 184.dp * zoom)) {
            Canvas(Modifier.fillMaxSize()) { scale(size.width / 350f, Offset.Zero) { island(p, tones, FAN, 6f) } }
            checks.forEachIndexed { i, e ->
                val angle = angleOf(i, checks.size, FAN) * PI / 180
                val ink = slatInk(p, e.tone)
                fun at(r: Float) = Pair((FAN.center + r * sin(angle).toFloat()) * zoom, (FAN.pivot - r * cos(angle).toFloat()) * zoom)
                val (x, y) = at(125f)
                val (titleX, titleY) = at(NAME_AT)
                val (markX, markY) = at(94f)
                fun Modifier.around(cx: Float, cy: Float, w: Float, h: Float) = offset((cx - x + (104 - w) / 2 * zoom).dp, (cy - y + (140 - h) / 2 * zoom).dp).size(w.dp * zoom, h.dp * zoom)
                Box(
                    Modifier.offset((x - 52 * zoom).dp, (y - 70 * zoom).dp).size(104.dp * zoom, 140.dp * zoom)
                        .then(if (e.open != null) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = e.open) else Modifier),
                ) {
                    Box(Modifier.around(titleX, titleY, wide, 54f), Alignment.Center) {
                        Text(
                            remember(e.title) { e.title.inWholeWords() }, color = ink, autoSize = TextAutoSize.StepBased(9.sp, 13.sp, .5.sp), fontWeight = FontWeight.Bold,
                            lineHeight = 1.28.em, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    }
                    Column(Modifier.around(markX, markY, 64f, 56f), Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                        SlatMark(e.tone)
                        Label(e.brief(), size = 12.sp, weight = FontWeight.Bold, color = ink, line = 15.sp, lines = 2, align = TextAlign.Center)
                    }
                }
            }
        }
    }

    @Composable
    private fun SlatMark(tone: Tone) {
        val p = LocalPalette.current
        if (tone == Tone.WARN) {
            Box(Modifier.size(22.dp).background(Color(0xFF5E1505), Pill), Alignment.Center) { LineIcon("alert_mark", size = 14.dp, tint = Color(0xFFFFD9CF), weight = 3.2f) }
        } else {
            InColor(p.ink) { Disc(tone, 22.dp) }
        }
    }

    @Composable
    private fun MiniFan(tones: List<Tone>) {
        val p = LocalPalette.current
        if (tones.isEmpty()) return
        val marks = remember { mapOf(Tone.GOOD to "check", Tone.DONE to "check", Tone.WARN to "alert_mark", Tone.LOCKED to "lock").mapValues { PathParser().parsePathString(LineIcons.path(it.value)).toPath() } }
        Canvas(Modifier.size(156.dp, 92.dp)) {
            scale(size.width / 156f, Offset.Zero) {
                island(p, tones, MINI, 3f)
                tones.forEachIndexed { i, tone ->
                    val mark = marks[tone] ?: return@forEachIndexed
                    val angle = angleOf(i, tones.size, MINI) * PI / 180
                    val k = if (tones.size > 6) .5f else .6f
                    translate(MINI.center + 61f * sin(angle).toFloat() - 12 * k, MINI.pivot - 61f * cos(angle).toFloat() - 12 * k) {
                        scale(k, Offset.Zero) { drawPath(mark, slatInk(p, tone), style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                    }
                }
            }
        }
    }
}

/** The inner end of a slat has room for one short word. */
@Composable
private fun Entry.brief() = when (tone) {
    Tone.DONE -> stringResource(R.string.applied_short)
    Tone.WARN -> stringResource(R.string.attention_short)
    else -> short()
}

/** The first part of a status is enough where space is short. */
private fun Entry.short() = status.substringBefore(" · ")

private class FanShape(val center: Float, val pivot: Float, val inner: Float, val outer: Float, val spread: Float, val gap: Float, val round: Float)

private val FAN = FanShape(175f, 203f, 66f, 197f, 126f, 3f, 7f)
private val MINI = FanShape(78f, 88f, 27f, 84f, 118f, 2f, 2.6f)

/** How far from the pivot of the large island the names stand. */
private const val NAME_AT = 153f

private fun angleOf(i: Int, n: Int, f: FanShape) = -f.spread / 2 + f.spread / n * (i + .5f)

private fun slats(n: Int, f: FanShape): List<Path> = List(n) { i ->
    val step = f.spread / n
    val from = -90f - f.spread / 2 + step * i + f.gap / 2
    fun circle(r: Float) = Rect(f.center - r, f.pivot - r, f.center + r, f.pivot + r)
    // The rounded corners come from a thick outline, so the shape itself is smaller by that much on every side.
    val outer = f.outer - f.round
    val inner = f.inner + f.round
    fun trim(r: Float) = (f.round / r * 180 / PI).toFloat()
    Path().apply {
        arcTo(circle(outer), from + trim(outer), step - f.gap - 2 * trim(outer), true)
        arcTo(circle(inner), from + step - f.gap - trim(inner), -(step - f.gap - 2 * trim(inner)), false)
        close()
    }
}

/** A shadow, the slats and, as on the app icon, a line of light along the outer edge. */
private fun DrawScope.island(p: Palette, tones: List<Tone>, f: FanShape, depth: Float) {
    val slats = slats(tones.size, f)
    val jelly = Brush.verticalGradient(listOf(p.islandTop, p.islandEnd), f.pivot - f.outer, f.pivot - f.inner / 2)
    val shade = SolidColor(if (p.dark) Color(0xFF00080E) else Color(0xFF0B4A60))
    see(if (p.dark) .4f else .15f) { translate(0f, depth) { slats.forEach { rounded(it, shade, f.round) } } }
    val off = tones.indices.filter { tones[it] == Tone.OFF || tones[it] == Tone.LOCKED }
    if (off.isNotEmpty()) see(p.islandOff.alpha) { off.forEach { rounded(slats[it], SolidColor(p.islandOff.copy(alpha = 1f)), f.round) } }
    val light = Color.White.copy(alpha = if (p.dark) .4f else .8f)
    val r = f.outer - f.round * .72f
    tones.forEachIndexed { i, tone ->
        if (i in off) return@forEachIndexed
        rounded(slats[i], if (tone == Tone.WARN) SolidColor(p.warnMark) else jelly, f.round)
        val step = f.spread / tones.size
        val inset = step * .19f
        drawArc(
            light, -90f - f.spread / 2 + step * i + inset, step - 2 * inset, false,
            Offset(f.center - r, f.pivot - r), Size(2 * r, 2 * r), style = Stroke(if (f === FAN) 2.6f else 1.6f, cap = StrokeCap.Round),
        )
    }
}

/** Draws [what] as one see-through layer. Fill and outline overlap, which would show twice otherwise. */
private fun DrawScope.see(alpha: Float, what: DrawScope.() -> Unit) {
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, 400f, 300f), Paint().apply { this.alpha = alpha })
    what()
    canvas.restore()
}

private fun DrawScope.rounded(path: Path, brush: Brush, round: Float) {
    drawPath(path, brush, style = Fill)
    drawPath(path, brush, style = Stroke(2 * round, join = StrokeJoin.Round))
}

private fun slatInk(p: Palette, tone: Tone) = if (tone == Tone.WARN) p.attention.text else p.ink

/** Android breaks Chinese lines between any two characters. This holds the characters of a word together. */
private fun String.inWholeWords(): String {
    val words = BreakIterator.getWordInstance()
    words.setText(this)
    return buildString {
        this@inWholeWords.forEachIndexed { i, char ->
            if (i > 0 && Character.isIdeographic(char.code) && !words.isBoundary(i)) append('\u2060')
            append(char)
        }
    }
}

@Composable
internal fun BusyButton(busy: Boolean, refresh: () -> Unit) {
    if (busy) {
        Box(Modifier.size(46.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), LocalPalette.current.ink, 2.2.dp) }
    } else {
        RoundButton("refresh", stringResource(R.string.check_again), refresh)
    }
}

/** How many lines there are of each kind, in words. */
@Composable
internal fun Counts(entries: List<Entry>): List<Pair<Tone, String>> = buildList {
    fun count(vararg tones: Tone) = entries.count { it.tone in tones }
    count(Tone.WARN).let { if (it > 0) add(Tone.WARN to stringResource(R.string.count_warn, it)) }
    count(Tone.GOOD, Tone.DONE).let { if (it > 0) add(Tone.GOOD to stringResource(R.string.count_good, it)) }
    count(Tone.OFF).let { if (it > 0) add(Tone.OFF to stringResource(R.string.count_off, it)) }
    count(Tone.LOCKED).let { if (it > 0) add(Tone.LOCKED to stringResource(R.string.count_locked, it)) }
}

/** Shallow water seen from above. It does not move, so it is drawn once and kept. */
@Composable
private fun Water() {
    val p = LocalPalette.current
    val density = LocalDensity.current.density
    Box(
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val bands = if (p.dark) {
                listOf(Color(0xFF041A24), Color(0xFF06222E), Color(0xFF082C3A), Color(0xFF0B3747), Color(0xFF0F4456))
            } else {
                listOf(Color(0xFF4DA8BB), Color(0xFF66B8C7), Color(0xFF84CAD4), Color(0xFFA6DCE1), Color(0xFFC9EEEE))
            }
            val shapes = listOf(.08f, .16f, .3f, .46f).mapIndexed { i, at ->
                Path().apply {
                    val y = size.height * at
                    val swing = (34 + 14 * i) * density
                    moveTo(0f, y + swing * .4f)
                    cubicTo(size.width * .3f, y - swing, size.width * .55f, y + swing, size.width, y - swing * .5f)
                    lineTo(size.width, size.height * (.74f + .07f * i))
                    cubicTo(size.width * .6f, size.height * (.7f + .07f * i), size.width * .35f, size.height * (.82f + .06f * i), 0f, size.height * (.76f + .07f * i))
                    close()
                }
            }
            val ripples = if (Build.VERSION.SDK_INT >= 33) Ripples.brush(size.width, density, if (p.dark) .12f else .34f) else null
            onDrawBehind {
                drawRect(bands[if (p.dark) 1 else 2])
                shapes.forEachIndexed { i, path ->
                    drawPath(path, bands[if (p.dark) (i + 1).coerceAtMost(3) else (i + 2).coerceAtMost(4)])
                    drawPath(path, Color.White.copy(alpha = if (p.dark) .05f else .35f), style = Stroke(1.2f * density))
                }
                ripples?.let { drawRect(it) }
            }
        },
    )
}

@RequiresApi(33)
private object Ripples {
    /** Light on the bottom of a pool: the borders between the cells around scattered points. */
    private const val SOURCE = """
uniform float cell;
uniform float strength;
float2 spot(float2 p) {
    float2 q = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
    return fract(sin(q) * 43758.5453);
}
half4 main(float2 at) {
    float2 p = at / cell;
    p += 0.18 * float2(sin(p.y * 2.3 + 1.0), sin(p.x * 1.9));
    float2 base = floor(p);
    float near = 9.0;
    float next = 9.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            float2 c = base + float2(float(x), float(y));
            float d = distance(p, c + 0.12 + 0.76 * spot(c));
            if (d < near) { next = near; near = d; } else if (d < next) { next = d; }
        }
    }
    float gap = next - near;
    float line = (1.0 - smoothstep(0.0, 0.075, gap)) * (0.45 + 0.55 * smoothstep(0.2, 0.75, near));
    return half4(half(line * strength));
}"""

    fun brush(width: Float, density: Float, strength: Float) = ShaderBrush(
        RuntimeShader(SOURCE).apply {
            setFloatUniform("cell", (96 * density).coerceAtMost(width / 3))
            setFloatUniform("strength", strength)
        },
    )
}
