// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Deeper than in the brand files, because the pages of the app are tinted and those are made for white. */
private val onLight = listOf(Color(0xFF0F5DB8), Color(0xFF0A66A6), Color(0xFF006F7D))
private val onDark = listOf(Color(0xFFFBFDFC), Color(0xFFF1FAFB), Color(0xFF6FD0EA))

/** The name Dejima as it is drawn. The tail of the j reaches below the line, so it needs more height than text. */
@Composable
fun Wordmark(height: Dp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val colors = if (LocalStyle.current.geek) listOf(p.ink, p.ink) else if (p.dark) onDark else onLight
    Image(
        painterResource(R.drawable.brand_wordmark), "Dejima",
        modifier.height(height).aspectRatio(2863f / 974f).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
            val brush = Brush.verticalGradient(colors)
            onDrawWithContent {
                drawContent()
                drawRect(brush, blendMode = BlendMode.SrcIn)
            }
        },
    )
}

/** Icon and name side by side. */
@Composable
fun Lockup(modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Image(painterResource(R.drawable.brand_icon), null, Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)))
    Wordmark(38.dp)
}
