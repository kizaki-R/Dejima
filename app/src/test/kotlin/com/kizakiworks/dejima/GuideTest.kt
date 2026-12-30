// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.ui.BasicStep
import com.kizakiworks.dejima.ui.Debugging
import com.kizakiworks.dejima.ui.basicStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideTest {
    private val off = Debugging(developer = false, usb = false, wireless = false)
    private val usb = Debugging(developer = true, usb = true, wireless = false)
    private val all = usb.copy(wireless = true)

    @Test
    fun followsShizukuFromInstallToPermission() {
        assertEquals(BasicStep.INSTALL, basicStep(ShizukuState.NOT_INSTALLED, all, true))
        assertEquals(BasicStep.DEBUGGING, basicStep(ShizukuState.NOT_RUNNING, off, true))
        assertEquals(BasicStep.START, basicStep(ShizukuState.NOT_RUNNING, all, true))
        assertNull(basicStep(ShizukuState.READY, all, true))
    }

    @Test
    fun aComputerNeedsNoWirelessDebugging() {
        assertEquals(BasicStep.DEBUGGING, basicStep(ShizukuState.NOT_RUNNING, usb, true))
        assertEquals(BasicStep.START, basicStep(ShizukuState.NOT_RUNNING, usb, false))
    }

    @Test
    fun aRunningShizukuNeedsNoDebuggingAnyMore() =
        assertEquals(BasicStep.ALLOW, basicStep(ShizukuState.NOT_GRANTED, off, true))

    @Test
    fun aPhoneThatDoesNotSayIsNotHeldBack() =
        assertEquals(BasicStep.START, basicStep(ShizukuState.NOT_RUNNING, usb.copy(wireless = null), true))
}
