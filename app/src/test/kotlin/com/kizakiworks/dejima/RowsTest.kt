// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.Strategy
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.privilege.FeatureState
import com.kizakiworks.dejima.privilege.StrategyInfo
import com.kizakiworks.dejima.ui.Place
import com.kizakiworks.dejima.ui.ThemeChoice
import com.kizakiworks.dejima.ui.UiStyle
import com.kizakiworks.dejima.ui.appNeeded
import com.kizakiworks.dejima.ui.canApply
import com.kizakiworks.dejima.ui.checkupOrder
import com.kizakiworks.dejima.ui.needsFull
import com.kizakiworks.dejima.ui.pending
import com.kizakiworks.dejima.ui.placeOf
import com.kizakiworks.dejima.ui.shelves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowsTest {
    private class Item(override val partOfCheckup: Boolean) : Feature {
        override val id = "x"
        override val category = FeatureCategory.PUSH
        override val titleRes = 0
        override val descriptionRes = 0
        override val strategies = emptyList<Strategy>()
    }

    private val basic = Item(true)
    private val extra = Item(false)

    private fun way(vararg missing: Capability, support: SupportLevel = SupportLevel.VERIFIED) = StrategyInfo("w", 0, support, Risk.LOW, false, missing.toSet())
    private fun state(health: HealthState, way: StrategyInfo? = way(), applied: Boolean = false) = FeatureState(Health(health), way, applied = applied)

    @Test fun aMissingAppIsAskedForOnlyWhereNothingWorksWithoutIt() {
        val missing = FeatureState(Health(HealthState.WARNING, getApp = "app", blocks = true), way())
        assertFalse(canApply(missing))
        assertEquals("app", missing.appNeeded)
        assertEquals(Place.OFF, placeOf(extra, missing, WorkingMode.FULL))
        assertEquals(Place.ATTENTION, placeOf(extra, missing.copy(applied = true), WorkingMode.FULL))
        // It would only last longer with the app, so applying comes first.
        val shortLived = FeatureState(Health(HealthState.WARNING, getApp = "app"), way())
        assertEquals(null, shortLived.appNeeded)
        assertTrue(canApply(shortLived))
    }

    @Test fun onlyTheCheckupTurnsAnOpenItemIntoAProblem() {
        assertEquals(Place.ATTENTION, placeOf(basic, state(HealthState.CRITICAL), WorkingMode.FULL))
        assertEquals(Place.OFF, placeOf(extra, state(HealthState.WARNING), WorkingMode.FULL))
    }

    @Test fun aProblemStaysOneWhenItCannotBeFixedYet() {
        assertEquals(Place.ATTENTION, placeOf(basic, state(HealthState.WARNING, way(Capability.ROOT)), WorkingMode.FULL))
        assertEquals(Place.LOCKED, placeOf(extra, state(HealthState.WARNING, way(Capability.ROOT)), WorkingMode.FULL))
    }

    @Test fun whatOnlyTheOtherModeCanDoIsNoProblem() {
        val state = state(HealthState.WARNING, way(Capability.ROOT))
        assertEquals(Place.LOCKED, placeOf(basic, state, WorkingMode.BASIC))
        // Shizuku that is not running is still something to look after.
        assertEquals(Place.ATTENTION, placeOf(basic, state(HealthState.WARNING, way(Capability.SHELL)), WorkingMode.BASIC))
        assertEquals(Place.ATTENTION, placeOf(basic, state.copy(applied = true), WorkingMode.BASIC))
    }

    @Test fun whatWasAppliedStaysInUseUntilItStopsWorking() {
        assertEquals(Place.APPLIED, placeOf(extra, state(HealthState.HEALTHY, applied = true), WorkingMode.FULL))
        // Nothing can be read without the access it was applied with, but it is still in place.
        assertEquals(Place.APPLIED, placeOf(extra, state(HealthState.UNKNOWN, way(Capability.SHELL), true), WorkingMode.FULL))
        assertEquals(Place.ATTENTION, placeOf(extra, state(HealthState.WARNING, applied = true), WorkingMode.FULL))
        assertEquals(Place.APPLIED, placeOf(extra, state(HealthState.WARNING, applied = true).copy(rebootPending = true), WorkingMode.FULL))
        assertEquals(Place.ATTENTION, placeOf(extra, state(HealthState.HEALTHY, applied = true).copy(leftOver = true), WorkingMode.FULL))
    }

    @Test fun nothingIsOfferedThatCannotBeDone() {
        assertTrue(canApply(state(HealthState.WARNING)))
        assertFalse(canApply(state(HealthState.WARNING, way(Capability.ROOT))))
        assertFalse(canApply(state(HealthState.WARNING, way(support = SupportLevel.UNSUPPORTED))))
        assertFalse(canApply(state(HealthState.WARNING).copy(needsSelection = true)))
        assertFalse(canApply(state(HealthState.HEALTHY)))
        assertFalse(canApply(state(HealthState.WARNING).copy(rebootPending = true)))
        assertTrue(canApply(state(HealthState.HEALTHY, applied = true).copy(leftOver = true)))
        assertFalse(canApply(FeatureState()))
        assertTrue(FeatureState().pending)
    }

    @Test fun theCheckupLosesItsLastItemAndNoOther() {
        val all = listOf("google_region", "push_google", "push_night", "google_core")
        val full = checkupOrder(all) { it }
        assertEquals("push_night", full.first())
        assertEquals(full.dropLast(1), checkupOrder(all - "google_region") { it })
        assertEquals("new", checkupOrder(all + "new") { it }.last())
    }

    @Test fun everyLookShowsEveryFeatureOnce() = UiStyle.entries.forEach { style ->
        assertEquals(Place.entries.sorted(), shelves(style).flatMap { it.places }.sorted())
    }

    @Test fun onlyTheBasicModeCanBeTooSmall() {
        assertTrue(needsFull(setOf(Capability.HOOK_SYSTEM), WorkingMode.BASIC))
        assertFalse(needsFull(setOf(Capability.SHELL), WorkingMode.BASIC))
        assertFalse(needsFull(setOf(Capability.HOOK_SYSTEM), WorkingMode.FULL))
    }

    @Test fun anUnknownStyleFallsBackToTheDefault() {
        assertEquals(UiStyle.GLASS, UiStyle.of(null))
        assertEquals(UiStyle.GLASS, UiStyle.of("OLD"))
        assertEquals(UiStyle.LIST, UiStyle.of("LIST"))
    }

    @Test fun onlyGeekStartsDark() {
        UiStyle.entries.forEach { assertEquals(if (it.geek) ThemeChoice.DARK else ThemeChoice.LIGHT, ThemeChoice.of(null, it)) }
        assertEquals(ThemeChoice.DARK, ThemeChoice.of("DARK", UiStyle.GLASS))
        assertEquals(ThemeChoice.SYSTEM, ThemeChoice.of("SYSTEM", UiStyle.INSTRUMENT))
    }
}
