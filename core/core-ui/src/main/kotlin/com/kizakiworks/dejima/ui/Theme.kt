// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** The user picks one in the settings. The names are stored, so they must stay. */
enum class UiStyle(val titleRes: Int, val brightness: ThemeChoice = ThemeChoice.LIGHT) {
    GLASS(R.string.style_glass),
    LIST(R.string.style_list),
    INSTRUMENT(R.string.style_instrument, ThemeChoice.DARK),
    INSTRUMENT_GLASS(R.string.style_instrument_glass, ThemeChoice.DARK),
    BLOCKS(R.string.style_blocks);

    /** Racks, lamps and square corners, with or without glass over them. */
    val geek: Boolean get() = this == INSTRUMENT || this == INSTRUMENT_GLASS

    fun palette(dark: Boolean): Palette = when (this) {
        GLASS -> if (dark) GlassDark else GlassLight
        LIST -> if (dark) ListDark else ListLight
        INSTRUMENT -> if (dark) InstrumentDark else InstrumentLight
        INSTRUMENT_GLASS -> if (dark) InstrumentGlassDark else InstrumentGlassLight
        BLOCKS -> if (dark) BlocksDark else BlocksLight
    }

    internal val look: Look
        get() = when (this) {
            GLASS -> GlassLook
            LIST -> ListLook
            INSTRUMENT -> InstrumentLook
            INSTRUMENT_GLASS -> InstrumentGlassLook
            BLOCKS -> BlocksLook
        }

    companion object {
        fun of(name: String?): UiStyle = entries.firstOrNull { it.name == name } ?: GLASS
    }
}

enum class ThemeChoice(val titleRes: Int, internal val icon: String) {
    SYSTEM(R.string.theme_system, "tab_system"), LIGHT(R.string.theme_light, "sun"), DARK(R.string.theme_dark, "moon");

    companion object {
        /** What was picked for [style], or what the style starts with. */
        fun of(name: String?, style: UiStyle): ThemeChoice = entries.firstOrNull { it.name == name } ?: style.brightness
    }
}

val LocalStyle = staticCompositionLocalOf { UiStyle.GLASS }
val LocalPalette = staticCompositionLocalOf { GlassLight }

@Composable
fun ThemeChoice.isDark(): Boolean = when (this) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

@Composable
fun DejimaTheme(style: UiStyle, dark: Boolean, content: @Composable () -> Unit) {
    val palette = style.palette(dark)
    val corner = if (style.geek) 4.dp else 18.dp
    MaterialTheme(
        colorScheme = palette.scheme(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(if (style.geek) 4.dp else 14.dp), small = RoundedCornerShape(corner),
            medium = RoundedCornerShape(corner), large = RoundedCornerShape(corner), extraLarge = RoundedCornerShape(corner),
        ),
    ) {
        CompositionLocalProvider(
            LocalStyle provides style, LocalPalette provides palette, LocalContentColor provides palette.ink, content = content,
        )
    }
}
