// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionReminderTest {
    @Test
    fun `not before the time is up, but also long after it`() {
        assertFalse(ConnectionReminder.isDue(5_000, 5_000 + ConnectionReminder.INTERVAL_MS - 1))
        assertTrue(ConnectionReminder.isDue(5_000, 5_000 + ConnectionReminder.INTERVAL_MS))
        assertTrue(ConnectionReminder.isDue(5_000, 5_000 + 9 * ConnectionReminder.INTERVAL_MS))
    }

    @Test
    fun `alone it keeps the background part running`() {
        assertFalse(WatchTasks(connection = true).isEmpty)
    }
}
