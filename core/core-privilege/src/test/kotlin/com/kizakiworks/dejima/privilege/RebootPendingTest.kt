// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.HookState
import com.kizakiworks.dejima.prefs.HookStatus
import com.kizakiworks.dejima.safety.SnapshotEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RebootPendingTest {
    private fun entry(boot: Int) = SnapshotEntry("f", SettingCell(SettingsNamespace.SECURE, "a"), null, "1", 0, boot = boot)

    @Test fun waitsUntilThePhoneRestarted() {
        assertTrue(appliedSinceStart(listOf(entry(16), entry(17)), 17))
        assertFalse(appliedSinceStart(listOf(entry(17)), 18))
        assertFalse(appliedSinceStart(emptyList(), 17))
        // Neither number is known, so they only look equal.
        assertFalse(appliedSinceStart(listOf(entry(0)), 0))
    }

    @Test fun aNewSwitchWaitsForTheModuleOfTheUpdate() {
        val entries = listOf(SnapshotEntry("f", HookFlagCell(HookFlags.GOOGLE_PASSKEY), null, "1", 0))
        val old = HookStatus(hooks = mapOf(HookFlags.PUSH_WAKE to HookState.ACTIVE))
        assertTrue(awaitsNewModule(entries, old))
        assertFalse(awaitsNewModule(entries, HookStatus(hooks = mapOf(HookFlags.GOOGLE_PASSKEY to HookState.ACTIVE))))
        assertFalse(awaitsNewModule(entries, null))
        assertFalse(awaitsNewModule(listOf(entry(1)), old))
        assertFalse(awaitsNewModule(listOf(SnapshotEntry("f", HookFlagCell(HookFlags.NAVIGATION_SEARCH), null, "1", 0)), old))
    }
}
