// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.safety.SnapshotEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StandInTest {
    @Test fun readsTheLimitFromTheLongAnswer() {
        assertEquals(true, wasLimited(sequenceOf("Settings:", "IM mGmsLimitEnabled : true", "LM enabled : true")))
        assertEquals(false, wasLimited(sequenceOf("  IM mGmsLimitEnabled : false")))
        assertNull(wasLimited(sequenceOf("Can't find service: greezer")))
    }

    @Test fun onlyWhatTheSystemClearedIsStartedAgain() {
        assertTrue(wasCleanedAway(listOf("SwipeUpClean", "stop a.b due to SwipeUpClean", "stop a.b due to from process:123")))
        assertFalse(wasCleanedAway(listOf("stop a.b due to from process:123", "stop a.b due to SwipeUpClean")))
        assertFalse(wasCleanedAway(listOf(null, "SwipeUpClean", "umms_pressure")))
        assertFalse(wasCleanedAway(emptyList()))
    }

    @Test fun anAssistantTheUserRemovedStaysAway() {
        val service = SnapshotEntry("f", SettingCell(SettingsNamespace.SECURE, "voice_interaction_service"), null, "a.b/.C", 0)
        assertTrue(wasDropped(service, CellRead.Known(""), CellRead.Known("a.b/.C")))
        assertFalse(wasDropped(service, CellRead.Known(""), CellRead.Known("")))
        assertFalse(wasDropped(service, CellRead.Known(""), CellRead.Known("other.app/.A")))
        assertFalse(wasDropped(service, CellRead.Known("a.b/.C"), CellRead.Known("a.b/.C")))
    }
}
