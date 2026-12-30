// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.notices

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperNoticesTest {
    @Test fun matchesOnlySystemDeveloperChannels() {
        assertTrue(DeveloperNotices.matches("android", "DEVELOPER_IMPORTANT", 26))
        assertTrue(DeveloperNotices.matches("com.android.settings", "adb_enabled", 26))
        assertFalse(DeveloperNotices.matches("com.example.bank", "DEVELOPER", 26))
        assertFalse(DeveloperNotices.matches("android", "SECURITY", 26))
        assertFalse(DeveloperNotices.matches("android", null, 26))
    }

    @Test fun colorOsMarksThemByNumber() {
        assertTrue(DeveloperNotices.matches("com.android.systemui", "INS", 10002))
        assertTrue(DeveloperNotices.matches("com.android.systemui", "INS", 10004))
        assertFalse(DeveloperNotices.matches("com.android.systemui", "INS", 10005))
        assertFalse(DeveloperNotices.matches("android", "INS", 10004))
    }
}
