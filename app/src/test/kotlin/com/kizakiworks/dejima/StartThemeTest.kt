// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import androidx.compose.ui.graphics.toArgb
import com.kizakiworks.dejima.ui.ThemeChoice
import com.kizakiworks.dejima.ui.UiStyle
import com.kizakiworks.dejima.ui.startTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class StartThemeTest {
    /** A start window in another colour than the page flashes every time the app opens. */
    @Test fun startWindowHasTheGroundOfTheStyle() {
        val xml = File("src/main/res/values/themes.xml").readText()
        for (style in UiStyle.entries) for ((name, dark) in listOf("light" to false, "dark" to true)) {
            val color = "%06X".format(style.palette(dark).back.toArgb() and 0xFFFFFF)
            assertEquals("$style $name", color, Regex("ground_${style.name.lowercase()}_$name\">#(\\w{6})<").find(xml)?.groupValues?.get(1))
        }
    }

    @Test fun everyChoiceHasItsOwnStart() {
        val all = UiStyle.entries.flatMap { s -> ThemeChoice.entries.map { startTheme(s, it) } }
        assertEquals(all.size, all.toSet().size)
    }
}
