// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.privilege.FeatureState

/** Where a feature belongs on a page. */
enum class Place(val tone: Tone) {
    ATTENTION(Tone.WARN),
    APPLIED(Tone.DONE),
    GOOD(Tone.GOOD),
    OFF(Tone.OFF),
    LOCKED(Tone.LOCKED),
    UNSUPPORTED(Tone.OFF),
}

private val OPEN = setOf(HealthState.WARNING, HealthState.CRITICAL)

val FeatureState.locked: Boolean get() = strategy?.missing?.isNotEmpty() == true

/** Nothing is known until the first check has been through. */
val FeatureState.pending: Boolean get() = this == FeatureState()

fun placeOf(feature: Feature, state: FeatureState, mode: WorkingMode): Place = when {
    state.health.state == HealthState.UNSUPPORTED && !state.applied -> Place.UNSUPPORTED
    state.applied -> if (state.leftOver || state.health.state in OPEN && !state.rebootPending) Place.ATTENTION else Place.APPLIED
    // An optional extra that is not in use is no problem.
    feature.partOfCheckup && state.health.state in OPEN && !state.rebootPending && !state.outOfReach(mode) -> Place.ATTENTION
    state.health.state == HealthState.HEALTHY || state.health.state == HealthState.NOT_NEEDED -> Place.GOOD
    state.locked -> Place.LOCKED
    else -> Place.OFF
}

/** Only the other mode can do it. Whoever picked this one knows, and is not to be reminded. */
fun FeatureState.outOfReach(mode: WorkingMode): Boolean = needsFull(strategy?.missing.orEmpty(), mode)

/** The app to install first, where nothing can be applied without it. */
val FeatureState.appNeeded: String? get() = health.getApp.takeIf { health.blocks }

/** There is something to apply, and it can be applied right now. */
fun canApply(state: FeatureState): Boolean {
    val way = state.strategy ?: return false
    val done = state.health.state == HealthState.HEALTHY || state.health.state == HealthState.NOT_NEEDED
    return !state.health.blocks && way.support.canApply && way.missing.isEmpty() && !state.needsSelection && (state.leftOver || !done && !state.rebootPending)
}

private val CHECKUP = listOf("push_night", "google_core", "push_google", "google_region")

/** What most often needs a hand comes first. The last one is missing in Shizuku mode, so the others keep their places. */
fun <T> checkupOrder(items: List<T>, id: (T) -> String): List<T> = items.sortedBy { item -> CHECKUP.indexOf(id(item)).let { if (it < 0) CHECKUP.size else it } }

/** One way of grouping the features of a tab. */
class Shelf(val key: String, val zone: Zone, val places: Set<Place>)

/** Looks differ in what they put together. The instrument only asks whether there is power on the line. */
fun shelves(style: UiStyle): List<Shelf> = when (style) {
    UiStyle.GLASS, UiStyle.LIST -> listOf(
        Shelf("attention", Zone.ATTENTION, setOf(Place.ATTENTION)),
        Shelf("good", Zone.READY, setOf(Place.APPLIED, Place.GOOD)),
        Shelf("off", Zone.READY, setOf(Place.OFF)),
        Shelf("locked", Zone.LOCKED, setOf(Place.LOCKED)),
    )
    UiStyle.INSTRUMENT, UiStyle.INSTRUMENT_GLASS -> listOf(
        Shelf("live", Zone.READY, setOf(Place.ATTENTION, Place.APPLIED, Place.GOOD, Place.OFF)),
        Shelf("locked", Zone.LOCKED, setOf(Place.LOCKED)),
    )
    UiStyle.BLOCKS -> listOf(
        Shelf("attention", Zone.ATTENTION, setOf(Place.ATTENTION)),
        Shelf("applied", Zone.APPLIED, setOf(Place.APPLIED)),
        Shelf("ready", Zone.READY, setOf(Place.GOOD, Place.OFF)),
        Shelf("locked", Zone.LOCKED, setOf(Place.LOCKED)),
    )
} + Shelf("unsupported", Zone.OTHER, setOf(Place.UNSUPPORTED))

/** Whether only the other mode has what is missing. */
fun needsFull(missing: Set<Capability>, mode: WorkingMode): Boolean =
    mode == WorkingMode.BASIC && missing.any { it == Capability.ROOT || it == Capability.BOOT_MODULE || it == Capability.HOOK_SYSTEM }

/** What each mode could do on this phone, whether or not it is ready. */
fun usableIn(mode: WorkingMode, feature: Feature, state: FeatureState): Boolean {
    if (state.health.state == HealthState.UNSUPPORTED) return false
    val reach = if (mode == WorkingMode.FULL) Capability.entries.toSet() else setOf(Capability.APP, Capability.SECURE_SETTINGS, Capability.SHELL)
    return feature.strategies.any { reach.containsAll(it.requires) }
}
