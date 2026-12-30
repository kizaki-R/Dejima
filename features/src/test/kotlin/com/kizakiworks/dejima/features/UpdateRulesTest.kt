// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    private val project = "https://github.com/owner/App"
    private val own = ApkIdentity("a.b", 100, setOf("me"))

    @Test fun theAddressNamesTheRelease() {
        val release = UpdateRules.release("$project/releases/tag/v1.2.3", project)!!
        assertEquals("1.2.3", release.version)
        assertEquals("$project/releases/download/v1.2.3/Dejima-1.2.3.apk", release.apk)
        assertEquals("${release.apk}.sha256", release.checksum)
    }

    @Test fun anythingElseIsNoRelease() {
        // This is where GitHub leads when nothing has been published.
        listOf(null, "", "$project/releases", "$project/releases/tag/nightly", "$project/releases/tag/v1.2.3/../x", "https://evil.example/releases/tag/v9.9.9")
            .forEach { assertNull(it, UpdateRules.release(it, project)) }
    }

    @Test fun versionsAreComparedAsNumbers() {
        assertTrue(UpdateRules.isNewer("0.10.0", "0.9.9"))
        assertTrue(UpdateRules.isNewer("1.0.0", "0.99.99"))
        assertFalse(UpdateRules.isNewer("0.1.0", "0.1.0"))
        assertFalse(UpdateRules.isNewer("0.1.9", "0.2.0"))
    }

    @Test fun aVersionIsOfferedUntilItIsInstalledOrPassedOver() {
        assertEquals("0.4.9", UpdateRules.offer("0.4.9", null, "0.4.8"))
        assertEquals("0.4.9", UpdateRules.offer("0.4.9", "0.4.8", "0.4.7"))
        assertNull(UpdateRules.offer("0.4.9", "0.4.9", "0.4.8"))
        assertNull(UpdateRules.offer("0.4.9", null, "0.4.9"))
        assertNull(UpdateRules.offer(null, null, "0.4.8"))
    }

    @Test fun oneLookADayIsEnough() {
        val hour = 60 * 60_000L
        assertTrue(UpdateRules.isDue(0, 100 * hour))
        assertFalse(UpdateRules.isDue(100 * hour, 101 * hour))
        assertTrue(UpdateRules.isDue(100 * hour, 121 * hour))
        assertTrue("the clock was set back", UpdateRules.isDue(100 * hour, 50 * hour))
    }

    @Test fun checksumFilesAreReadStrictly() {
        val sum = "ab".repeat(32)
        assertEquals(sum, UpdateRules.checksum("${sum.uppercase()} *Dejima-1.0.0.apk\n"))
        assertNull(UpdateRules.checksum("<html>not found</html>"))
        assertNull(UpdateRules.checksum(sum.dropLast(1)))
    }

    @Test fun onlyANewerDejimaFromTheSameMakerIsInstalled() {
        assertNull(UpdateRules.problem(own.copy(versionCode = 101), own))
        assertEquals(UpdateProblem.OTHER_APP, UpdateRules.problem(null, own))
        assertEquals(UpdateProblem.OTHER_APP, UpdateRules.problem(ApkIdentity("a.c", 101, setOf("me")), own))
        assertEquals(UpdateProblem.OTHER_SIGNER, UpdateRules.problem(ApkIdentity("a.b", 101, setOf("other")), own))
        assertEquals(UpdateProblem.OTHER_SIGNER, UpdateRules.problem(ApkIdentity("a.b", 101, emptySet()), own))
        assertEquals(UpdateProblem.NOT_NEWER, UpdateRules.problem(own, own))
    }

    @Test fun hyperOsTurningAnAppDownIsNotTheEnd() {
        assertTrue(ApkInstaller.mustAsk("Failure [INSTALL_FAILED_USER_RESTRICTED: Invalid apk]"))
        assertTrue(ApkInstaller.mustAsk("Failure [INSTALL_FAILED_USER_RESTRICTED: Install canceled by user]"))
        assertFalse(ApkInstaller.mustAsk("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]"))
    }
}
