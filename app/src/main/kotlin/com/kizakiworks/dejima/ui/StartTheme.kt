// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import com.kizakiworks.dejima.R

/** The theme of the start window, whose ground matches the style that was picked. */
internal fun startTheme(style: UiStyle, theme: ThemeChoice): Int = when (theme) {
    ThemeChoice.SYSTEM -> when (style) {
        UiStyle.GLASS -> R.style.Theme_Dejima_Glass_System
        UiStyle.LIST -> R.style.Theme_Dejima_List_System
        UiStyle.INSTRUMENT -> R.style.Theme_Dejima_Instrument_System
        UiStyle.INSTRUMENT_GLASS -> R.style.Theme_Dejima_InstrumentGlass_System
        UiStyle.BLOCKS -> R.style.Theme_Dejima_Blocks_System
    }
    ThemeChoice.LIGHT -> when (style) {
        UiStyle.GLASS -> R.style.Theme_Dejima
        UiStyle.LIST -> R.style.Theme_Dejima_List_Light
        UiStyle.INSTRUMENT -> R.style.Theme_Dejima_Instrument_Light
        UiStyle.INSTRUMENT_GLASS -> R.style.Theme_Dejima_InstrumentGlass_Light
        UiStyle.BLOCKS -> R.style.Theme_Dejima_Blocks_Light
    }
    ThemeChoice.DARK -> when (style) {
        UiStyle.GLASS -> R.style.Theme_Dejima_Glass_Dark
        UiStyle.LIST -> R.style.Theme_Dejima_List_Dark
        UiStyle.INSTRUMENT -> R.style.Theme_Dejima_Instrument_Dark
        UiStyle.INSTRUMENT_GLASS -> R.style.Theme_Dejima_InstrumentGlass_Dark
        UiStyle.BLOCKS -> R.style.Theme_Dejima_Blocks_Dark
    }
}
