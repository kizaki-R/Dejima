// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.OptionSpec
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.Strategy
import com.kizakiworks.dejima.api.SupportLevel

internal class Way(
    override val id: String,
    override val titleRes: Int,
    override val requires: Set<Capability>,
    override val risk: Risk = Risk.LOW,
    override val needsReboot: Boolean = false,
    override val warningRes: Int? = null,
    private val support: (FeatureContext) -> SupportLevel = { SupportLevel.STANDARD },
    private val changes: suspend (FeatureContext) -> List<Change>,
) : Strategy {
    override fun support(ctx: FeatureContext) = support.invoke(ctx)
    override suspend fun changes(ctx: FeatureContext) = changes.invoke(ctx)
}

internal class Definition(
    override val id: String,
    override val category: FeatureCategory,
    override val titleRes: Int,
    override val descriptionRes: Int,
    override val strategies: List<Strategy>,
    override val picksApps: Boolean = false,
    override val selectionKey: String = id,
    override val options: List<OptionSpec> = emptyList(),
    override val warningRes: Int? = null,
    override val temporary: Boolean = false,
    override val appFilter: AppFilter = AppFilter.USER,
    override val partOfCheckup: Boolean = false,
    private val diagnose: suspend (FeatureContext) -> Health? = { null },
) : Feature {
    override suspend fun diagnose(ctx: FeatureContext) = diagnose.invoke(ctx)
}

/** Settings can be written through the shell, or by the app itself once it holds the permission. */
internal fun settingWays(
    support: (FeatureContext) -> SupportLevel = { SupportLevel.STANDARD },
    changes: suspend (FeatureContext) -> List<Change>,
) = listOf(
    Way("shell", R.string.way_shell, setOf(Capability.SHELL), support = support, changes = changes),
    Way("permission", R.string.way_permission, setOf(Capability.SECURE_SETTINGS), support = support, changes = changes),
)

internal fun global(key: String) = SettingCell(SettingsNamespace.GLOBAL, key)
internal fun secure(key: String) = SettingCell(SettingsNamespace.SECURE, key)
internal fun system(key: String) = SettingCell(SettingsNamespace.SYSTEM, key)

internal fun FeatureContext.choice(feature: String, spec: OptionSpec): String {
    val stored = option(feature, spec.key)
    // A value from an edited backup file must be one of the offered ones.
    return spec.choices.firstOrNull { it.value == stored }?.value ?: spec.choices.first().value
}

/** Brand restrictions only exist on mainland systems; international ones of the same brand need no treatment. */
internal fun FeatureContext.brandSupport(vararg roms: String): SupportLevel = when {
    device.region == RomRegion.GLOBAL -> SupportLevel.NOT_NEEDED
    device.romId in roms -> SupportLevel.POSSIBLE
    device.romId == "generic" -> SupportLevel.NOT_NEEDED
    else -> SupportLevel.UNSUPPORTED
}

/** For ways that may work on other systems too, but were only tried on this one. */
internal fun triedOnMagicOs11(ctx: FeatureContext) = if (ctx.seenOnMagicOs11()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE

/** For ways that were tried on every phone Dejima was tested with. */
internal fun triedOnAll(ctx: FeatureContext) =
    if (ctx.seenOnMagicOs11() || ctx.seenOnHyperOs4() || ctx.seenOnColorOs16()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE

/** Ways that were tried on a phone with exactly this system. */
internal fun FeatureContext.seenOnMagicOs11() = device.romId == "magicos" && "11.0.0" in device.romVersion.orEmpty()

internal fun FeatureContext.seenOnHyperOs4() =
    device.romId == "hyperos" && device.region == RomRegion.CHINA && device.romVersion.orEmpty().removePrefix("OS").startsWith("4.0.")

internal fun FeatureContext.seenOnColorOs16() =
    device.romId == "coloros" && device.region == RomRegion.CHINA && device.romVersion.orEmpty().startsWith("V16.")

/** Not "unsupported": the phone can do it as soon as the app is there. */
internal fun FeatureContext.missing(pkg: String, text: Int): Health? =
    if (isInstalled(pkg)) null else Health(HealthState.WARNING, pkg, text, getApp = pkg, blocks = true)

internal object Google {
    const val GMS = "com.google.android.gms"
    const val GSF = "com.google.android.gsf"
    const val PLAY = "com.android.vending"
    const val APP = "com.google.android.googlequicksearchbox"
    const val TTS = "com.google.android.tts"
    const val VOICE = "$APP/com.google.android.voiceinteraction.GsaVoiceInteractionService"

    /** Speech recognition moved out of the Google app into the app that also reads aloud. */
    val RECOGNIZERS = listOf(
        "$TTS/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService",
        "$APP/com.google.android.voicesearch.serviceapi.GoogleRecognitionService",
    )
    const val KEYBOARD = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME"
    const val PASSKEYS = "$GMS/com.google.android.gms.auth.api.credentials.credman.service.PasswordAndPasskeyService"
    const val AUTOFILL = "$GMS/com.google.android.gms.autofill.service.AutofillService"
    const val CN_MARKER = "cn.google.services"
}
