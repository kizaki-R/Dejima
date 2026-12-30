// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircleToSearchTest {
    @Test fun onlyGoogleIsAsked() {
        assertTrue(CircleToSearch.isAnotherAssistant("${HonorNavigation.YOYO}/.voiceui.service.MagicVoiceInteractionService"))
        assertFalse(CircleToSearch.isAnotherAssistant("com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService"))
    }

    @Test fun aPhoneThatDoesNotTellCountsAsReady() {
        listOf(null, "", "null").forEach { assertFalse(CircleToSearch.isAnotherAssistant(it)) }
    }
}
