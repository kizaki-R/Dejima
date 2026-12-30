// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.privilege.FeatureState

/** What may be repaired together with other things: only what nobody has to read about first. */
object SafeFix {
    fun includes(feature: Feature, state: FeatureState?): Boolean {
        val way = state?.strategy ?: return false
        // With an explanation it takes something else first, and applying the same again would change nothing.
        return state.health.state in OPEN && state.health.detailRes == null && way.missing.isEmpty() && way.support in CONFIRMED && way.risk == Risk.LOW &&
            !way.needsReboot && way.warningRes == null && feature.warningRes == null && !feature.temporary && !state.needsSelection &&
            // Extras are only repaired when they were applied and the system has changed them back since. A list of apps
            // alone says nothing, because it stays after the user has undone the feature.
            (feature.partOfCheckup || state.applied)
    }

    private val CONFIRMED = setOf(SupportLevel.VERIFIED, SupportLevel.STANDARD)
    private val OPEN = setOf(HealthState.WARNING, HealthState.CRITICAL)
}
