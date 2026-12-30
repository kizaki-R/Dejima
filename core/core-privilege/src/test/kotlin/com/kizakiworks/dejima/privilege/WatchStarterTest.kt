// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchStarterTest {
    private val state = "/data/user_de/0/com.android.shell/dejima"

    @Test fun startsTheEntryPointUnderItsOwnName() {
        val command = WatchStarter.startCommand("/data/app/x/base.apk", "com.example.app", state, 8, "abc")
        val start = command.lines().last()
        assertTrue(start, start.startsWith("(CLASSPATH='/data/app/x/base.apk' /system/bin/app_process /system/bin --nice-name='com.example.app:watch' "))
        assertTrue(start, "${WatchMain::class.java.name} 'com.example.app' '$state' 8 abc " in start)
        // Who waits for the command does not wait for the program.
        assertTrue(start, start.endsWith("</dev/null >/dev/null 2>&1)&"))
    }

    @Test fun asksBeforeItStartsAnother() {
        val command = WatchStarter.startCommand("/a.apk", "com.example.app", state, 8, "abc")
        assertTrue(command.indexOf("echo '8 abc' > '$state.call'") in 0 until command.indexOf("app_process"))
        assertTrue("^com.example.app:watch" in command)
        assertEquals("$state.call", WatchStarter.requestFile(state))
        assertTrue(WatchStarter.stopCommand("com.example.app", state).endsWith("echo stop > '$state.call'"))
    }
}
