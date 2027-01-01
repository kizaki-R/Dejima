// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import org.junit.Assert.assertEquals
import org.junit.Test

class WidevineTest {
    private val chain = "BootCertificateChain"

    @Test fun aCertificateIsWhatCounts() {
        assertEquals(Playback.HD, Playback.of("L1", "38877", chain, request = null))
        assertEquals(Playback.HD, Playback.of("L1", "8159", "Keybox", request = null))
        assertEquals(Playback.SD, Playback.of("L3", "38877", chain, request = null))
    }

    @Test fun claimingL1WithoutACertificateIsNotEnough() {
        assertEquals(Playback.BROKEN, Playback.of("L1", Playback.NO_ID, chain, request = false))
        assertEquals(Playback.SETUP, Playback.of("L1", Playback.NO_ID, chain, request = true))
        assertEquals(Playback.UNKNOWN, Playback.of("L1", Playback.NO_ID, "Keybox", request = false))
    }

    @Test fun whatCannotBeReadIsNotGuessed() {
        assertEquals(Playback.UNKNOWN, Playback.of(null, null, null, request = null))
        assertEquals(Playback.UNKNOWN, Playback.of("L1", null, chain, request = null))
    }
}
