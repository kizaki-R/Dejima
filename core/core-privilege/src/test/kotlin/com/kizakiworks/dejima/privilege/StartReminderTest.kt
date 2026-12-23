package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartReminderTest {
    @Test
    fun onlyWhenSomethingStandsStill() {
        assertTrue(needsReminder(true, WorkingMode.BASIC, ShizukuState.NOT_RUNNING, true))
        assertFalse(needsReminder(true, WorkingMode.BASIC, ShizukuState.NOT_RUNNING, false))
        assertFalse(needsReminder(false, WorkingMode.BASIC, ShizukuState.NOT_RUNNING, true))
        assertFalse(needsReminder(true, WorkingMode.BASIC, ShizukuState.READY, true))
        assertFalse(needsReminder(true, WorkingMode.FULL, ShizukuState.NOT_RUNNING, true))
    }

    @Test
    fun backgroundWorkIsTriedAgainUntilThereIsAccess() {
        val work = WatchTasks(navigation = true)
        assertTrue(mustWait(work, WorkingMode.BASIC, emptySet()))
        assertFalse(mustWait(work, WorkingMode.BASIC, setOf(Capability.SHELL)))
        assertFalse(mustWait(WatchTasks(), WorkingMode.BASIC, emptySet()))
        assertFalse(mustWait(work, WorkingMode.NONE, emptySet()))
    }
}
