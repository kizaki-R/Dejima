// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeveloperTracesTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var file: File
    private val phone = mutableMapOf(
        DeveloperTraces.DEVELOPER to "1", DeveloperTraces.ADB to "1",
        DeveloperTraces.ACCESSIBILITY to "a.b/.C", DeveloperTraces.ACCESSIBILITY_ON to "1",
    )
    private val before get() = phone.toMap()
    private var refuses: String? = null
    private val settings = object : TraceSettings {
        override fun read(key: String) = phone[key]
        override fun write(key: String, value: String): Boolean {
            if (key == refuses) return false
            phone[key] = value
            return true
        }
    }

    private fun traces(adb: Boolean = true, finished: Long = 0) = DeveloperTraces(settings, file, finished, adb)

    @Before fun setUp() { file = File(folder.root, "state") }

    @Test fun hidesOnlyWhatWasAskedAndPutsItBack() {
        val start = before
        val traces = traces()
        traces.hide(developer = true, accessibility = false)
        assertEquals("0", phone[DeveloperTraces.DEVELOPER])
        assertEquals("0", phone[DeveloperTraces.ADB])
        assertEquals("a.b/.C", phone[DeveloperTraces.ACCESSIBILITY])
        assertTrue(traces.isHiding)
        traces.hide(developer = false, accessibility = true)
        assertEquals("", phone[DeveloperTraces.ACCESSIBILITY])
        traces.restore()
        assertEquals(start, phone)
        assertFalse(traces.isHiding || file.exists())
    }

    @Test fun usbDebuggingIsOnlyMaskedWhereEverythingDependsOnIt() {
        val start = before
        traces(adb = false).hide(developer = true, accessibility = false)
        assertEquals("2", phone[DeveloperTraces.ADB])
        assertEquals("0", phone[DeveloperTraces.DEVELOPER])
        val next = traces(adb = false)
        next.hide(developer = true, accessibility = false)
        assertEquals("2", phone[DeveloperTraces.ADB])
        next.restore()
        assertEquals(start, phone)
        assertFalse(next.isHiding || file.exists())
    }

    @Test fun maskingNeverSwitchesUsbDebuggingOn() {
        phone[DeveloperTraces.ADB] = "0"
        val traces = traces(adb = false)
        traces.hide(developer = true, accessibility = false)
        assertEquals("0", phone[DeveloperTraces.ADB])
        traces.restore()
        assertEquals("0", phone[DeveloperTraces.ADB])
        phone[DeveloperTraces.ADB] = "1"
        traces.hide(developer = true, accessibility = false)
        // The user switched it off in the meantime.
        phone[DeveloperTraces.ADB] = "0"
        traces.restore()
        assertEquals("0", phone[DeveloperTraces.ADB])
        assertFalse(traces.isHiding)
    }

    @Test fun rootTakesOverWhatWasMasked() {
        val start = before
        traces(adb = false).hide(developer = true, accessibility = false)
        val root = traces()
        root.hide(developer = true, accessibility = false)
        assertEquals("0", phone[DeveloperTraces.ADB])
        root.restore()
        assertEquals(start, phone)
        assertFalse(root.isHiding)
    }

    @Test fun whatWasOffStaysOff() {
        phone[DeveloperTraces.ADB] = "0"
        val traces = traces()
        traces.hide(developer = true, accessibility = false)
        traces.restore()
        assertEquals("0", phone[DeveloperTraces.ADB])
        assertEquals("1", phone[DeveloperTraces.DEVELOPER])
    }

    @Test fun aNewProcessFinishesTheWork() {
        val start = before
        traces().hide(developer = true, accessibility = true)
        val next = traces()
        assertTrue(next.isHiding)
        next.restore()
        assertEquals(start, phone)
    }

    @Test fun whatTheAppHasFinishedIsNotDoneTwice() {
        traces().hide(developer = true, accessibility = false)
        assertTrue(traces(finished = file.lastModified() - 1_000).isHiding)
        val again = traces(finished = file.lastModified())
        assertFalse(again.isHiding || file.exists())
        // The user switched it off in the meantime.
        again.restore()
        assertEquals("0", phone[DeveloperTraces.DEVELOPER])
    }

    @Test fun servicesSwitchedOnMeanwhileAreKept() {
        val traces = traces()
        traces.hide(developer = false, accessibility = true)
        phone[DeveloperTraces.ACCESSIBILITY] = "x.y/.Z"
        traces.hide(developer = false, accessibility = true)
        assertEquals("", phone[DeveloperTraces.ACCESSIBILITY])
        phone[DeveloperTraces.ACCESSIBILITY] = "p.q/.R"
        traces.restore()
        assertEquals("a.b/.C:x.y/.Z:p.q/.R", phone[DeveloperTraces.ACCESSIBILITY])
    }

    @Test fun aServiceThatComesBackIsHiddenAgainAndKept() {
        val traces = traces()
        traces.hideAgain()
        assertEquals("a.b/.C", phone[DeveloperTraces.ACCESSIBILITY])
        traces.hide(developer = false, accessibility = true)
        phone[DeveloperTraces.ACCESSIBILITY] = "a.b/.C:x.y/.Z"
        phone[DeveloperTraces.ACCESSIBILITY_ON] = "1"
        traces.hideAgain()
        assertEquals("", phone[DeveloperTraces.ACCESSIBILITY])
        assertEquals("0", phone[DeveloperTraces.ACCESSIBILITY_ON])
        assertEquals("1", phone[DeveloperTraces.DEVELOPER])
        traces.restore()
        assertEquals("a.b/.C:x.y/.Z", phone[DeveloperTraces.ACCESSIBILITY])
        assertEquals("1", phone[DeveloperTraces.ACCESSIBILITY_ON])
    }

    @Test fun aRefusedRestoreIsTriedAgain() {
        val traces = traces()
        traces.hide(developer = true, accessibility = false)
        refuses = DeveloperTraces.ADB
        traces.restore()
        assertTrue(traces.isHiding)
        refuses = null
        traces.restore()
        assertEquals("1", phone[DeveloperTraces.ADB])
        assertFalse(traces.isHiding)
    }

    @Test fun readsTheAppFromEventLines() {
        assertEquals("com.example.bank", DeveloperTraces.openedApp("[0,28717155,1156,com.example.bank/.Main,android.intent.action.VIEW,NULL,http://a.b/c,1]"))
        assertEquals("com.example.bank", DeveloperTraces.openedApp("[0,com.example.bank/com.example.Main,resumeTopActivity - onActivityStateChanged]"))
        assertNull(DeveloperTraces.openedApp("--------- beginning of events"))
        assertTrue("--uid=1000" in DeveloperTraces.logCommand(0, 33))
        assertFalse("--uid=1000" in DeveloperTraces.logCommand(0, 32))
    }
}
