// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test fun whatWasPickedInTheSystemIsRecognised() {
        AppLanguage.entries.forEach { assertEquals(it, AppLanguage.of(it.tag?.let(Locale::forLanguageTag))) }
        assertEquals(AppLanguage.TRADITIONAL, AppLanguage.of(Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals(AppLanguage.SIMPLIFIED, AppLanguage.of(Locale.forLanguageTag("zh-Hans-CN")))
    }
}
