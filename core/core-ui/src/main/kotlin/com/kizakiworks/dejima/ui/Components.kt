// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SupportLevel

/** Wider screens keep a readable column in the middle. */
internal val MAX_WIDTH = 640.dp

/** Room for two columns, as on a tablet or an unfolded phone. */
@Composable
internal fun isWide() = windowWidth() >= 840.dp

@Composable
internal fun windowWidth() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

@Composable
private fun pageWidth() = if (isWide()) 1080.dp else MAX_WIDTH

/** The controls at the top line up with the page under them. */
@Composable
internal fun barWidth(top: TopUi) = if (top.mode != null) pageWidth() else MAX_WIDTH

/** Something that stands on its own on a page. The [weight] is roughly its height. */
internal class Part(val key: String, val weight: Int, val content: @Composable () -> Unit)

internal fun Section.part(content: @Composable (Section) -> Unit) = Part(key, 1 + entries.size + (facts.size + 1) / 2 + if (body != null) 2 else 0) { content(this) }

/** Below each other, or in two columns where there is room. */
@Composable
internal fun Parts(parts: List<Part>, gap: Dp = 20.dp) {
    if (!isWide() || parts.size < 2) {
        Column { parts.forEach { key(it.key) { it.content() } } }
        return
    }
    val columns = List(2) { mutableListOf<Part>() }
    parts.forEach { part -> columns.minBy { c -> c.sumOf { it.weight } }.add(part) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
        columns.forEach { column -> Column(Modifier.weight(1f)) { column.forEach { key(it.key) { it.content() } } } }
    }
}

internal val Pill = RoundedCornerShape(percent = 50)

@Composable
fun healthLabel(state: HealthState): String = stringResource(
    when (state) {
        HealthState.HEALTHY -> R.string.health_healthy
        HealthState.WARNING -> R.string.health_warning
        HealthState.CRITICAL -> R.string.health_critical
        HealthState.UNKNOWN -> R.string.health_unknown
        HealthState.UNSUPPORTED -> R.string.health_unsupported
        HealthState.NOT_NEEDED -> R.string.health_not_needed
    },
)

@Composable
fun supportLabel(level: SupportLevel): String = stringResource(
    when (level) {
        SupportLevel.VERIFIED -> R.string.support_verified
        SupportLevel.STANDARD -> R.string.support_standard
        SupportLevel.POSSIBLE -> R.string.support_possible
        SupportLevel.UNSUPPORTED -> R.string.support_unsupported
        SupportLevel.NOT_NEEDED -> R.string.support_not_needed
    },
)

@Composable
fun riskLabel(risk: Risk): String = stringResource(
    when (risk) {
        Risk.LOW -> R.string.risk_low
        Risk.MEDIUM -> R.string.risk_medium
        Risk.HIGH -> R.string.risk_high
    },
)

/** What a missing access is called when the user is told about it. */
@Composable
fun missingLabel(capability: Capability): String = stringResource(
    when (capability) {
        Capability.APP, Capability.SECURE_SETTINGS, Capability.SHELL -> R.string.cap_shell
        Capability.ROOT -> R.string.cap_root
        Capability.BOOT_MODULE -> R.string.cap_boot_module
        Capability.HOOK_SYSTEM -> R.string.cap_hook
    },
)

/** Lets the pages use the current look without knowing which one it is. */
@Composable
fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) =
    LocalStyle.current.look.Stage(top, bar, sheet, content)

@Composable
fun CheckupList(ui: CheckupUi, padding: PaddingValues, state: LazyListState = rememberLazyListState()) {
    val look = LocalStyle.current.look
    // The news may come in late. The list would then keep its place and leave them above the screen.
    LaunchedEffect(ui.news != null) {
        if (ui.news != null && state.firstVisibleItemIndex <= 1 && state.firstVisibleItemScrollOffset == 0) state.scrollToItem(0)
    }
    PageList(padding, state, pageWidth()) { with(look) { checkup(ui) } }
}

internal fun LazyListScope.news(look: Look, section: Section?, space: Dp) {
    if (section != null) item("news") { Box(Modifier.padding(bottom = space)) { look.Group(section) } }
}

@Composable
fun TabList(ui: TabUi, padding: PaddingValues, state: LazyListState = rememberLazyListState()) {
    val look = LocalStyle.current.look
    PageList(padding, state, pageWidth()) { with(look) { tab(ui) } }
}

@Composable
fun PageList(padding: PaddingValues, state: LazyListState = rememberLazyListState(), width: Dp = MAX_WIDTH, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = width).fillMaxWidth(), state, padding, content = content)
    }
}

@Composable
fun Group(section: Section) = LocalStyle.current.look.Group(section)

@Composable
internal fun Label(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp, weight: FontWeight = FontWeight.Normal, color: Color = LocalContentColor.current,
    line: TextUnit = size * 1.42f, lines: Int = Int.MAX_VALUE, align: TextAlign? = null, mono: Boolean = false,
) = Text(
    text, modifier, color, fontSize = size, fontWeight = weight, lineHeight = line, maxLines = lines, overflow = TextOverflow.Ellipsis,
    textAlign = align, fontFamily = if (mono) FontFamily.Monospace else null,
)

/** Text in a place that cannot grow follows the font size of the phone only up to [most]. */
@Composable
internal fun Capped(most: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(most)), content = content)
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = LocalContentColor.current, weight: FontWeight = FontWeight.Bold) =
    Label(text, modifier.semantics { heading() }, size, weight, color, line = size * 1.3f)

@Composable
fun SmallTitle(text: String) = Heading(text, size = 15.sp)

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) = Label(text, modifier, 14.sp, color = LocalPalette.current.sub, line = 21.sp)

@Composable
fun CodeText(text: String, modifier: Modifier = Modifier) = Label(text, modifier, 13.sp, line = 20.sp, mono = true)

enum class ButtonKind { MAIN, NORMAL, LINK }

private val instrument @Composable get() = LocalStyle.current.geek

@Composable
fun LookButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.NORMAL, enabled: Boolean = true,
    height: Dp = 44.dp, size: TextUnit = 14.sp, shape: Shape = if (instrument) RoundedCornerShape(4.dp) else Pill,
) {
    val p = LocalPalette.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, label = "press")
    val back = when (kind) {
        ButtonKind.MAIN -> p.accent
        ButtonKind.NORMAL -> p.fill
        ButtonKind.LINK -> Color.Transparent
    }
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.alpha(if (enabled) 1f else .5f).clip(shape).background(back)
            .then(if (instrument && kind != ButtonKind.LINK) Modifier.border(1.dp, if (kind == ButtonKind.MAIN) p.accent else p.edge, shape) else Modifier)
            .clickable(touch, ripple(), enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = height).defaultMinSize(minWidth = 48.dp).padding(horizontal = if (kind == ButtonKind.LINK) 8.dp else 18.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        Label(
            text, size = size, weight = FontWeight.Bold, align = TextAlign.Center,
            color = when (kind) {
                ButtonKind.MAIN -> p.onAccent
                ButtonKind.NORMAL -> p.ink
                ButtonKind.LINK -> p.link
            },
        )
    }
}

@Composable
internal fun RoundButton(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = LocalContentColor.current) {
    Box(
        modifier.size(46.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else .45f),
        Alignment.Center,
    ) { LineIcon(icon, size = 22.dp, tint = tint, weight = 2f, label = label) }
}

@Composable
fun Actions(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun block(): Modifier {
    val p = LocalPalette.current
    return when (LocalStyle.current) {
        UiStyle.INSTRUMENT -> Modifier.clip(RoundedCornerShape(3.dp)).background(p.inset)
        UiStyle.INSTRUMENT_GLASS -> RoundedCornerShape(if (LocalPane.current) 10.dp else 3.dp).let { shape ->
            Modifier.clip(shape).background(p.inset).then(if (LocalPane.current) Modifier.border(1.dp, p.edge, shape) else Modifier)
        }
        UiStyle.GLASS -> Modifier.clip(RoundedCornerShape(20.dp)).background(p.inset)
        else -> Modifier.clip(RoundedCornerShape(18.dp)).background(if (p.dark) p.inset else p.card)
    }
}

/** What the user should know before going on. */
@Composable
fun Notice(text: String, serious: Boolean = true) {
    val p = LocalPalette.current
    val plain = instrument || !serious
    Row(
        Modifier.fillMaxWidth().then(if (plain) block() else Modifier.clip(RoundedCornerShape(18.dp)).background(p.attention.back)).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val color = if (serious) p.attention.text else p.sub
        LineIcon("triangle", size = 21.dp, tint = color, weight = 2f)
        Label(text, Modifier.weight(1f), 14.sp, color = if (serious && !instrument && LocalStyle.current != UiStyle.GLASS) p.ink else color, line = 21.sp)
    }
}

/** The commands or changes, one after the other. */
@Composable
fun Steps(steps: List<Pair<String, Boolean>>) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().then(block()).padding(horizontal = 14.dp)) {
        steps.forEachIndexed { i, (text, code) ->
            if (i > 0) Line()
            Row(Modifier.padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(22.dp).background(p.fill, if (instrument) RoundedCornerShape(2.dp) else CircleShape), Alignment.Center) {
                    Label("${i + 1}", size = 12.sp, weight = FontWeight.Bold, line = 14.sp)
                }
                Label(text, Modifier.weight(1f), if (code) 13.sp else 14.sp, line = 20.sp, mono = code)
            }
        }
    }
}

@Composable
fun Facts(facts: List<Fact>, boxed: Boolean = false) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().then(if (boxed || instrument) block().padding(horizontal = 14.dp, vertical = 5.dp) else Modifier)) {
        facts.forEach {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Label(it.label, Modifier.weight(.36f), color = p.sub)
                Label(it.value, Modifier.weight(.64f), color = if (it.tone == Tone.WARN) p.warn else p.ink, weight = if (it.tone == Tone.WARN) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

class Option(val label: String, val selected: Boolean, val pick: () -> Unit)

/** One of several. Glass lists them, the others lay them out side by side. */
@Composable
fun Options(title: String?, options: List<Option>, enabled: Boolean) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        title?.let { Label(it, size = 14.sp, weight = FontWeight.Bold) }
        if (LocalStyle.current == UiStyle.GLASS) {
            Column(Modifier.selectableGroup()) {
                options.forEachIndexed { i, o ->
                    if (i > 0) Line(Modifier.padding(start = 36.dp))
                    Row(
                        Modifier.fillMaxWidth().selectable(o.selected, enabled = enabled, role = Role.RadioButton, onClick = o.pick).heightIn(min = 48.dp).padding(vertical = 6.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Dot(o.selected)
                        Label(o.label, Modifier.weight(1f), 15.sp, if (o.selected) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
            return
        }
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            options.forEach { o ->
                val shape: Shape = when (LocalStyle.current) {
                    UiStyle.INSTRUMENT, UiStyle.INSTRUMENT_GLASS -> RoundedCornerShape(4.dp)
                    UiStyle.LIST -> RoundedCornerShape(12.dp)
                    else -> Pill
                }
                val back = when {
                    instrument -> if (o.selected) p.accent else p.card
                    o.selected -> p.soft
                    else -> if (p.dark) p.inset else p.card
                }
                Row(
                    Modifier.clip(shape).background(back).border(if (o.selected) 1.5.dp else 1.dp, if (o.selected) p.accent else p.line, shape)
                        .selectable(o.selected, enabled = enabled, role = Role.RadioButton, onClick = o.pick).heightIn(min = 44.dp).padding(horizontal = 15.dp, vertical = 8.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    val color = if (!o.selected) p.ink else if (instrument) p.onAccent else p.link
                    Label(o.label, size = 14.sp, weight = if (o.selected) FontWeight.Bold else FontWeight.Medium, color = color)
                    if (o.selected && LocalStyle.current == UiStyle.LIST) LineIcon("check", size = 17.dp, tint = color, weight = 2.4f)
                }
            }
        }
    }
}

@Composable
private fun Dot(on: Boolean) {
    val p = LocalPalette.current
    Box(
        Modifier.size(24.dp).then(if (on) Modifier.background(p.accent, CircleShape) else Modifier.border(2.dp, p.off, CircleShape)), Alignment.Center,
    ) { if (on) LineIcon("check", size = 15.dp, tint = p.onAccent, weight = 3.2f) }
}

/** A line that is ticked or not. */
@Composable
fun CheckLine(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, trailing: String? = null, careful: Boolean = false, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).alpha(if (enabled) 1f else .5f)
            .heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(if (instrument) 2.dp else 7.dp)
        Box(
            Modifier.size(23.dp).then(if (checked) Modifier.background(p.accent, shape) else Modifier.border(2.dp, p.off, shape)), Alignment.Center,
        ) { if (checked) LineIcon("check", size = 16.dp, tint = p.onAccent, weight = 3f) }
        Column(Modifier.weight(1f)) {
            Label(title, size = 16.sp, weight = FontWeight.Medium)
            subtitle?.let { Label(it, size = 13.sp, color = p.sub, mono = true) }
        }
        trailing?.let { Label(it, size = 13.sp, color = if (careful) p.warn else p.sub, weight = FontWeight.SemiBold) }
    }
}

@Composable
internal fun Line(modifier: Modifier = Modifier, color: Color = LocalPalette.current.line) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

@Composable
internal fun Toggle(flip: Flip, title: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val at by animateFloatAsState(if (flip.on) 1f else 0f, label = "switch")
    Box(
        modifier.size(66.dp, 52.dp).toggleable(flip.on, enabled = flip.enabled, role = Role.Switch) { flip.run() }.semantics { contentDescription = title }
            .alpha(if (flip.enabled) 1f else .5f),
        Alignment.Center,
    ) {
        Box(Modifier.size(48.dp, 28.dp).background(if (flip.on) p.accent else p.off, Pill)) {
            Box(Modifier.offset(x = 4.dp + 20.dp * at, y = 4.dp).size(20.dp).background(if (flip.on) p.onAccent else Color.White, CircleShape))
        }
    }
}

/** The status mark of the glass look: a filled circle with a sign in it. */
/** How the opened item is doing, on a band of its own so that no title can crowd it. */
@Composable
fun StatusBand(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val back = when (tone) {
        Tone.GOOD, Tone.DONE -> p.goodMark.copy(alpha = .2f)
        Tone.WARN -> if (instrument) p.warnMark.copy(alpha = .2f) else p.attention.back
        Tone.OFF, Tone.LOCKED -> p.fill
    }
    Row(
        modifier.fillMaxWidth().background(back, RoundedCornerShape(if (!instrument) 14.dp else if (LocalPane.current) 10.dp else 4.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
    ) {
        // An empty square would look like something to tick.
        Disc(tone, shape = if (instrument && tone != Tone.OFF) RoundedCornerShape(4.dp) else CircleShape)
        Label(text, Modifier.weight(1f), 16.sp, FontWeight.Bold, if (tone == Tone.WARN && !instrument) p.attention.text else p.text(tone), line = 23.sp)
    }
}

@Composable
internal fun Disc(tone: Tone, size: Dp = 26.dp, shape: Shape = CircleShape) {
    val p = LocalPalette.current
    val (back, front, icon) = when (tone) {
        Tone.GOOD, Tone.DONE -> Triple(p.goodMark, p.onGood, "check")
        Tone.WARN -> Triple(p.warnMark, p.onWarn, "alert_mark")
        Tone.LOCKED -> Triple(p.fill, p.sub, "lock")
        Tone.OFF -> Triple(Color.Transparent, Color.Transparent, null)
    }
    Box(
        Modifier.size(size).then(if (icon == null) Modifier.border(2.dp, p.off, shape) else Modifier.background(back, shape)), Alignment.Center,
    ) { icon?.let { LineIcon(it, size = size * .6f, tint = front, weight = if (tone == Tone.LOCKED) 2.2f else 3f) } }
}

@Composable
internal fun Badge(count: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val shape = if (instrument) RoundedCornerShape(2.dp) else CircleShape
    Box(modifier.defaultMinSize(16.dp, 16.dp).background(p.warnMark, shape).padding(horizontal = 4.dp), Alignment.Center) {
        Label("$count", Modifier.clearAndSetSemantics {}, 11.sp, FontWeight.Bold, p.onWarn, line = 16.sp)
    }
}

@Composable
internal fun Spread(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically, content)

@Composable
internal fun InColor(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)
