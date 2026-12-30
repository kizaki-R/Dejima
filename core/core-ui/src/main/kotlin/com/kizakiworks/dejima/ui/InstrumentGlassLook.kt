// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** The racks of the instrument, passing under a head, a bar and a sheet of glass. */
internal object InstrumentGlassLook : Look by InstrumentLook {
    @Composable
    override fun Stage(top: TopUi, bar: BarUi?, sheet: SheetUi?, content: @Composable (PaddingValues) -> Unit) {
        // The head grows with the font and differs between tabs. Measured beforehand, the first row starts right under it without a jump.
        SubcomposeLayout { constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val space = subcompose("ruler") { Box(Modifier.clearAndSetSemantics {}) { InstrumentLook.Head(top, 0.dp) } }.maxOf { it.measure(loose).height }.toDp()
            val stage = subcompose("stage") { FloatingStage(bar, sheet, space, 16.dp, {}, { Head(top) }, content) }.map { it.measure(constraints) }
            layout(constraints.maxWidth, constraints.maxHeight) { stage.forEach { it.place(0, 0) } }
        }
    }

    @Composable
    private fun Head(top: TopUi) {
        val p = LocalPalette.current
        // The blur fades out at the edges of the screen. Without a ground, sharp words would show behind the clock.
        // And without the gesture, a tap between the buttons would reach the row behind the glass.
        Box(Modifier.fillMaxWidth().background(p.back).pane(RectangleShape, p.head, 20.dp).pointerInput(Unit) { detectTapGestures { } }) {
            OnGlass { InstrumentLook.Head(top, WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()) }
        }
    }
}
