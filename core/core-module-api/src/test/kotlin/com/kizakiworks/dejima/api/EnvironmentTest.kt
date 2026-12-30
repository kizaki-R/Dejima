// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class EnvironmentTest {
    private val all = EnvironmentStatus(
        shizuku = ShizukuState.READY, shizukuUid = 0, rootGranted = true, hasSecureSettings = true,
        bootModuleActive = true, lsposedConnected = true, systemHookLoaded = true,
    )

    @Test fun modeIsACeiling() {
        assertEquals(setOf(Capability.APP, Capability.SECURE_SETTINGS), all.copy(mode = WorkingMode.NONE).capabilities)
        assertEquals(
            setOf(Capability.APP, Capability.SECURE_SETTINGS, Capability.SHELL),
            all.copy(mode = WorkingMode.BASIC).capabilities,
        )
        assertEquals(Capability.entries.toSet(), all.copy(mode = WorkingMode.FULL).capabilities)
    }

    @Test fun withoutTheGrantShizukuStepsIn() {
        val env = EnvironmentStatus(mode = WorkingMode.FULL, shizuku = ShizukuState.READY, bootModuleActive = true)
        assertEquals(setOf(Capability.APP, Capability.SHELL), env.capabilities)
        assertEquals(setOf(Capability.APP), env.copy(shizuku = ShizukuState.NOT_GRANTED).capabilities)
    }

    @Test fun connectedManagerAloneIsNotAWorkingHook() {
        val env = all.copy(mode = WorkingMode.FULL, systemHookLoaded = false)
        assertEquals(false, Capability.HOOK_SYSTEM in env.capabilities)
    }

    @Test fun shizukuNeedsUsbDebuggingToOutliveWirelessDebugging() {
        val phone = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY, shizukuUid = 2000, usbDebugging = false)
        assertTrue(phone.shizukuEndsWithWireless)
        assertFalse(phone.copy(usbDebugging = true).shizukuEndsWithWireless)
        // Better silent than wrong.
        assertFalse(phone.copy(usbDebugging = null).shizukuEndsWithWireless)
        assertFalse(phone.copy(shizukuUid = 0).shizukuEndsWithWireless)
        assertFalse(phone.copy(shizuku = ShizukuState.NOT_RUNNING).shizukuEndsWithWireless)
    }
}
