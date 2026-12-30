// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchLogTest {
    private var time = 0L
    private val log = WatchLog { time++ }

    @Test fun aBusyTopicDoesNotPushOutTheOthers() {
        log.add("navigation", "held")
        repeat(500) { log.add("connection", "check $it") }
        val lines = log.lines()
        assertEquals(WatchLog.PER_TOPIC + 1, lines.size)
        assertTrue(lines.first().endsWith("navigation: held"))
        assertTrue(lines.last().endsWith("connection: check 499"))
        assertFalse(lines.any { it.endsWith("check 400") })
    }

    @Test fun theSameAgainOnlyCountsUp() {
        repeat(3) { log.repeat("navigation", "no touchscreen") }
        log.add("connection", "asked")
        log.repeat("navigation", "no touchscreen")
        log.repeat("navigation", "reading")
        assertEquals(listOf("connection: asked", "navigation: no touchscreen (4 times)", "navigation: reading"), log.lines().map { it.substringAfter(' ').substringAfter(' ') })
    }

    @Test fun whatIsAddedIsNeverMerged() {
        repeat(3) { log.add("connection", "asked") }
        assertEquals(3, log.lines().size)
    }
}
