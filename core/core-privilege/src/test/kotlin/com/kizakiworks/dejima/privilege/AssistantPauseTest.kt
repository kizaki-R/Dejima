// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.privilege.AssistantPause.Companion.BUTTONS
import com.kizakiworks.dejima.privilege.AssistantPause.Companion.DEFAULT
import com.kizakiworks.dejima.privilege.AssistantPause.Companion.RUNNING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantPauseTest {
    private val google = "com.google.android.googlequicksearchbox/some.Service"
    private val values = mutableMapOf(DEFAULT to google, RUNNING to google, BUTTONS to "0")
    private val settings = object : TraceSettings {
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String): Boolean {
            values[key] = value
            return true
        }
    }

    private fun pause(wait: (Long) -> Unit) = AssistantPause(
        settings,
        take = { values[DEFAULT]?.takeIf { it.startsWith("com.google.") }?.also { values[DEFAULT] = "" } },
        wait = wait,
    ).also { it.prepare() }

    @Test fun nobodyIsNamedOnlyForAMoment() {
        var during: String? = null
        assertTrue(pause { during = values[DEFAULT] }.hold())
        assertEquals("", during)
        assertEquals(google, values[DEFAULT])
    }

    @Test fun anotherChoiceIsKept() {
        pause { values[DEFAULT] = "other/.Service" }.hold()
        assertEquals("other/.Service", values[DEFAULT])
    }

    @Test fun gesturesAndOtherAssistantsAreLeftAlone() {
        values[BUTTONS] = "2"
        val pause = pause { error("must not wait") }
        assertFalse(pause.hold())
        values[BUTTONS] = "0"
        // Seen now, and used with the next touch.
        assertFalse(pause.hold())
        values[DEFAULT] = "other/.Service"
        assertFalse(pause.hold())
        values[DEFAULT] = google
        values[RUNNING] = "other/.Service"
        assertFalse(pause { error("must not wait") }.hold())
    }

    @Test fun isPutBackWhenTheProcessEnds() {
        runCatching { pause { error("ended") }.hold() }
        assertEquals(google, values[DEFAULT])
        values[DEFAULT] = ""
        pause {}
        assertEquals(google, values[DEFAULT])
        // Whoever wants no assistant at all has none running either.
        values[DEFAULT] = ""
        values[RUNNING] = ""
        pause {}
        assertEquals("", values[DEFAULT])
    }

    @Test fun onlyTheMiddleOfTheEdgeCounts() {
        assertTrue(AssistantPause.isNearHomeButton(.5f, .975f))
        assertFalse(AssistantPause.isNearHomeButton(.25f, .975f))
        assertFalse(AssistantPause.isNearHomeButton(.5f, .5f))
        assertTrue(AssistantPause.isNeeded(33, isHonor = false))
        assertFalse(AssistantPause.isNeeded(36, isHonor = false))
        assertFalse(AssistantPause.isNeeded(33, isHonor = true))
    }
}
