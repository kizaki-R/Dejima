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

    @Test fun aSilencedRecordingHearsNothing() {
        val listening = ListeningAssistant()
        assertNull(listening.started(listOf(rec(1, silenced = true)), brand, 0))
        assertEquals("com.brand.voice", listening.started(listOf(rec(1)), brand, 100))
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

    @Test fun aTargetAloneIsNothingToDo() {
        val target = WatchTasks().with(WatchList.ASSISTANT_TARGET, "com.example.ai", true)
        assertTrue(target.isEmpty)
        assertFalse(target.with(WatchList.ASSISTANT, "com.brand.voice", true).isEmpty)
        assertFalse(target.with(WatchList.DEVELOPER, "com.example.bank", true).isEmpty)
    }
}
