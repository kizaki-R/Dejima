package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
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
}
