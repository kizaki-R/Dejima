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
enum class UiStyle(val titleRes: Int, val textRes: Int) {
    GLASS(R.string.style_glass, R.string.style_glass_text),
    LIST(R.string.style_list, R.string.style_list_text),
    INSTRUMENT(R.string.style_instrument, R.string.style_instrument_text),
    BLOCKS(R.string.style_blocks, R.string.style_blocks_text);

    fun palette(dark: Boolean): Palette = when (this) {
        GLASS -> if (dark) GlassDark else GlassLight
        LIST -> if (dark) ListDark else ListLight
        INSTRUMENT -> if (dark) InstrumentDark else InstrumentLight
        BLOCKS -> if (dark) BlocksDark else BlocksLight
    }

    internal val look: Look
        get() = when (this) {
            GLASS -> GlassLook
            LIST -> ListLook
            INSTRUMENT -> InstrumentLook
            BLOCKS -> BlocksLook
        }

    companion object {
        fun of(name: String?): UiStyle = entries.firstOrNull { it.name == name } ?: GLASS
    }
}

enum class ThemeChoice(val titleRes: Int) {
    SYSTEM(R.string.theme_system), LIGHT(R.string.theme_light), DARK(R.string.theme_dark);

    companion object {
        fun of(name: String?): ThemeChoice = entries.firstOrNull { it.name == name } ?: SYSTEM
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
    val corner = if (style == UiStyle.INSTRUMENT) 4.dp else 18.dp
    MaterialTheme(
        colorScheme = palette.scheme(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(if (style == UiStyle.INSTRUMENT) 4.dp else 14.dp), small = RoundedCornerShape(corner),
            medium = RoundedCornerShape(corner), large = RoundedCornerShape(corner), extraLarge = RoundedCornerShape(corner),
        ),
    ) {
        CompositionLocalProvider(
            LocalStyle provides style, LocalPalette provides palette, LocalContentColor provides palette.ink, content = content,
        )
    }
}
