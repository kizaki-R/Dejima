// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import com.kizakiworks.dejima.prefs.HookConfig
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.prefs.ListSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HookLogicTest {
    @get:Rule val dir = TemporaryFolder()

    private fun guard(boot: String) = BootGuard(File(dir.root, "boot"), boot)

    @Test fun onlyTheBrandAssistantPuttingItselfBackIsStopped() {
        val yoyo = setOf("com.hihonor.magicvoice")
        val itself = "com.hihonor.magicvoice/com.hihonor.magicvoice.voiceui.service.MagicVoiceInteractionService"
        assertTrue(AssistantGuardHook.takesItself(yoyo, itself))
        assertFalse(AssistantGuardHook.takesItself(setOf("com.android.settings"), itself))
        assertFalse(AssistantGuardHook.takesItself(emptySet(), itself))
        assertFalse(AssistantGuardHook.takesItself(yoyo, "com.google.android.googlequicksearchbox/x.Y"))
        assertFalse(AssistantGuardHook.takesItself(yoyo, null))
    }

    @Test fun restartsByTheUserNeverBlock() {
        repeat(10) {
            assertEquals(BootLevel.FULL, guard("boot$it").onStart(3))
            guard("boot$it").onFinished()
        }
    }

    @Test fun crashesStepDownToNothing() {
        val levels = List(7) { guard("same").onStart(3).also { guard("same").onFinished() } }
        assertEquals(
            listOf(
                BootLevel.FULL, BootLevel.FULL, BootLevel.STATUS_ONLY, BootLevel.STATUS_ONLY,
                BootLevel.NOTHING, BootLevel.NOTHING, BootLevel.NOTHING,
            ),
            levels,
        )
    }

    @Test fun tryingOutSwitchesWithQuickRestartsNeverBlocks() {
        repeat(6) {
            assertEquals(BootLevel.FULL, guard("same").onStart(it))
            guard("same").onFinished()
        }
        // The last choice crashes: the count starts there and still ends in the block.
        val levels = List(3) { guard("same").onStart(6).also { guard("same").onFinished() } }
        assertEquals(listOf(BootLevel.FULL, BootLevel.FULL, BootLevel.STATUS_ONLY), levels)
    }

    @Test fun anUnreadableConfigurationIsNotAChange() {
        guard("same").onStart(3)
        guard("same").onStart(null)
        assertEquals(BootLevel.STATUS_ONLY, guard("same").onStart(3))
    }

    @Test fun stateOfAnOlderVersionIsUnderstood() {
        File(dir.root, "boot").writeText("same 1 0 3")
        assertEquals(BootLevel.STATUS_ONLY, guard("next").onStart(3))
        File(dir.root, "boot").writeText("same 1 1")
        assertEquals(BootLevel.STATUS_ONLY, guard("same").onStart(3))
    }

    @Test fun startsThatNeverFinishCountToo() {
        val levels = List(3) { guard("boot$it").onStart(3) }
        assertEquals(listOf(BootLevel.FULL, BootLevel.FULL, BootLevel.STATUS_ONLY), levels)
    }

    @Test fun crashLongAfterAStableStartIsForgiven() {
        repeat(5) {
            assertEquals(BootLevel.FULL, guard("same").onStart(3))
            guard("same").onFinished()
            guard("same").onStable()
        }
    }

    /** A temporary root keeps the boot id forever, so only a stable start tells the user from a crash. */
    @Test fun aRestartAfterAStableStartIsNotACrash() {
        guard("same").onStart(3)
        guard("same").onFinished()
        guard("same").onStable()
        val quick = List(3) { guard("same").onStart(3).also { guard("same").onFinished() } }
        // One quick restart by hand is fine. A second one still looks like a crash.
        assertEquals(listOf(BootLevel.FULL, BootLevel.FULL, BootLevel.STATUS_ONLY), quick)
    }

    @Test fun blockStaysUntilTheUserChangesSomething() {
        repeat(3) { guard("same").onStart(3) }
        guard("same").onFinished()
        assertEquals(BootLevel.STATUS_ONLY, guard("next").onStart(3))
        guard("next").onFinished()
        // An unreadable configuration must not erase the block.
        assertEquals(BootLevel.STATUS_ONLY, guard("third").onStart(null))
        guard("third").onFinished()
        assertEquals(BootLevel.STATUS_ONLY, guard("fourth").onStart(3))
        assertTrue(guard("").isBlocked())
        guard("fourth").onFinished()
        assertEquals(BootLevel.FULL, guard("fifth").onStart(4))
        assertFalse(guard("").isBlocked())
    }

    @Test fun unreadableConfigurationCannotLoopForever() {
        val levels = List(4) { guard("same").onStart(null) }
        assertEquals(listOf(BootLevel.STATUS_ONLY, BootLevel.STATUS_ONLY, BootLevel.NOTHING, BootLevel.NOTHING), levels)
        // One good start without any hook, and the next one may try again.
        guard("same").onFinished()
        assertEquals(BootLevel.FULL, guard("next").onStart(3))
    }

    @Test fun noStorageMeansNoHooks() {
        assertEquals(BootLevel.NOTHING, BootGuard(File(dir.root, "missing/boot"), "a").onStart(1))
    }

    @Test fun pushTargetMustBeExplicitAndConsistent() {
        assertEquals("a.b", PushTrust.explicitTarget("a.b", null))
        assertEquals("a.b", PushTrust.explicitTarget("a.b", "a.b"))
        assertNull(PushTrust.explicitTarget("a.b", "c.d"))
        assertNull(PushTrust.explicitTarget(null, null))
        assertNull(PushTrust.explicitTarget(PushTrust.GMS, null))
    }

    @Test fun stealthOnlyAffectsPickedApps() {
        val config = HookConfig(flags = setOf(HookFlags.HIDE_DEVELOPER), stealthApps = setOf("bank"))
        val hidden = StealthRules.hiddenFrom(config, 10_100, setOf("bank"))
        assertEquals("0", hidden["adb_enabled"])
        assertNull(hidden["airplane_mode_on"])
        // Accessibility is a separate, explicit choice.
        assertNull(hidden["accessibility_enabled"])
        assertTrue(StealthRules.hiddenFrom(config, 10_100, setOf("other")).isEmpty())
        assertTrue(StealthRules.hiddenFrom(config.copy(flags = emptySet()), 10_100, setOf("bank")).isEmpty())
        // The system itself must always see the truth, also for a second user.
        assertTrue(StealthRules.hiddenFrom(config, 1_000, setOf("bank")).isEmpty())
        assertTrue(StealthRules.hiddenFrom(config, 1_001_000, setOf("bank")).isEmpty())
    }

    @Test fun otherWaysToReadAreCovered() {
        val hidden = mapOf("adb_enabled" to "0")
        assertEquals(listOf("adb_enabled=0", "x=1"), StealthRules.rewriteList(listOf("adb_enabled=1", "x=1"), hidden))
        val full = StealthRules.rewriteRow(arrayOf("_id", "name", "value"), arrayOf("7", "adb_enabled", "1"), null, hidden)
        assertEquals(listOf("7", "adb_enabled", "0"), full.toList())
        assertEquals(listOf<String?>("0"), StealthRules.rewriteRow(arrayOf("value"), arrayOf("1"), "adb_enabled", hidden).toList())
        assertEquals(listOf<String?>("1"), StealthRules.rewriteRow(arrayOf("value"), arrayOf("1"), "x", hidden).toList())
    }

    @Test fun wrongReturnTypesAreRefused() {
        val size = String::class.java.getMethod("length")
        assertFalse(size.canReturn(null))
        assertFalse(size.canReturn(true))
        assertTrue(size.canReturn(1))
        assertTrue(String::class.java.getMethod("trim").canReturn(null))
    }

    @Test fun listKeepsForeignEntries() {
        assertEquals("x.y, com.google.android.gms", ListSetting.add("x.y", listOf(PushTrust.GMS)))
        assertNull(ListSetting.add("x.y,com.google.android.gms", listOf(PushTrust.GMS)))
        assertEquals("a.b", ListSetting.add("null", listOf("a.b")))
        assertEquals("x.y", ListSetting.remove("x.y, a.b", "a.b"))
        assertNull(ListSetting.remove("x.y", "a.b"))
    }

    @Test fun rateLimitStopsWriteWars() {
        val limit = RateLimit(maxPerHour = 3, minGapMs = 100)
        assertTrue(limit.tryAcquire(0))
        assertFalse(limit.tryAcquire(50))
        assertTrue(limit.tryAcquire(200))
        assertTrue(limit.tryAcquire(400))
        assertFalse(limit.tryAcquire(10_000))
        assertTrue(limit.tryAcquire(3_700_000))
    }
}
