// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.safety.SnapshotEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgottenAssistantTest {
    private fun entry(key: String) = SnapshotEntry("f", SettingCell(SettingsNamespace.SECURE, key), null, "a.b/.C", 0)

    @Test fun onlyAnEmptyAssistantIsPutBack() {
        val service = entry("voice_interaction_service")
        assertTrue(wasForgotten(service, CellRead.Known("")))
        assertTrue(wasForgotten(service, CellRead.Known(null)))
        assertFalse(wasForgotten(service, CellRead.Known("other.app/.Service")))
        assertFalse(wasForgotten(entry("assistant"), CellRead.Known("")))
    }

    @Test fun onlyAClearedPowerKeyIsPutBack() {
        val key = SnapshotEntry("f", SettingCell(SettingsNamespace.SYSTEM, "long_press_power_key"), "launch_voice_assistant", "dejima", 0)
        assertTrue(wasCleared(key, CellRead.Known(null)))
        assertFalse(wasCleared(key, CellRead.Known("launch_voice_assistant")))
        assertFalse(wasCleared(entry("voice_interaction_service"), CellRead.Known(null)))
    }
}
