// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import org.junit.Assert.assertEquals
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
    fun onlyAnUnseenProcessIsReplaced() {
        assertTrue(startsAfresh(WorkingMode.BASIC, ShizukuState.NOT_RUNNING, 0))
        assertFalse(startsAfresh(WorkingMode.BASIC, ShizukuState.NOT_RUNNING, 1))
        assertFalse(startsAfresh(WorkingMode.BASIC, ShizukuState.READY, 0))
        assertFalse(startsAfresh(WorkingMode.BASIC, ShizukuState.NOT_GRANTED, 0))
        assertFalse(startsAfresh(WorkingMode.FULL, ShizukuState.NOT_RUNNING, 0))
    }

    @Test
    fun attemptsBecomeRarer() {
        assertEquals(listOf(1_000L, 30_000L, 60_000L, 90_000L), (0..3).map(::retryDelay))
        // Android runs at most 48 jobs a day for an app that is rarely used; these are spread over more than nine hours.
        assertTrue((0..47).sumOf(::retryDelay) > 9 * 3_600_000L)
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
