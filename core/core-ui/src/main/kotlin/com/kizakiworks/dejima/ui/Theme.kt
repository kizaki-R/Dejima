package com.kizakiworks.dejima.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Harbour blue with roof-tile red, after the Dejima waterfront. */
private val Light = lightColorScheme(
    primary = Color(0xFF1C5A73), onPrimary = Color.White,
    primaryContainer = Color(0xFFCBE6F2), onPrimaryContainer = Color(0xFF062B3A),
    secondary = Color(0xFF4C616B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6EB), onSecondaryContainer = Color(0xFF1B2A31),
    tertiary = Color(0xFFA5432F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBD2), onTertiaryContainer = Color(0xFF43100A),
    background = Color(0xFFF4F7F9), onBackground = Color(0xFF151B1F),
    surface = Color(0xFFF4F7F9), onSurface = Color(0xFF151B1F),
    surfaceVariant = Color(0xFFDFE6EA), onSurfaceVariant = Color(0xFF465259),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFCFDFE),
    surfaceContainer = Color(0xFFEDF2F5), surfaceContainerHigh = Color(0xFFE6ECF0), surfaceContainerHighest = Color(0xFFDFE6EA),
    outline = Color(0xFF74828A), outlineVariant = Color(0xFFC6D0D6),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410E0B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8CCBE4), onPrimary = Color(0xFF003546),
    primaryContainer = Color(0xFF12485D), onPrimaryContainer = Color(0xFFCBE6F2),
    secondary = Color(0xFFB4C9D3), onSecondary = Color(0xFF1F333C),
    secondaryContainer = Color(0xFF2C3E46), onSecondaryContainer = Color(0xFFD3E4EC),
    tertiary = Color(0xFFFFB4A1), onTertiary = Color(0xFF611E10),
    tertiaryContainer = Color(0xFF7F2F1E), onTertiaryContainer = Color(0xFFFFDBD2),
    background = Color(0xFF0E1417), onBackground = Color(0xFFDDE4E8),
    surface = Color(0xFF0E1417), onSurface = Color(0xFFDDE4E8),
    surfaceVariant = Color(0xFF3C484E), onSurfaceVariant = Color(0xFFBAC7CE),
    surfaceContainerLowest = Color(0xFF090E11), surfaceContainerLow = Color(0xFF161D21),
    surfaceContainer = Color(0xFF1A2226), surfaceContainerHigh = Color(0xFF242D32), surfaceContainerHighest = Color(0xFF2F383D),
    outline = Color(0xFF84929A), outlineVariant = Color(0xFF3C484E),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFFFDAD6),
)

data class StatusColors(val good: Color, val warn: Color, val bad: Color, val idle: Color)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(Color(0xFF2E7D4F), Color(0xFF9A6700), Color(0xFFB3261E), Color(0xFF6B7880))
}

@Composable
fun DejimaTheme(dark: Boolean = isSystemInDarkTheme(), dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    val status = if (dark) {
        StatusColors(Color(0xFF7FD6A0), Color(0xFFF0C060), Color(0xFFFFB4AB), Color(0xFF9AA8AF))
    } else {
        StatusColors(Color(0xFF2E7D4F), Color(0xFF8A5A00), Color(0xFFB3261E), Color(0xFF5F6C73))
    }
    CompositionLocalProvider(LocalStatusColors provides status) {
        MaterialTheme(
            colorScheme = colors,
            shapes = Shapes(
                small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
            ),
            content = content,
        )
    }
}
