// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.kizakiworks.dejima.api.FeatureCategory

/** Text colour and background of a coloured area. */
@Immutable
data class Tint(val text: Color, val back: Color)

/** Every colour of one style in one theme. Looks take their colours from here and never name one themselves. */
@Immutable
data class Palette(
    val dark: Boolean,
    val back: Color,
    val card: Color,
    /** An area inside a card. */
    val inset: Color,
    /** A button that is not the main one. */
    val fill: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val off: Color,
    val accent: Color,
    val onAccent: Color,
    /** Text that acts like a link. */
    val link: Color,
    val soft: Color,
    val good: Color,
    /** For shapes, where [good] is for text. */
    val goodMark: Color,
    val onGood: Color,
    val warn: Color,
    val warnMark: Color,
    val onWarn: Color,
    val bad: Color,
    /** The coloured areas behind groups of features. */
    val attention: Tint,
    val done: Tint,
    val ready: Tint,
    val locked: Tint,
    val other: Tint,
    val head: Color,
    val onHead: Color,
    val headSub: Color,
    val track: Color,
    val glass: Color,
    val sheet: Color,
    val edge: Color,
    val scrim: Color,
    /** Under a group of lines. Only the glass style needs one of its own, because its background has a pattern. */
    val panel: Color = card,
    /** The island of the glass style, from the top of a slat to its inner end. */
    val islandTop: Color = card,
    val islandEnd: Color = card,
    /** A slat for something that is not in use. */
    val islandOff: Color = fill,
    /** One tint per tab, only used by the list style. */
    val areas: Map<FeatureCategory, Tint> = emptyMap(),
    /** Takes the place of [sub] on glass, where anything can be behind the words. */
    val onGlass: Color = sub,
    /** Marks the current tab in the floating bar. */
    val pill: Color = accent.copy(alpha = if (dark) .24f else .16f),
) {
    fun zone(zone: Zone) = when (zone) {
        Zone.ATTENTION -> attention
        Zone.APPLIED -> done
        Zone.READY -> ready
        Zone.LOCKED -> locked
        Zone.OTHER -> other
    }

    fun text(tone: Tone) = when (tone) {
        Tone.GOOD, Tone.DONE -> good
        Tone.WARN -> warn
        Tone.OFF, Tone.LOCKED -> sub
    }

    /** For the parts that still come from Material, such as text fields. */
    fun scheme(): ColorScheme {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = accent, onPrimary = onAccent, primaryContainer = soft, onPrimaryContainer = link,
            secondary = accent, onSecondary = onAccent, secondaryContainer = fill, onSecondaryContainer = ink,
            background = back, onBackground = ink, surface = back, onSurface = ink, surfaceVariant = inset, onSurfaceVariant = sub,
            surfaceContainerLowest = card, surfaceContainerLow = card, surfaceContainer = card, surfaceContainerHigh = card,
            surfaceContainerHighest = inset, outline = off, outlineVariant = line, error = bad,
        )
    }
}

private fun c(rgb: Long) = Color(0xFF000000 or rgb)
private fun c(rgb: Long, alpha: Float) = c(rgb).copy(alpha = alpha)

internal val GlassLight = Palette(
    dark = false, back = c(0xA6DCE1), card = c(0xFFFFFF, .5f), inset = c(0xFFFFFF, .45f), fill = c(0x04222D, .09f),
    ink = c(0x04222D), sub = c(0x0A3543), line = c(0x04222D, .17f), off = c(0x0A3543, .75f),
    accent = c(0x0B4A60), onAccent = c(0xFFFFFF), link = c(0x0B4A60), soft = c(0xFFFFFF, .5f),
    good = c(0x0A3543), goodMark = c(0x0B6A50), onGood = c(0xFFFFFF),
    warn = c(0x74200F), warnMark = c(0xFFB4A1), onWarn = c(0x5E1505), bad = c(0x9A1F12),
    attention = Tint(c(0x5E1505), c(0xFFB4A1)), done = Tint(c(0x04222D), c(0xFFFFFF)), ready = Tint(c(0x04222D), c(0xFFFFFF)),
    locked = Tint(c(0x04222D), c(0x7DBDC9)), other = Tint(c(0x04222D), c(0x7DBDC9)),
    head = c(0xC9EEEE), onHead = c(0x04222D), headSub = c(0x0A3543), track = c(0x04222D, .2f),
    glass = c(0xFAFEFF, .5f), sheet = c(0xEFFAFC, .84f), edge = c(0x032C3C, .16f), scrim = c(0x032430, .25f), panel = c(0xF6FCFD, .84f),
    islandTop = c(0xB4E3F8), islandEnd = c(0x74C5EE), islandOff = c(0x126078, .34f),
)

internal val GlassDark = Palette(
    dark = true, back = c(0x0B3747), card = c(0xD6F3FA, .1f), inset = c(0x031822, .42f), fill = c(0xD6F3FA, .13f),
    ink = c(0xF0FAFC), sub = c(0xB5D6DE), line = c(0xD6F3FA, .17f), off = c(0xB5D6DE, .75f),
    accent = c(0xA9EAF3), onAccent = c(0x04222D), link = c(0xA9EAF3), soft = c(0xD6F3FA, .15f),
    good = c(0xB5D6DE), goodMark = c(0x7FE0BE), onGood = c(0x04261C),
    warn = c(0xFFC3B4), warnMark = c(0xFFB4A1), onWarn = c(0x4A1003), bad = c(0xFFB4A8),
    attention = Tint(c(0x4A1003), c(0xFFB4A1)), done = Tint(c(0x04222D), c(0xFFF1D6)), ready = Tint(c(0x04222D), c(0xFFF1D6)),
    locked = Tint(c(0xF0FAFC), c(0x2C6A7C)), other = Tint(c(0xF0FAFC), c(0x2C6A7C)),
    head = c(0x0F4456), onHead = c(0xF0FAFC), headSub = c(0xB5D6DE), track = c(0xD6F3FA, .26f),
    glass = c(0x09222D, .55f), sheet = c(0x0A2632, .86f), edge = c(0x00060A, .5f), scrim = c(0x000A10, .45f), panel = c(0x1D4F61, .95f),
    islandTop = c(0x2F7FA8), islandEnd = c(0x1D5F86), islandOff = c(0xD6F3FA, .2f),
)

private fun areas(push: Tint, google: Tint, system: Tint, tools: Tint) = mapOf(
    FeatureCategory.PUSH to push, FeatureCategory.GOOGLE to google, FeatureCategory.SYSTEM to system, FeatureCategory.TOOLBOX to tools,
)

internal val ListLight = Palette(
    dark = false, back = c(0xEEF2F4), card = c(0xFFFFFF), inset = c(0xF3F6F8), fill = c(0xE3EAED),
    ink = c(0x14222B), sub = c(0x52616B), line = c(0xE7ECEF), off = c(0x7B8993),
    accent = c(0x0F5570), onAccent = c(0xFFFFFF), link = c(0x0F5570), soft = c(0xD9E9EF),
    good = c(0x1C6B47), goodMark = c(0x1FB67C), onGood = c(0x04261A),
    warn = c(0x8A4B00), warnMark = c(0xFFA51F), onWarn = c(0x3B2200), bad = c(0xA32E26),
    attention = Tint(c(0x8A4B00), c(0xFFEFD6)), done = Tint(c(0x52616B), c(0xFFFFFF)), ready = Tint(c(0x1C6B47), c(0xDDF0E6)),
    locked = Tint(c(0x4C5D69), c(0xE4EBEE)), other = Tint(c(0x4C5D69), c(0xE4EBEE)),
    head = c(0xEEF2F4), onHead = c(0x14222B), headSub = c(0x52616B), track = c(0x7B8993),
    glass = c(0xEAF8F8, .5f), sheet = c(0xEDF6F7, .84f), edge = c(0x082E3A, .2f), scrim = c(0x0C242E, .32f),
    areas = areas(
        Tint(c(0x67519A), c(0xECE6F7)), Tint(c(0x2C5FA6), c(0xE1EBF9)), Tint(c(0x96446A), c(0xF8E5EE)), Tint(c(0x76563F), c(0xF2E8E0)),
    ),
)

internal val ListDark = Palette(
    dark = true, back = c(0x0B1216), card = c(0x151F26), inset = c(0x1C2830), fill = c(0x263540),
    ink = c(0xE9F0F3), sub = c(0xA0B1BB), line = c(0x22303A), off = c(0x5F717C),
    accent = c(0x8ACDE4), onAccent = c(0x062430), link = c(0x8ACDE4), soft = c(0x1C4050),
    good = c(0x80D5AD), goodMark = c(0x5FD3A0), onGood = c(0x04261A),
    warn = c(0xFFC778), warnMark = c(0xFFB54F), onWarn = c(0x3B2200), bad = c(0xFFA99E),
    attention = Tint(c(0xFFC778), c(0x2D2412)), done = Tint(c(0xA0B1BB), c(0x151F26)), ready = Tint(c(0x80D5AD), c(0x13291F)),
    locked = Tint(c(0xB1C2CC), c(0x263540)), other = Tint(c(0xB1C2CC), c(0x263540)),
    head = c(0x0B1216), onHead = c(0xE9F0F3), headSub = c(0xA0B1BB), track = c(0x5F717C),
    glass = c(0x18262E, .62f), sheet = c(0x17242C, .9f), edge = c(0x000000, .6f), scrim = c(0x020608, .55f),
    areas = areas(
        Tint(c(0xC6B5F0), c(0x2E2847)), Tint(c(0x9FC4F6), c(0x1C3049)), Tint(c(0xF0ACC7), c(0x432633)), Tint(c(0xDFBEA6), c(0x3A2D24)),
    ),
)

internal val InstrumentDark = Palette(
    dark = true, back = c(0x1F221F), card = c(0x272B27), inset = c(0x1A1D1A), fill = c(0x303530),
    ink = c(0xF0F2EA), sub = c(0xB9C0B4), line = c(0x424842), off = c(0x9FA79A),
    accent = c(0xD2EA54), onAccent = c(0x1B1E10), link = c(0xD2EA54), soft = c(0x303530),
    good = c(0xD2EA54), goodMark = c(0xD2EA54), onGood = c(0x1B1E10),
    warn = c(0xFFB56F), warnMark = c(0xFFA858), onWarn = c(0x2A1500), bad = c(0xFF9C8C),
    attention = Tint(c(0xFFB56F), c(0x272B27)), done = Tint(c(0xD2EA54), c(0x272B27)), ready = Tint(c(0xF0F2EA), c(0x272B27)),
    locked = Tint(c(0xB9C0B4), c(0x1A1D1A)), other = Tint(c(0xF0F2EA), c(0x272B27)),
    head = c(0x1F221F), onHead = c(0xF0F2EA), headSub = c(0xB9C0B4), track = c(0x5D655C),
    glass = c(0x272B27), sheet = c(0x272B27), edge = c(0x5D655C), scrim = c(0x0A0C0A, .66f),
)

internal val InstrumentLight = Palette(
    dark = false, back = c(0xCDD2CF), card = c(0xDDE1DE), inset = c(0xD3D8D4), fill = c(0xEEF1EE),
    ink = c(0x181C19), sub = c(0x424A44), line = c(0xB9C0BB), off = c(0x515A54),
    accent = c(0xC2E02C), onAccent = c(0x1B1E10), link = c(0x3B4A00), soft = c(0xEEF1EE),
    good = c(0x3B4A00), goodMark = c(0xC2E02C), onGood = c(0x1B1E10),
    warn = c(0x863900), warnMark = c(0xEE8420), onWarn = c(0x2A1500), bad = c(0x9C1C10),
    attention = Tint(c(0x863900), c(0xDDE1DE)), done = Tint(c(0x3B4A00), c(0xDDE1DE)), ready = Tint(c(0x181C19), c(0xDDE1DE)),
    locked = Tint(c(0x424A44), c(0xD3D8D4)), other = Tint(c(0x181C19), c(0xDDE1DE)),
    head = c(0xCDD2CF), onHead = c(0x181C19), headSub = c(0x424A44), track = c(0x8C958F),
    glass = c(0xEEF1EE), sheet = c(0xDDE1DE), edge = c(0x8C958F), scrim = c(0x282E2A, .5f),
)

internal val InstrumentGlassDark = InstrumentDark.copy(
    head = c(0x1F221F, .78f), glass = c(0x181C18, .63f), sheet = c(0x262C26, .84f), scrim = c(0x080A08, .4f),
    onGlass = c(0xE1E6DA), pill = c(0xD2EA54, .17f),
)

internal val InstrumentGlassLight = InstrumentLight.copy(
    head = c(0xCDD2CF, .74f), glass = c(0xF7FDF9, .5f), sheet = c(0xE6ECE8, .86f), scrim = c(0x28302B, .3f),
    onGlass = c(0x2B322D), pill = c(0xC2E02C, .36f),
)

internal val BlocksLight = Palette(
    dark = false, back = c(0xF5F8F7), card = c(0xFFFFFF), inset = c(0xEDF1F2), fill = c(0xEDF1F2),
    ink = c(0x16282E), sub = c(0x50626A), line = c(0xE2E9EA), off = c(0x5B787D),
    accent = c(0x1C5A73), onAccent = c(0xFFFFFF), link = c(0x1C5A73), soft = c(0xE1EDF2),
    good = c(0x1D6946), goodMark = c(0x23825A), onGood = c(0xFFFFFF),
    warn = c(0x9C371E), warnMark = c(0xCB4A2A), onWarn = c(0xFFFFFF), bad = c(0x9C371E),
    attention = Tint(c(0x9C371E), c(0xFBE2DA)), done = Tint(c(0x1C5A73), c(0xD8E8F1)), ready = Tint(c(0x1D6946), c(0xDCEEDF)),
    locked = Tint(c(0x665741), c(0xECE5DA)), other = Tint(c(0x46565D), c(0xE6EBEC)),
    head = c(0xC2DEDA), onHead = c(0x12333B), headSub = c(0x30525A), track = c(0xDCE6E6),
    glass = c(0xECF7F6, .62f), sheet = c(0xECF5F5, .9f), edge = c(0x123C46, .18f), scrim = c(0x122D34, .36f),
)

internal val BlocksDark = Palette(
    dark = true, back = c(0x0F1718), card = c(0x1B292C), inset = c(0x223134), fill = c(0x2A383B),
    ink = c(0xE8EEEE), sub = c(0xA9B8BB), line = c(0x2C3A3D), off = c(0x8FB0B0),
    accent = c(0x8CC8E2), onAccent = c(0x08242F), link = c(0x8CC8E2), soft = c(0x223A45),
    good = c(0x95D8AF), goodMark = c(0x74CF9C), onGood = c(0x0A2A1A),
    warn = c(0xFFB8A3), warnMark = c(0xFF9072), onWarn = c(0x3A140A), bad = c(0xFFB8A3),
    attention = Tint(c(0xFFB8A3), c(0x2F211D)), done = Tint(c(0x9BD0E6), c(0x192A35)), ready = Tint(c(0x95D8AF), c(0x18281F)),
    locked = Tint(c(0xD5C5AE), c(0x29251F)), other = Tint(c(0xB6C3C8), c(0x1C2629)),
    head = c(0x1F3F41), onHead = c(0xEAF4F2), headSub = c(0xBBD3D1), track = c(0x34585A),
    glass = c(0x243639, .72f), sheet = c(0x1C2B2E, .93f), edge = c(0x000000, .5f), scrim = c(0x030A0B, .58f),
)
