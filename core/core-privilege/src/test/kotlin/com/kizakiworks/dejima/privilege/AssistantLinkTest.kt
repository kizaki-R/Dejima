// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantLinkTest {
    @Test fun onlyAMissingServiceCountsAsLost() {
        val proxy = "android.service.voice.IVoiceInteractionService\$Stub\$Proxy@5079c6f"
        assertFalse(AssistantLink.isLost("  mComponent=a/.B\n    mBound=true mService=$proxy\n"))
        assertTrue(AssistantLink.isLost("    mBound=true mService=null\n"))
        assertTrue(AssistantLink.isLost("    mBound=false mService=null\n"))
        // The lines about the window of the assistant are written differently.
        assertFalse(AssistantLink.isLost("    mBound=true mService=$proxy\n    mShown=false\n    mBound=false\n    mService=null\n"))
        assertFalse(AssistantLink.isLost("something else"))
    }
}
