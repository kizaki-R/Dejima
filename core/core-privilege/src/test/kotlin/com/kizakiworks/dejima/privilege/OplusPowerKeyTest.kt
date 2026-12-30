// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OplusPowerKeyTest {
    @Test
    fun `only a held power key counts`() {
        assertTrue(OplusPowerKey.isHeld("Detect long press KEYCODE_POWER"))
        assertFalse(OplusPowerKey.isHeld("Detect long press KEYCODE_VOLUME_UP"))
        assertFalse(OplusPowerKey.isHeld("Detect very long press KEYCODE_POWER"))
    }

    @Test
    fun `lines of other apps are not read`() {
        assertTrue("--uid=1000" in OplusPowerKey.logCommand(1_500))
    }

    @Test
    fun `the power key alone keeps the background part running`() {
        assertFalse(WatchTasks(powerKey = true).isEmpty)
        assertEquals(true, WatchTasks().isEmpty)
    }
}
