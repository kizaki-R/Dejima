// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.WatchList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantHandoverTest {
    private val brand = setOf("com.brand.voice")
    private fun rec(session: Int, pkg: String = "com.brand.voice", source: Int = 6, silenced: Boolean = false) = Recording(session, pkg, source, silenced)

    private fun ListeningAssistant.started(recordings: List<Recording>, assistants: Set<String>, nowMs: Long) = started(recordings, assistants, nowMs) { false }

    @Test fun onlyTheBrandsAssistantCounts() {
        val listening = ListeningAssistant()
        assertNull(listening.started(listOf(rec(1, "com.example.recorder")), brand, 0))
        assertEquals("com.brand.voice", listening.started(listOf(rec(1, "com.example.recorder"), rec(2)), brand, 0))
    }

    @Test fun waitingForTheWakeWordIsNotListening() {
        val listening = ListeningAssistant()
        assertNull(listening.started(listOf(rec(1, source = ListeningAssistant.HOTWORD)), brand, 0))
        assertEquals("com.brand.voice", listening.started(listOf(rec(1, source = ListeningAssistant.HOTWORD), rec(2)), brand, 100))
    }

    @Test fun aSilencedRecordingCountsOnlyOnTheScreen() {
        val listening = ListeningAssistant()
        assertNull(listening.started(listOf(rec(1, silenced = true)), brand, 0) { false })
        // That one was no call, so the next one is not held back.
        assertEquals("com.brand.voice", listening.started(listOf(rec(1)), brand, 100))
        // XiaoAi on HyperOS 4, at times: silenced from the beginning to the end, and it hears everything.
        assertEquals("com.brand.voice", ListeningAssistant().started(listOf(rec(1, silenced = true)), brand, 0) { it == "com.brand.voice" })
    }

    @Test fun theScreenIsOnlyLookedAtWhenItMatters() {
        val listening = ListeningAssistant()
        val asked = { _: String -> throw AssertionError("asked") }
        assertEquals("com.brand.voice", listening.started(listOf(rec(1)), brand, 0, asked))
        assertNull(listening.started(listOf(rec(2, silenced = true)), brand, 100, asked))
        assertNull(listening.started(listOf(rec(3, "com.example.recorder", silenced = true)), brand, 60_000, asked))
    }

    @Test fun everyCallCountsOnceAndNeverLoops() {
        val listening = ListeningAssistant()
        assertEquals("com.brand.voice", listening.started(listOf(rec(1)), brand, 0))
        assertNull(listening.started(listOf(rec(1)), brand, 60_000))
        assertNull(listening.started(emptyList(), brand, 60_100))
        assertEquals("com.brand.voice", listening.started(listOf(rec(2)), brand, 60_200))
        assertNull(listening.started(listOf(rec(3)), brand, 61_000))
        assertNull(listening.started(emptyList(), brand, 61_100))
        assertEquals("com.brand.voice", listening.started(listOf(rec(4)), brand, 60_200 + ListeningAssistant.COOLDOWN_MS))
    }

    @Test fun noticesAPageThatClosesItself() {
        fun dump(window: String, app: String) = "  mCurrentFocus=Window{88e91c1 u0 $window}\n  mFocusedApp=ActivityRecord{238777139 u0 $app t2}\n"
        val home = "com.example.launcher/com.example.launcher.Home"
        assertNull(AssistantPages.isShown(dump(home, "com.example.ai/.Assist"), "com.example.ai"))
        assertEquals(true, AssistantPages.isShown(dump("com.example.ai/com.example.ai.Assist", "com.example.ai/.Assist"), "com.example.ai"))
        assertEquals(false, AssistantPages.isShown(dump(home, home), "com.example.ai"))
    }

    @Test fun aTargetAloneIsNothingToDo() {
        val target = WatchTasks().with(WatchList.ASSISTANT_TARGET, "com.example.ai", true)
        assertTrue(target.isEmpty)
        assertFalse(target.with(WatchList.ASSISTANT, "com.brand.voice", true).isEmpty)
        assertFalse(target.with(WatchList.DEVELOPER, "com.example.bank", true).isEmpty)
        assertTrue(WatchTasks().with(WatchList.POWER_TARGET, WatchList.CIRCLE_TO_SEARCH, true).isEmpty)
    }
}
