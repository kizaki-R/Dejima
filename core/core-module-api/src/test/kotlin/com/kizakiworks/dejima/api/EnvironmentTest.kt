package com.kizakiworks.dejima.api

import org.junit.Assert.assertEquals
import org.junit.Test

class EnvironmentTest {
    private val all = EnvironmentStatus(
        shizuku = ShizukuState.READY, shizukuUid = 0, rootGranted = true, hasSecureSettings = true,
        bootModuleActive = true, lsposedConnected = true, systemHookLoaded = true,
    )

    @Test fun modeIsACeiling() {
        assertEquals(setOf(Capability.APP, Capability.SECURE_SETTINGS), all.copy(mode = WorkingMode.BASIC).capabilities)
        assertEquals(
            setOf(Capability.APP, Capability.SECURE_SETTINGS, Capability.SHELL, Capability.HOOK_SYSTEM),
            all.copy(mode = WorkingMode.SHIZUKU).capabilities,
        )
        assertEquals(Capability.entries.toSet(), all.copy(mode = WorkingMode.ROOT).capabilities)
    }

    @Test fun rootModeWithoutGrantGivesNothing() {
        val env = EnvironmentStatus(mode = WorkingMode.ROOT, shizuku = ShizukuState.READY, bootModuleActive = true)
        assertEquals(setOf(Capability.APP), env.capabilities)
    }

    @Test fun connectedManagerAloneIsNotAWorkingHook() {
        val env = all.copy(mode = WorkingMode.ROOT, systemHookLoaded = false)
        assertEquals(false, Capability.HOOK_SYSTEM in env.capabilities)
    }
}
