package com.kizakiworks.dejima.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import io.github.kizaki_r.liquidglass.LiquidGlassDefaults
import io.github.kizaki_r.liquidglass.LiquidGlassScaffold
import io.github.kizaki_r.liquidglass.LiquidGlassTab
import io.github.kizaki_r.liquidglass.LiquidGlassTabBar
import io.github.kizaki_r.liquidglass.LocalLiquidGlassBackdrop

internal val BAR_HEIGHT = 58.dp
private val SHEET_FOOT = 14.dp

@Composable
internal fun Modifier.glass(shape: Shape, tint: Color = LocalPalette.current.glass, blur: Dp = 10.dp, bend: Dp = 14.dp): Modifier {
    val edge = LocalPalette.current.edge
    val light = Color.White.copy(alpha = if (LocalPalette.current.dark) .22f else .75f)
    return pane(shape, tint, blur, bend).border(.7.dp, edge, shape).border(1.2.dp, Brush.verticalGradient(listOf(light, light.copy(alpha = light.alpha * .25f))), shape)
}

/** Glass without a rim. Before Android 12 there is no blur, so it is simply less see-through. */
@Composable
internal fun Modifier.pane(shape: Shape, tint: Color, blur: Dp, bend: Dp = 0.dp): Modifier {
    val backdrop = LocalLiquidGlassBackdrop.current
    if (backdrop == null || Build.VERSION.SDK_INT < 31) return background(tint.copy(alpha = .97f), shape)
    return drawBackdrop(
        backdrop, { shape },
        effects = {
            colorControls(saturation = 1.6f)
            blur(blur.toPx())
            if (bend > 0.dp) lens(bend.toPx(), bend.toPx())
        },
        highlight = null,
        onDrawSurface = { drawRect(tint) },
    )
}

/** Whether something stands on glass and not on the page. */
internal val LocalPane = staticCompositionLocalOf { false }

@Composable
internal fun OnGlass(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val palette = remember(p) { p.copy(sub = p.onGlass) }
    CompositionLocalProvider(LocalPalette provides palette, LocalPane provides true, content = content)
}

/** The frame shared by the looks whose controls float over the content. */
@Composable
internal fun FloatingStage(
    bar: BarUi?, sheet: SheetUi?, topSpace: Dp, side: Dp, background: @Composable BoxScope.() -> Unit,
    top: @Composable BoxScope.() -> Unit, content: @Composable (PaddingValues) -> Unit,
) {
    val p = LocalPalette.current
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    LiquidGlassScaffold(
        Modifier.fillMaxSize(),
        bar = {
            Box(Modifier.fillMaxWidth().then(if (sheet != null) Modifier.clearAndSetSemantics {} else Modifier)) { top() }
            AnimatedVisibility(
                bar != null && sheet == null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it * 2 }, exit = slideOutVertically { it * 2 },
            ) { bar?.let { GlassBar(it) } }
            SheetHost(sheet)
        },
    ) {
        Box(Modifier.fillMaxSize().background(p.back).then(if (sheet != null) Modifier.clearAndSetSemantics {} else Modifier)) {
            background()
            content(
                PaddingValues(side, insets.calculateTopPadding() + topSpace, side, insets.calculateBottomPadding() + if (bar != null) BAR_HEIGHT + 32.dp else 28.dp),
            )
        }
    }
}

@Composable
private fun GlassBar(bar: BarUi) {
    val p = LocalPalette.current
    val base = LiquidGlassDefaults.clearStyle(p.dark)
    LiquidGlassTabBar(
        selectedIndex = bar.selected, onTabSelected = bar.select, tabsCount = bar.items.size, darkTheme = p.dark,
        // The pill lies over the tab it marks, and in the light theme only the ink stays readable under it.
        accentColor = if (LocalStyle.current == UiStyle.INSTRUMENT_GLASS && p.dark) p.link else p.ink,
        style = base.copy(
            metrics = base.metrics.copy(barHeight = BAR_HEIGHT, pillHeight = 50.dp),
            panel = base.panel.copy(blur = 7.dp, saturation = 1.7f),
            colors = base.colors.copy(panelColor = p.glass, restingPillColor = p.pill),
        ),
        modifier = Modifier.padding(WindowInsets.safeDrawing.asPaddingValues().let { PaddingValues(bottom = it.calculateBottomPadding()) })
            .padding(horizontal = 18.dp, vertical = 8.dp).widthIn(max = 460.dp),
    ) {
        bar.items.forEachIndexed { i, item ->
            LiquidGlassTab({ bar.select(i) }) { OnGlass { BarLabel(item, i == bar.selected) } }
        }
    }
}

@Composable
internal fun BarLabel(item: BarItem, selected: Boolean) {
    val p = LocalPalette.current
    Box {
        LineIcon(item.icon, size = 23.dp, tint = if (selected) p.ink else p.sub, weight = if (selected) 2.1f else 1.8f)
        // The glass lens draws the tab under it in one colour, which would leave only a blot.
        if (item.alerts > 0 && (!selected || LocalStyle.current == UiStyle.INSTRUMENT)) Badge(item.alerts, Modifier.align(Alignment.TopEnd).offset(9.dp, (-5).dp))
    }
    val waiting = if (item.alerts > 0) stringResource(R.string.bar_alerts, item.title, item.alerts) else item.title
    Capped(1.2f) {
        Label(
            item.title, Modifier.semantics { contentDescription = waiting }, 11.sp, if (selected) FontWeight.Bold else FontWeight.Medium,
            if (selected) p.ink else p.sub, line = 14.sp, lines = 1,
        )
    }
}

/** Shows the sheet above everything and keeps the last one while it slides out. */
@Composable
internal fun BoxScope.SheetHost(sheet: SheetUi?) {
    val p = LocalPalette.current
    var last by remember { mutableStateOf(sheet) }
    SideEffect { if (sheet != null) last = sheet }
    val shown = sheet ?: last
    val close = stringResource(R.string.sheet_close)
    AnimatedVisibility(sheet != null, Modifier.matchParentSize(), fadeIn(), fadeOut()) {
        Box(Modifier.fillMaxSize().background(p.scrim).clickable(null, null, onClickLabel = close) { sheet?.close?.invoke() })
    }
    AnimatedVisibility(
        sheet != null, Modifier.align(Alignment.BottomCenter), slideInVertically(tween(280)) { it }, slideOutVertically(tween(220)) { it },
    ) { shown?.let { OnGlass { SheetPanel(it) } } }
}

@Composable
private fun SheetPanel(ui: SheetUi) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val flat = style == UiStyle.INSTRUMENT
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } - insets.calculateTopPadding() - 24.dp
    val shape = RoundedCornerShape(if (style == UiStyle.GLASS) 36.dp else 28.dp)
    val frame = if (flat) {
        Modifier.background(p.sheet)
    } else {
        Modifier.padding(start = 8.dp, end = 8.dp, bottom = insets.calculateBottomPadding() + 8.dp).glass(shape, p.sheet, 24.dp, 18.dp)
    }
    Column(
        Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth().heightIn(max = height).then(frame).pointerInput(Unit) { detectTapGestures { } }
            .semantics { paneTitle = ui.title },
    ) {
        if (flat) Box(Modifier.fillMaxWidth().height(3.dp).background(p.goodMark))
        SheetHead(ui)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { ui.body(this) }
        if (ui.cancel != null || ui.confirm != null) {
            if (style != UiStyle.GLASS && style != UiStyle.INSTRUMENT_GLASS) Line()
            val round = if (flat) RoundedCornerShape(4.dp) else Pill
            Row(
                Modifier.padding(horizontal = 14.dp).padding(top = SHEET_FOOT, bottom = if (flat) insets.calculateBottomPadding() + SHEET_FOOT else SHEET_FOOT),
                Arrangement.spacedBy(10.dp),
            ) {
                ui.cancel?.let { LookButton(it.label, it.run, Modifier.weight(1f), enabled = it.enabled, height = 50.dp, size = 16.sp, shape = round) }
                ui.confirm?.let { LookButton(it.label, it.run, Modifier.weight(1.7f), ButtonKind.MAIN, it.enabled, 50.dp, 16.sp, round) }
            }
        } else if (flat) {
            Box(Modifier.height(insets.calculateBottomPadding()))
        }
    }
}

@Composable
private fun SheetHead(ui: SheetUi) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = if (style == UiStyle.INSTRUMENT) 12.dp else 18.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (ui.icon != null && (style == UiStyle.LIST || style == UiStyle.BLOCKS)) {
            Box(
                Modifier.size(42.dp).background(p.soft, if (style == UiStyle.LIST) RoundedCornerShape(12.dp) else CircleShape), Alignment.Center,
            ) { LineIcon(ui.icon, size = 22.dp, tint = p.link, weight = 2f) }
        }
        Column(Modifier.weight(1f)) {
            val status = ui.status?.let<String, @Composable () -> Unit> {
                {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (style.geek) Lamp(ui.tone) else if (style == UiStyle.GLASS) Disc(ui.tone, 20.dp)
                        Label(it, size = 14.sp, weight = FontWeight.Medium, color = p.text(ui.tone))
                    }
                }
            }
            if (style.geek) status?.invoke()
            Heading(ui.title, size = if (style == UiStyle.GLASS) 22.sp else 19.sp, weight = FontWeight.ExtraBold)
            if (!style.geek) status?.invoke()
        }
        RoundButton("close", stringResource(R.string.sheet_close), ui.close, if (style == UiStyle.GLASS) Modifier.background(p.fill, CircleShape) else Modifier)
    }
}

/** Keeps the clock readable when content scrolls under it. A [title] without glass of its own needs a firm ground. */
@Composable
internal fun BoxScope.StatusShade(color: Color, extra: Dp = 14.dp, title: Boolean = false) {
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + extra)
            .background(Brush.verticalGradient(0f to color, (if (title) .86f else .5f) to if (title) color else color.copy(alpha = .9f), 1f to color.copy(alpha = 0f))),
    )
}
