// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory.GOOGLE
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.OptionChoice
import com.kizakiworks.dejima.api.OptionSpec
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PasskeyHelperCell
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.RoleCell
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.privilege.AppFlags
import com.kizakiworks.dejima.privilege.HonorNavigation
import com.kizakiworks.dejima.rootmodule.ModuleLayout

internal fun googleFeatures(): List<Feature> = listOf(
    Definition(
        "google_assistant", GOOGLE, R.string.google_assistant_title, R.string.google_assistant_text,
        diagnose = { it.missing(Google.APP, R.string.google_app_missing) ?: lostOnRestart(it) },
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL), support = ::assistantSupport, changes = ::assistant),
            Way(
                "keep", R.string.way_hook, setOf(Capability.SHELL, Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = ::triedYoyoSupport,
            ) { ctx -> listOf(Change(HookFlagCell(HookFlags.KEEP_ASSISTANT), "1")) + assistant(ctx) },
            Way(
                "without_yoyo", R.string.way_without_yoyo, setOf(Capability.SHELL), Risk.MEDIUM,
                warningRes = R.string.google_assistant_yoyo_warning,
                support = ::triedYoyoSupport,
            ) { ctx -> listOf(Change(PackageStateCell(YOYO), "disabled")) + assistant(ctx) },
        ),
    ),
    Definition(
        "google_power_key", GOOGLE, R.string.google_power_title, R.string.google_power_text,
        options = listOf(POWER_TARGET),
        diagnose = { ctx ->
            val target = ctx.choice("google_power_key", POWER_TARGET)
            when {
                target != Google.APP && ctx.device.romId !in QUIET_POWER_KEY ->
                    Health(HealthState.WARNING, detailRes = R.string.google_power_default_only, blocks = true)
                target == WatchList.CIRCLE_TO_SEARCH -> ctx.missing(Google.APP, R.string.google_app_missing)
                    // Whoever is the assistant is asked for it.
                    ?: Health(HealthState.WARNING, detailRes = R.string.google_navigation_assistant, blocks = true)
                        .takeIf { (ctx.read(secure("voice_interaction_service")) as? CellRead.Known)?.value != Google.VOICE }
                target != Google.APP -> missingTarget(ctx, target)
                // The others open whatever assistant the user has picked.
                ctx.device.romId in setOf("hyperos", "coloros", "originos") -> ctx.missing(Google.APP, R.string.google_app_missing) ?: brandAnswers(ctx)
                else -> brandAnswers(ctx)
            }
        },
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL),
                support = { if (opensByDejima(it)) SupportLevel.UNSUPPORTED else powerSettingSupport(it) },
            ) { ctx ->
                // HyperOS has a setting of its own, ignores the one of Android and clears that one on every start.
                if (ctx.device.romId == "hyperos") listOf(Change(system("long_press_power_key"), "launch_google_search"))
                // 5 means "start the default assistant".
                else listOf(Change(global("power_button_long_press"), "5"))
            },
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = {
                    when {
                        opensByDejima(it) || it.device.romId !in setOf("hyperos", "coloros", "originos") || !it.hasService(Google.VOICE) -> SupportLevel.UNSUPPORTED
                        it.seenOnHyperOs4() || it.seenOnColorOs16() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
            ) { listOf(Change(HookFlagCell(HookFlags.POWER_KEY_ASSISTANT), "1")) },
            // The system starts its own assistant whatever the settings say, so that one is ended and Google opened.
            Way(
                "watch", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM, warningRes = R.string.google_power_watch,
                support = {
                    when {
                        it.device.romId != "coloros" || !opensByDejima(it) && !it.hasService(Google.VOICE) -> SupportLevel.UNSUPPORTED
                        it.seenOnColorOs16() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
            ) { ctx -> powerKey(ctx) + comesBack(ctx) },
            // These can be told to do nothing, which leaves the key to Dejima. The power menu comes after three seconds as ever.
            Way(
                "own", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM, warningRes = R.string.google_power_own,
                support = {
                    when {
                        !opensByDejima(it) || it.device.romId !in setOf("hyperos", "magicos") -> SupportLevel.UNSUPPORTED
                        it.seenOnHyperOs4() || it.seenOnMagicOs11() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
            ) { ctx ->
                // HyperOS takes any name it does not know for a function without effect. "none" would bring the power menu at once.
                val quiet = if (ctx.device.romId == "hyperos") Change(system("long_press_power_key"), "dejima") else Change(global("power_button_long_press"), "0")
                (keepAwake(ctx) + powerKey(ctx) + quiet + comesBack(ctx)).distinct()
            },
        ),
    ),
    Definition(
        "google_navigation", GOOGLE, R.string.google_navigation_title, R.string.google_navigation_text,
        diagnose = { ctx ->
            val on = (ctx.read(AppFlagCell(AppFlags.NAVIGATION_SEARCH)) as? CellRead.Known)?.value == "1"
            val missing = if (ctx.device.romId in setOf("hyperos", "coloros", "magicos")) ctx.missing(Google.APP, R.string.google_app_missing) else null
            when {
                missing != null -> missing
                !on -> Health(HealthState.WARNING, detailRes = R.string.google_navigation_assistant, blocks = true).takeIf { isAnotherAssistant(ctx) }
                ctx.device.romId in setOf("hyperos", "coloros") -> when {
                    // Circle to Search belongs to the Google app, and whoever is the assistant is asked for it.
                    (ctx.read(secure("voice_interaction_service")) as? CellRead.Known)?.value != Google.VOICE ->
                        Health(HealthState.WARNING, detailRes = R.string.google_navigation_assistant)
                    else -> null
                }
                ctx.device.romId != "magicos" -> null
                // YOYO answers the press as long as it is on.
                ctx.hasService(YOYO_SERVICE) -> Health(HealthState.WARNING, detailRes = R.string.google_navigation_yoyo)
                // Only gesture navigation has a bar that can be hidden.
                (ctx.read(secure("display_indicator")) as? CellRead.Known)?.value == "0" &&
                    HonorNavigation.homeButton((ctx.read(secure("navigation_mode")) as? CellRead.Known)?.value) == null ->
                    Health(HealthState.WARNING, detailRes = R.string.google_navigation_hidden)
                else -> null
            }
        },
        strategies = listOf(
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM,
                support = { if (it.device.romId == "magicos" && it.hasService(Google.VOICE)) triedOnMagicOs11(it) else SupportLevel.UNSUPPORTED },
            ) { listOf(Change(HookFlagCell(HookFlags.NAVIGATION_SEARCH), "1")) },
            Way("watch", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM, support = ::triedYoyoSupport) {
                listOf(Change(AppFlagCell(AppFlags.NAVIGATION_SEARCH), "1"))
            },
            /*
             * HyperOS lets its home screen answer the press. It could open Circle to Search itself, but only with a
             * system service that mainland versions lack, so its own answer is switched off and Dejima gives one.
             */
            Way(
                "touch", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM, warningRes = R.string.google_navigation_touch,
                support = {
                    when {
                        it.device.romId !in setOf("hyperos", "coloros") || !it.hasService(Google.VOICE) -> SupportLevel.UNSUPPORTED
                        it.seenOnHyperOs4() || it.seenOnColorOs16() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
            ) { ctx ->
                // What the bar does by itself when it is held. ColorOS reads the text on the screen, if that is on.
                // HyperOS must get the word its own page uses: that page puts Xiao Ai back in place of any other.
                val own = if (ctx.device.romId == "coloros") Change(secure("oplus_home_handle_wake_up_ocr_enable"), "0") else Change(secure("NavLongPress"), "None")
                val home = if (ctx.device.romId == "coloros" && isHomeButtonConcerned(ctx)) listOf(Change(secure(HOME_BUTTON_KEY), "0")) else emptyList()
                val others = if (ctx.device.romId == "coloros") OPLUS_HOLD_KEYS.filter { isEverSet(ctx, secure(it)) }.map { Change(secure(it), "0") } else emptyList()
                val touch = listOf(own, Change(AppFlagCell(AppFlags.NAVIGATION_SEARCH), "1"))
                (keepAwake(ctx) + home + others + touch + comesBack(ctx)).distinct()
            },
        ),
    ),
    Definition(
        "google_handover", GOOGLE, R.string.google_handover_title, R.string.google_handover_text,
        options = listOf(HANDOVER_TARGET), warningRes = R.string.google_handover_warning,
        diagnose = { ctx ->
            val target = ctx.choice("google_handover", HANDOVER_TARGET)
            when {
                ctx.device.romId == "generic" -> Health(HealthState.UNSUPPORTED)
                // Already switched off, for example by the way that turns off YOYO.
                ctx.brandAssistants.isEmpty() -> Health(HealthState.NOT_NEEDED, detailRes = R.string.google_handover_off)
                else -> missingTarget(ctx, target)
            }
        },
        strategies = listOf(
            Way(
                "watch", R.string.way_watch, setOf(Capability.SHELL), Risk.MEDIUM,
                support = {
                    when {
                        it.device.romId == "generic" -> SupportLevel.UNSUPPORTED
                        it.brandAssistants.isEmpty() -> SupportLevel.NOT_NEEDED
                        it.seenOnHyperOs4() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
            ) { ctx ->
                val target = ctx.choice("google_handover", HANDOVER_TARGET)
                listOf(Change(WatchAppCell(WatchList.ASSISTANT_TARGET, target), "1")) +
                    ctx.brandAssistants.sorted().map { Change(WatchAppCell(WatchList.ASSISTANT, it), "1") } + showsPanel(ctx, target) + comesBack(ctx)
            },
        ),
    ),
    Definition(
        "google_brand_off", GOOGLE, R.string.google_brand_off_title, R.string.google_brand_off_text,
        warningRes = R.string.google_brand_off_warning,
        diagnose = { ctx ->
            when {
                ctx.installedAssistants.isEmpty() -> Health(HealthState.UNSUPPORTED)
                // Without this the phone would be left with whatever assistant Android picks.
                currentAssistant(ctx) in ctx.brandAssistants -> Health(HealthState.WARNING, detailRes = R.string.google_brand_off_current)
                else -> null
            }
        },
        strategies = listOf(
            Way(
                "shell", R.string.way_shell, setOf(Capability.SHELL), Risk.MEDIUM,
                support = {
                    when {
                        it.installedAssistants.isEmpty() || it.device.romId == "hyperos" -> SupportLevel.UNSUPPORTED
                        it.seenOnMagicOs11() || it.seenOnColorOs16() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
                changes = ::brandOff,
            ),
            // HyperOS refuses this to Shizuku. Freezing is no way around it: the assistant still opens and then hears nothing.
            Way(
                "root", R.string.way_shell, setOf(Capability.ROOT), Risk.MEDIUM,
                support = {
                    when {
                        it.installedAssistants.isEmpty() || it.device.romId != "hyperos" -> SupportLevel.UNSUPPORTED
                        it.seenOnHyperOs4() -> SupportLevel.VERIFIED
                        else -> SupportLevel.POSSIBLE
                    }
                },
                changes = ::brandOff,
            ),
        ),
    ),
    Definition(
        "google_region", GOOGLE, R.string.google_region_title, R.string.google_region_text, partOfCheckup = true,
        warningRes = R.string.google_region_warning,
        diagnose = { ctx ->
            when {
                ctx.hasSystemFeature(Google.CN_MARKER) -> Health(HealthState.WARNING, detailRes = R.string.google_region_present)
                markerReturns(ctx) -> Health(HealthState.WARNING, detailRes = R.string.google_region_returns)
                else -> Health(HealthState.HEALTHY)
            }
        },
        strategies = listOf(
            Way(
                "module", R.string.way_module, setOf(Capability.ROOT, Capability.BOOT_MODULE), Risk.MEDIUM,
                needsReboot = true, support = ::markerSupport,
            ) { listOf(Change(ModuleComponentCell(ModuleLayout.CN_MARKER), "1")) },
            Way(
                "hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM), Risk.MEDIUM,
                needsReboot = true, support = ::markerSupport,
            ) { listOf(Change(HookFlagCell(HookFlags.REMOVE_CN_MARKER), "1")) },
        ),
    ),
    Definition(
        "google_passkey", GOOGLE, R.string.google_passkey_title, R.string.google_passkey_text,
        diagnose = { ctx ->
            when {
                // Said in words, because "not available" sounds as if the phone had no passkeys.
                !ctx.hasService(Google.PASSKEYS) || ctx.device.sdk < 34 -> null
                ctx.device.romId != "hyperos" -> Health(HealthState.UNSUPPORTED, detailRes = R.string.google_passkey_fine)
                ctx.namesPasskeyWindow() -> Health(HealthState.NOT_NEEDED, detailRes = R.string.google_passkey_fine)
                else -> null
            }
        },
        strategies = listOf(
            // Both carry the same risk, so the first one is used where LSPosed is there.
            Way("hook", R.string.way_hook, setOf(Capability.HOOK_SYSTEM, Capability.SHELL), Risk.MEDIUM, support = ::passkeySupport) {
                listOf(Change(HookFlagCell(HookFlags.GOOGLE_PASSKEY), "1"), KEYS_TO_GOOGLE) + passwords(it)
            },
            Way(
                "helper", R.string.way_passkey_helper, setOf(Capability.SHELL), Risk.MEDIUM,
                warningRes = R.string.google_passkey_helper_warning, support = ::passkeySupport,
            ) { listOf(Change(PasskeyHelperCell, "1"), KEYS_TO_GOOGLE) + passwords(it) },
        ),
    ),
    Definition(
        "google_tts", GOOGLE, R.string.google_tts_title, R.string.google_tts_text,
        // Not the Google app, which many take it for because that one speaks too.
        diagnose = { it.missing(Google.TTS, R.string.google_tts_missing) },
        strategies = settingWays(
            support = {
                when {
                    !it.isInstalled(Google.TTS) -> SupportLevel.UNSUPPORTED
                    it.seenOnHyperOs4() -> SupportLevel.VERIFIED
                    else -> SupportLevel.STANDARD
                }
            },
        ) { listOf(Change(secure("tts_default_synth"), Google.TTS)) },
    ),
    Definition(
        "google_core", GOOGLE, R.string.google_core_title, R.string.google_core_text, partOfCheckup = true,
        diagnose = { ctx ->
            val missing = CORE.filterNot(ctx::isInstalled)
            if (missing.isEmpty()) null
            else Health(HealthState.CRITICAL, missing.joinToString("\n"), R.string.google_core_missing)
        },
        strategies = listOf(
            Way("shell", R.string.way_shell, setOf(Capability.SHELL)) { ctx ->
                CORE.filter(ctx::isInstalled).map { Change(PackageStateCell(it), "enabled") }
            },
        ),
    ),
    Definition(
        "google_config", GOOGLE, R.string.google_config_title, R.string.google_config_text,
        diagnose = { ctx ->
            val config = ctx.missingGoogleConfig
            val permissions = PRIVILEGES.filterNot { ctx.holdsPermission(Google.GMS, it) }
            when {
                !ctx.isInstalled(Google.GMS) -> Health(HealthState.UNSUPPORTED)
                config == null && permissions.isEmpty() -> Health(HealthState.UNKNOWN)
                config.orEmpty().isEmpty() && permissions.isEmpty() -> Health(HealthState.HEALTHY)
                else -> Health(
                    HealthState.WARNING, (config.orEmpty() + permissions).joinToString("\n"),
                    if (permissions.isEmpty()) R.string.google_config_missing else R.string.google_config_privileges,
                )
            }
        },
        strategies = listOf(
            Way(
                "module", R.string.way_module, setOf(Capability.ROOT, Capability.BOOT_MODULE), Risk.MEDIUM, needsReboot = true,
                support = { if (it.missingGoogleConfig.isNullOrEmpty()) SupportLevel.NOT_NEEDED else SupportLevel.POSSIBLE },
            ) { listOf(Change(ModuleComponentCell(ModuleLayout.GOOGLE_CONFIG), "1")) },
        ),
    ),
)

/** New passkeys are offered to this service first. Mainland HyperOS names only its own two, and its settings offer no other. */
private val KEYS_TO_GOOGLE = Change(secure("credential_service_primary"), Google.PASSKEYS)

/** Only takes the place of Xiaomi's own service. Another password manager, or none at all, is what the user chose. */
private suspend fun passwords(ctx: FeatureContext): List<Change> {
    val cell = secure("autofill_service")
    if (!ctx.hasService(Google.AUTOFILL)) return emptyList()
    val now = ctx.read(cell) as? CellRead.Known ?: return listOf(Change(cell, Google.AUTOFILL))
    // It stays on the list with the value it has. Without it, what was applied here would count as no longer asked for.
    val foreign = now.value?.substringBefore('/') !in setOf("com.miui.passwords", "com.miui.contentcatcher")
    return listOf(Change(cell, if (foreign) now.value else Google.AUTOFILL))
}

/** The other brands show a window of their own as well, but only the one of HyperOS is known to fail. */
private fun passkeySupport(ctx: FeatureContext) = when {
    // A phone maker can name the window since Android 15.
    ctx.device.romId != "hyperos" || ctx.device.sdk < 35 || !ctx.hasService(Google.PASSKEYS) -> SupportLevel.UNSUPPORTED
    ctx.namesPasskeyWindow() -> SupportLevel.NOT_NEEDED
    ctx.seenOnHyperOs4() -> SupportLevel.VERIFIED
    else -> SupportLevel.POSSIBLE
}

/** International HyperOS names the window of Google. Asked of the system itself, so a repaired version counts as well. */
private fun FeatureContext.namesPasskeyWindow() = device.region == RomRegion.GLOBAL || !passkeyWindow.isNullOrBlank()

private fun brandOff(ctx: FeatureContext) = ctx.installedAssistants.sorted().map { Change(PackageStateCell(it), "disabled") }

/** Still works where it is installed, but the Play Store no longer has a page for it. */
private const val COPILOT = "com.microsoft.copilot"

private val GOOGLE_ASSISTANT = OptionChoice(Google.APP, "Google / Gemini")
private val OTHER_ASSISTANTS = listOf(
    OptionChoice("com.openai.chatgpt", "ChatGPT"), OptionChoice("com.anthropic.claude", "Claude"),
    OptionChoice("ai.x.grok", "Grok"), OptionChoice(COPILOT, "Copilot"), OptionChoice("ai.perplexity.app.android", "Perplexity"),
)
private val HANDOVER_TARGET = OptionSpec("target", R.string.option_target, listOf(GOOGLE_ASSISTANT) + OTHER_ASSISTANTS)
private val POWER_TARGET = OptionSpec(
    "target", R.string.option_target,
    listOf(GOOGLE_ASSISTANT, OptionChoice(WatchList.CIRCLE_TO_SEARCH, labelRes = R.string.option_circle)) + OTHER_ASSISTANTS,
)

/** Where Dejima itself can answer the power key. */
private val QUIET_POWER_KEY = setOf("hyperos", "coloros", "magicos")

/** The system can only be told to open the assistant. Anything else is up to Dejima. */
private fun opensByDejima(ctx: FeatureContext) = ctx.device.romId in QUIET_POWER_KEY && ctx.choice("google_power_key", POWER_TARGET) != Google.APP

private suspend fun powerKey(ctx: FeatureContext): List<Change> {
    val target = ctx.choice("google_power_key", POWER_TARGET)
    // The one that was there before Dejima could open anything else needs no entry.
    val what = if (target == Google.APP) emptyList() else listOf(Change(WatchAppCell(WatchList.POWER_TARGET, target), "1"))
    return what + Change(AppFlagCell(AppFlags.POWER_KEY), "1") + showsPanel(ctx, target)
}

private suspend fun currentAssistant(ctx: FeatureContext) =
    (ctx.read(secure("voice_interaction_service")) as? CellRead.Known)?.value?.substringBefore('/')

/** Nobody at all is no reason to refuse: some phones forget the assistant with a restart and get it back from Dejima. */
private suspend fun isAnotherAssistant(ctx: FeatureContext) =
    // Elsewhere there is no way to do it, and that has to stay what the user is told.
    ctx.device.romId in setOf("hyperos", "coloros", "magicos") && currentAssistant(ctx).let { !it.isNullOrEmpty() && it != Google.APP }

/** With the brand's own assistant as the default the key opens that one or nothing. Not known for HyperOS. */
private suspend fun brandAnswers(ctx: FeatureContext): Health? =
    Health(HealthState.WARNING, detailRes = R.string.google_brand_off_current)
        .takeIf { ctx.device.romId in setOf("coloros", "originos", "magicos") && currentAssistant(ctx) in ctx.brandAssistants }

private fun missingTarget(ctx: FeatureContext, target: String) =
    if (ctx.isInstalled(target)) null
    else Health(HealthState.WARNING, target, R.string.google_handover_missing, getApp = target.takeIf { it != COPILOT }, blocks = true)

/** Only given to apps the system trusts. Without the first one a sleeping phone is not woken for a notification. */
private val PRIVILEGES = listOf(
    "android.permission.CHANGE_DEVICE_IDLE_TEMP_WHITELIST", "android.permission.START_ACTIVITIES_FROM_BACKGROUND",
    "android.permission.UPDATE_APP_OPS_STATS",
)

private val CORE = listOf(Google.GMS, Google.GSF, Google.PLAY)

private fun markerSupport(ctx: FeatureContext) =
    // Once removed the marker is gone, which must not hide the switch that removed it.
    if (ctx.hasSystemFeature(Google.CN_MARKER) || markerReturns(ctx)) triedOnAll(ctx) else SupportLevel.NOT_NEEDED

/** Undone, but the list of features was made when the phone started. */
private fun markerReturns(ctx: FeatureContext) = ctx.undoneSinceStart("google_region")

/**
 * HONOR's assistant watches the setting and puts itself back within milliseconds, whatever the user chose. Seen on
 * MagicOS 11. There is no switch for it, so either a hook drops that write or it has to be disabled.
 */
private const val YOYO = HonorNavigation.YOYO
private const val YOYO_SERVICE = "$YOYO/com.hihonor.magicvoice.voiceui.service.MagicVoiceInteractionService"

private fun FeatureContext.hasYoyo() = device.romId == "magicos" && isInstalled(YOYO)

private fun yoyoSupport(ctx: FeatureContext) =
    if (ctx.hasYoyo() && ctx.hasService(Google.VOICE)) triedOnMagicOs11(ctx) else SupportLevel.UNSUPPORTED

private fun triedYoyoSupport(ctx: FeatureContext) =
    yoyoSupport(ctx).let { if (it.canApply && ctx.seenOnMagicOs11()) SupportLevel.VERIFIED else it }

private fun assistantSupport(ctx: FeatureContext) =
    if (ctx.hasService(Google.VOICE) && !ctx.hasYoyo()) SupportLevel.STANDARD else SupportLevel.UNSUPPORTED

private fun powerSettingSupport(ctx: FeatureContext) = when (ctx.device.romId) {
    "generic" -> SupportLevel.STANDARD
    "magicos" -> if (ctx.seenOnMagicOs11()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE
    "hyperos" -> if (ctx.seenOnHyperOs4()) SupportLevel.VERIFIED else SupportLevel.POSSIBLE
    // These start their own assistant without looking at the setting.
    else -> SupportLevel.UNSUPPORTED
}

/**
 * The role alone is not enough: Android copies it into the settings only when the holder changes, so a phone can
 * have Google as role holder and still start the brand's assistant. All values are therefore written.
 */
private suspend fun assistant(ctx: FeatureContext): List<Change> = buildList {
    // Without a valid recogniser Android picks a new assistant on every start, and takes the one that came with the phone.
    googleRecognizer(ctx)?.let { add(Change(secure(RECOGNIZER_KEY), it)) }
    add(Change(RoleCell("android.app.role.ASSISTANT"), Google.APP))
    add(Change(secure("assistant"), Google.VOICE))
    add(Change(secure("voice_interaction_service"), Google.VOICE))
    // Since Android 17 the two settings below only mirror this permission and are written anew with every start.
    // Without it Circle to Search opens and says that it cannot be used.
    val screen = AppOpCell(Google.APP, "READ_SCREEN_CONTEXT", wholeUid = true)
    if (ctx.device.sdk >= 37 && ctx.read(screen) is CellRead.Known) add(Change(screen, "allow"))
    // Missing means "on"; only an explicit 0 is in the way. A 1 stays on the list, or applying again would undo it.
    else listOf("assist_structure_enabled", "assist_screenshot_enabled").forEach { key ->
        if ((ctx.read(secure(key)) as? CellRead.Known)?.value != null) add(Change(secure(key), "1"))
    }
    addAll(keepAwake(ctx))
}

private const val HOME_BUTTON_KEY = "assist_long_press_home_enabled"

/**
 * With three buttons, Android itself opens the assistant when the home button is held. The user may change to them at
 * any time, so this is switched off with every kind of navigation. Versions before 0.3.3 did so with three buttons
 * only: who applied it with gestures then is not asked to do it again until there is a home button.
 */
private suspend fun isHomeButtonConcerned(ctx: FeatureContext): Boolean {
    suspend fun value(cell: Cell) = (ctx.read(cell) as? CellRead.Known)?.value
    return value(AppFlagCell(AppFlags.NAVIGATION_SEARCH)) != "1" || value(secure(HOME_BUTTON_KEY)) == "0" || value(secure("navigation_mode")) == "0"
}

/**
 * What else calls Breeno when the bar or the home button is held. Which of them counts differs between the phones. One
 * that was never set is off, so nobody who has applied this before is asked to do it again for that.
 */
private val OPLUS_HOLD_KEYS = listOf("oplus_gesture_handle_cui_enable", "oplus_home_button_cui_enable", "oplus_home_button_wake_up_ocr_enable")

private suspend fun isEverSet(ctx: FeatureContext, cell: Cell) = (ctx.read(cell) as? CellRead.Known)?.value != null

private const val RECOGNIZER_KEY = "voice_recognition_service"

private fun googleRecognizer(ctx: FeatureContext) = Google.RECOGNIZERS.firstOrNull(ctx::hasService)

/** Whether the phone goes back to its own assistant with the next restart. */
private suspend fun lostOnRestart(ctx: FeatureContext): Health? {
    if (ctx.brandAssistants.isEmpty() || !ctx.hasService(Google.VOICE) || googleRecognizer(ctx) != null) return null
    val current = (ctx.read(secure(RECOGNIZER_KEY)) as? CellRead.Known ?: return null).value
    if (!current.isNullOrEmpty() && ctx.hasService(current)) return null
    return Health(HealthState.WARNING, Google.TTS, R.string.google_assistant_restart, getApp = Google.TTS)
}

/** Even the current assistant gets frozen, and then it answers nobody. */
private fun keepAwake(ctx: FeatureContext) = keepUnfrozen(ctx, listOf(Google.APP))
