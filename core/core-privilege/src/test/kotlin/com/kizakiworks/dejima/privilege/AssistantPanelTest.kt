// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantPanelTest {
    @get:Rule val folder = TemporaryFolder()
    private val key = "secure/voice_interaction_service"
    private val google = "com.google.android.googlequicksearchbox/some.Service"
    private val claude = "com.example.ai/.Assist"
    private val home = screen("1a u0 com.example.home/.Home", "com.example.home/.Home")
    private val panel = screen("2b u0 com.example.ai/.Panel", "com.example.ai/.Panel")
    private val question = screen("3c u0 com.android.permissioncontroller/.Ask", "com.android.permissioncontroller/.Ask")

    private var current: String? = google
    private var shownBy: String? = null
    /** What is on the screen, one look after the other once something was asked for. */
    private var screens = listOf(home, panel)
    private var looks = 0
    private var isTakenBack = false

    private val settings = object : TraceSettings {
        override fun read(key: String) = current
        override fun write(key: String, value: String): Boolean {
            assertEquals(this@AssistantPanelTest.key, key)
            if (!isTakenBack) current = value
            return true
        }
    }

    private fun screen(window: String, page: String) = "  mCurrentFocus=Window{$window}\n  mFocusedApp=ActivityRecord{4d u0 $page t7}\n"

    private fun panel(wait: (Long) -> Unit = {}) = AssistantPanel(
        settings,
        dump = { command ->
            if ("voiceinteraction" in command) "    mComponent=$current\n"
            else if (shownBy == null) screens.first() else screens[looks.coerceAtMost(screens.lastIndex)].also { looks++ }
        },
        show = { shownBy = current; true },
        wait = wait,
    )

    @Test fun takesThePlaceOnlyUntilItIsThere() {
        assertTrue(panel().open(claude))
        assertEquals(claude, shownBy)
        assertEquals(google, current)
    }

    @Test fun staysWhileTheMicrophoneIsAskedFor() {
        screens = listOf(home, question, question, panel)
        var during: String? = null
        assertTrue(panel { if (looks == 3) during = current }.open(claude))
        assertEquals(claude, during)
        assertEquals(google, current)
    }

    @Test fun refusingTheMicrophoneOpensNothingElse() {
        screens = listOf(home, question, home)
        assertTrue(panel().open(claude))
        assertEquals(google, current)
    }

    @Test fun tellsWhenNothingAppears() {
        screens = listOf(home)
        assertFalse(panel().open(claude))
        assertEquals(google, current)
    }

    @Test fun aPanelThatIsOpenAlreadyCounts() {
        screens = listOf(panel)
        assertTrue(panel().open(claude))
        assertEquals(google, current)
    }

    @Test fun anAssistantThatTakesItsPlaceBackIsNotFought() {
        isTakenBack = true
        assertFalse(panel().open(claude))
        assertEquals(null, shownBy)
        isTakenBack = false
        current = "${HonorNavigation.YOYO}/.Service"
        assertFalse(panel().open(claude))
        assertEquals(null, shownBy)
    }

    @Test fun theDefaultAssistantIsLeftWhereItIs() {
        current = claude
        assertTrue(panel().open(claude))
        assertEquals(claude, current)
    }

    @Test fun anotherChoiceIsKept() {
        panel { if (shownBy != null) current = "other/.Service" }.open(claude)
        assertEquals("other/.Service", current)
    }

    @Test fun theNextProcessPutsItBack() {
        val file = File(folder.root, "state")
        file.writeText("$google\n$claude")
        current = claude
        panel().prepare(file)
        assertEquals(google, current)
        assertFalse(file.exists())
    }

    @Test fun nothingIsLeftBehind() {
        val file = File(folder.root, "state")
        var kept: List<String>? = null
        panel { if (shownBy != null) kept = file.readLines() }.also { it.prepare(file) }.open(claude)
        assertEquals(listOf(google, claude), kept)
        assertFalse(file.exists())
    }

    @Test fun onlyARefusalCountsAsOne() {
        assertTrue(AssistantPanel.mayPopUp(null))
        assertTrue(AssistantPanel.mayPopUp("Error: Unknown operation string: 10021"))
        assertTrue(AssistantPanel.mayPopUp("MIUIOP(10021): allow; rejectTime=+40s799ms ago"))
        assertFalse(AssistantPanel.mayPopUp("MIUIOP(10021): ignore; rejectTime=+22s876ms ago"))
    }
}
