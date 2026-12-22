package com.kizakiworks.dejima.notices

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperNoticesTest {
    @Test fun matchesOnlySystemDeveloperChannels() {
        assertTrue(DeveloperNotices.matches("android", "DEVELOPER_IMPORTANT"))
        assertTrue(DeveloperNotices.matches("com.android.settings", "adb_enabled"))
        assertFalse(DeveloperNotices.matches("com.example.bank", "DEVELOPER"))
        assertFalse(DeveloperNotices.matches("android", "SECURITY"))
        assertFalse(DeveloperNotices.matches("android", null))
    }
}
