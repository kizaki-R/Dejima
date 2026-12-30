// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WatchClaimTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun newestProcessWins() {
        val file = folder.root.resolve("owner")
        val old = WatchClaim(file, "1-10").apply { take() }
        assertFalse(old.isLost())
        val new = WatchClaim(file, "2-20").apply { take() }
        assertTrue(old.isLost())
        assertFalse(new.isLost())
        assertEquals(listOf("owner"), folder.root.list()!!.toList())
    }

    @Test fun missingFileChangesNothing() {
        val file = folder.root.resolve("owner")
        val claim = WatchClaim(file, "1-10").apply { take() }
        file.delete()
        assertFalse(claim.isLost())
    }
}
