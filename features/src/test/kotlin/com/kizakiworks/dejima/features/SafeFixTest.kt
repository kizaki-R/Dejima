// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.privilege.FeatureState
import com.kizakiworks.dejima.privilege.StrategyInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeFixTest {
    private val way = StrategyInfo("shell", 0, SupportLevel.STANDARD, Risk.LOW, needsReboot = false, missing = emptySet())
    private val open = FeatureState(Health(HealthState.WARNING), way)

    private fun includes(id: String, state: FeatureState?) = SafeFix.includes(allFeatures().single { it.id == id }, state)

    @Test fun takesHarmlessThingsOfTheCheckup() {
        assertTrue(includes("push_google", open))
        assertFalse(includes("push_google", open.copy(health = Health(HealthState.HEALTHY))))
        assertFalse(includes("push_google", null))
    }

    @Test fun leavesOutEverythingThatNeedsADecision() {
        listOf(
            way.copy(risk = Risk.MEDIUM), way.copy(needsReboot = true), way.copy(warningRes = 1),
            way.copy(missing = setOf(Capability.ROOT)), way.copy(support = SupportLevel.UNSUPPORTED), way.copy(support = SupportLevel.POSSIBLE),
        ).forEach { assertFalse(it.toString(), includes("push_google", open.copy(strategy = it))) }
    }

    @Test fun leavesOutWhatTakesSomethingElseFirst() {
        assertFalse(includes("google_core", open.copy(health = Health(HealthState.CRITICAL, detailRes = 1))))
        assertFalse(includes("google_power_key", open.copy(health = Health(HealthState.WARNING, detailRes = 1), applied = true)))
    }

    @Test fun extrasNeedToBeWantedFirst() {
        assertFalse(includes("tool_keyboard", open))
        assertTrue(includes("tool_keyboard", open.copy(applied = true)))
        // It comes with a warning.
        assertFalse(includes("tool_dns", open.copy(applied = true)))
        assertFalse(includes("push_apps_background", open))
        assertTrue(includes("push_apps_background", open.copy(applied = true)))
        assertFalse(includes("push_apps_background", open.copy(applied = true, needsSelection = true)))
        // Meant to be used for a moment only.
        assertFalse(includes("tool_tablet_view", open.copy(applied = true)))
    }
}
