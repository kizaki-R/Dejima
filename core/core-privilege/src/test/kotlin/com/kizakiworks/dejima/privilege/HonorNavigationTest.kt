package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HonorNavigationTest {
    @Test fun onlyAFinishedPressCounts() {
        assertTrue(HonorNavigation.isHeld("Long press detected end"))
        listOf("Long press detected begin", "long press fail immersive state", "--------- beginning of main", "").forEach {
            assertFalse(it, HonorNavigation.isHeld(it))
        }
    }

    @Test fun readsOnlyNewLinesOfTheSystemInterface() {
        val command = HonorNavigation.logCommand(10088, 1_798_000_000_007)
        assertEquals("1798000000.007", command[command.indexOf("-T") + 1])
        assertTrue("--uid=10088" in command)
    }

    @Test fun aFailingReaderSlowsDown() {
        assertEquals(1_000, HonorNavigation.nextPause(0, 5))
        assertEquals(2_000, HonorNavigation.nextPause(1_000, 5))
        assertEquals(60_000, HonorNavigation.nextPause(50_000, 5))
        assertEquals(1_000, HonorNavigation.nextPause(60_000, 3_600_000))
    }
}
