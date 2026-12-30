// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

enum class FeatureCategory { PUSH, GOOGLE, SYSTEM, TOOLBOX }

enum class Risk { LOW, MEDIUM, HIGH }

enum class HealthState { HEALTHY, WARNING, CRITICAL, UNKNOWN, UNSUPPORTED, NOT_NEEDED }

/** How sure we are that a strategy works on this exact system. Shown to the user as is. */
enum class SupportLevel {
    /** Confirmed on a real device running this ROM version. */
    VERIFIED,

    /** Uses a documented Android mechanism that is shared by all brands. */
    STANDARD,

    /** The needed parts exist, but nobody has confirmed the result here. Off by default. */
    POSSIBLE,
    UNSUPPORTED,
    NOT_NEEDED;

    val canApply: Boolean get() = this == VERIFIED || this == STANDARD || this == POSSIBLE
}

data class DeviceInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val sdk: Int,
    val fingerprint: String,
    val romId: String,
    val romName: String,
    val romVersion: String?,
    val region: RomRegion,
    /** Physical pixels of the shorter screen edge. */
    val shortEdgePx: Int = 0,
    /** The name it is sold under, where the brand says so. */
    val marketName: String? = null,
) {
    /** What people call the phone. The model is often only a number. */
    val phoneName: String get() = marketName ?: model

    /** Name and version for display. Some brands repeat the name in the version, as in "MagicOS_11.0.0". */
    val systemLabel: String
        get() = "$romName ${romVersion.orEmpty().removePrefix(romName.substringAfterLast(' ')).trimStart('_', ' ')}".trim()
}

/** The region of the installed system, which may differ from the hardware's market. */
enum class RomRegion { CHINA, GLOBAL, UNKNOWN }

interface FeatureContext {
    val device: DeviceInfo
    val env: EnvironmentStatus

    /** User picks for list based features, for example which apps to protect. */
    fun selection(key: String): Set<String>
    fun option(featureId: String, key: String): String?
    fun isInstalled(pkg: String): Boolean
    fun hasSystemFeature(name: String): Boolean

    /** The service exists and is switched on. */
    fun hasService(component: String): Boolean

    fun holdsPermission(pkg: String, permission: String): Boolean
    /** What the system files fail to grant Google Play services, or null when they cannot be read. */
    val missingGoogleConfig: List<String>?

    /** The system brings its own addresses for the connection check, and Android then ignores the ones in its settings. */
    val fixedConnectivityCheck: Boolean
    /** The window for picking passkeys that the phone maker has named. Empty for none, null when that is not known. */
    val passkeyWindow: String?
    /** The keyboards inside an app, in the form Android uses to name them. */
    fun keyboards(pkg: String): List<String>
    /** The brand's own assistants that are installed and switched on. */
    val brandAssistants: List<String>
    /** The same, including those that are switched off. */
    val installedAssistants: List<String>
    /** False for everything the phone needs to start, to be unlocked or to stay reachable. */
    fun mayDisable(pkg: String): Boolean
    /** Undone since the phone was started. What only changes with a restart still looks as if it were applied. */
    fun undoneSinceStart(featureId: String): Boolean
    suspend fun read(cell: Cell): CellRead
}

data class Health(
    val state: HealthState,
    val detail: String? = null,
    val detailRes: Int? = null,
    /** Settings in place and settings in total. */
    val progress: Pair<Int, Int>? = null,
    /** The package of an app that is needed and can be had from the Play Store. */
    val getApp: String? = null,
    /** Applying would do nothing useful, or harm, before this is solved. */
    val blocks: Boolean = false,
)

enum class AppFilter { USER, SYSTEM, KEYBOARD }

/** A setting of a feature. The first choice is the default. */
data class OptionSpec(val key: String, val titleRes: Int, val choices: List<OptionChoice>)

/** [label] is for names that are the same in every language, such as a server address. */
data class OptionChoice(val value: String, val label: String? = null, val labelRes: Int? = null)

interface Strategy {
    val id: String
    val titleRes: Int
    val requires: Set<Capability>
    val risk: Risk get() = Risk.LOW
    val needsReboot: Boolean get() = false

    /** What the user gives up with this way in particular. */
    val warningRes: Int? get() = null

    fun support(ctx: FeatureContext): SupportLevel = SupportLevel.STANDARD

    /** Everything this strategy would change. Empty means nothing to do with the current selection. */
    suspend fun changes(ctx: FeatureContext): List<Change>
}

interface Feature {
    val id: String
    val category: FeatureCategory
    val titleRes: Int
    val descriptionRes: Int

    /** Ordered from least to most invasive. */
    val strategies: List<Strategy>

    /** Needs the user to pick apps first. */
    val picksApps: Boolean get() = false

    /** Features with the same key share one list of picked apps. */
    val selectionKey: String get() = id

    val options: List<OptionSpec> get() = emptyList()

    /** Shown before applying, for side effects the user would not expect. */
    val warningRes: Int? get() = null

    /** Put back on the next start even if the user forgets. */
    val temporary: Boolean get() = false

    /** The pick list for this feature, for example only system apps. */
    val appFilter: AppFilter get() = AppFilter.USER

    /** Counts towards the check-up. Optional extras must not lower anyone's result. */
    val partOfCheckup: Boolean get() = false

    /** Null lets the default check (are all changes already in place) decide. */
    suspend fun diagnose(ctx: FeatureContext): Health? = null
}

object StrategySelector {
    const val OPTION = "strategy"

    fun usable(feature: Feature, ctx: FeatureContext): List<Strategy> = feature.strategies
        .filter { ctx.env.capabilities.containsAll(it.requires) && it.support(ctx).canApply }

    /** The user's own choice, else the lowest risk; ties go to the better supported, then the declared order. */
    fun select(feature: Feature, ctx: FeatureContext): Strategy? {
        val usable = usable(feature, ctx)
        val wanted = ctx.option(feature.id, OPTION)
        return usable.firstOrNull { it.id == wanted } ?: usable.minWithOrNull(compareBy({ it.risk }, { it.support(ctx) }))
    }

    /** The best strategy the user could unlock, used to explain what is missing. */
    fun locked(feature: Feature, ctx: FeatureContext): Strategy? = feature.strategies
        .filter { it.support(ctx).canApply && !ctx.env.capabilities.containsAll(it.requires) }
        .minByOrNull { way ->
            // LSPosed needs root itself, so it is never the shorter way for somebody who has neither.
            (way.requires - ctx.env.capabilities).sumOf { if (it == Capability.HOOK_SYSTEM) 2L else 1L }
        }
}
