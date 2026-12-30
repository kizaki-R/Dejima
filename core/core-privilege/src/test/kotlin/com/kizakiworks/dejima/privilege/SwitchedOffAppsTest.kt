// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.RoleCell
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.safety.SnapshotEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class SwitchedOffAppsTest {
    private val brand = "com.brand.voice"
    private val entries = listOf(
        SnapshotEntry("assistant", RoleCell("android.app.role.ASSISTANT"), brand, "com.google", 0),
        SnapshotEntry("assistant", SettingCell(SettingsNamespace.SECURE, "assistant"), "$brand/.Service", "com.google/.Voice", 0),
        SnapshotEntry("brand_off", PackageStateCell(brand), "enabled", "disabled", 0),
        SnapshotEntry("others_off", PackageStateCell("com.brand.browser"), "enabled", "disabled", 0),
        SnapshotEntry("core", PackageStateCell("com.google"), "disabled", "enabled", 0),
    )

    @Test
    fun theOldAssistantIsSwitchedOnBeforeItGetsItsJobBack() {
        assertEquals(listOf("brand_off"), entries.switchedOffFor("assistant"))
        assertEquals(emptyList<String>(), entries.switchedOffFor("brand_off"))
        assertEquals(emptyList<String>(), entries.filter { it.owner != "brand_off" }.switchedOffFor("assistant"))
    }
}
