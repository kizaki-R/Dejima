// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.prefs

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Names shared by the app and the code injected into system processes. */
object HookContract {
    /** Open to every app, and lives in the process that draws the assistant. Asking for it wakes that one if it is frozen. */
    const val GOOGLE_PROVIDER = "com.google.android.googlequicksearchbox.GsaPublicContentProvider"

    const val APPLICATION_ID = "com.kizakiworks.dejima"
    const val PREFS_GROUP = "dejima_hooks"
    const val KEY_CONFIG = "config"
    const val LOG_TAG = "Dejima"

    /** Root shell kill switch: `setprop persist.dejima.off 1`, then restart, keeps every hook from loading. */
    const val KILL_SWITCH_PROP = "persist.dejima.off"
}

object HookFlags {
    const val PUSH_WAKE = "push_wake"
    const val PUSH_UNFREEZE = "push_unfreeze"
    const val REMOVE_CN_MARKER = "remove_cn_marker"
    const val HIDE_DEVELOPER = "hide_developer"
    const val POWER_KEY_ASSISTANT = "power_key_assistant"
    const val KEEP_ASSISTANT = "keep_assistant"
    const val NAVIGATION_SEARCH = "navigation_search"
    const val GOOGLE_PASSKEY = "google_passkey"

    val ALL = setOf(PUSH_WAKE, PUSH_UNFREEZE, REMOVE_CN_MARKER, HIDE_DEVELOPER, POWER_KEY_ASSISTANT, KEEP_ASSISTANT, NAVIGATION_SEARCH, GOOGLE_PASSKEY)
}

/** The full configuration, published as one JSON value so a hook never sees a half written state. */
@Serializable
data class HookConfig(
    val revision: Int = 0,
    val flags: Set<String> = emptySet(),
    val pushApps: Set<String> = emptySet(),
    val stealthApps: Set<String> = emptySet(),
    /** Hiding accessibility is separate because banks use it to spot malware. */
    val stealthAccessibilityApps: Set<String> = emptySet(),
) {
    fun isOn(flag: String): Boolean = flag in flags

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun encode(config: HookConfig): String = json.encodeToString(serializer(), config)

        /** Anything unreadable means every hook stays off. */
        fun decodeOrOff(text: String?): HookConfig =
            if (text.isNullOrBlank()) HookConfig() else runCatching { json.decodeFromString(serializer(), text) }.getOrDefault(HookConfig())
    }
}

/**
 * How the app talks to the hook in system_server: an extra method on the settings provider that only exists while
 * the hook is loaded. No exported component and no file is needed.
 */
object HookChannel {
    const val AUTHORITY = "settings"
    const val METHOD_STATUS = "DEJIMA_status"
    const val METHOD_CONFIG = "DEJIMA_config"

    /** For the hooks in other system processes: the configuration in use, without changing it. */
    const val METHOD_READ = "DEJIMA_read"
    const val KEY_CONFIG = "config"
    const val KEY_STATUS = "status"
}

@Serializable
enum class HookState {
    /** Nothing was asked for. */
    OFF,
    ACTIVE,

    /** Will work after a restart. */
    NEEDS_REBOOT,

    /** The parts this hook needs do not exist on this system. */
    NOT_FOUND,
    FAILED,
}

@Serializable
data class HookStatus(
    val moduleVersion: Int = 0,
    val configRevision: Int = 0,
    /** Hooks stay off because the system failed to finish starting several times in a row. */
    val safeMode: Boolean = false,
    val hooks: Map<String, HookState> = emptyMap(),
    /** How often each hook really changed something since boot. Loaded is not the same as working. */
    val hits: Map<String, Long> = emptyMap(),
    val notes: List<String> = emptyList(),
) {
    /**
     * After an update the system runs the old module until the next restart, and that one has never heard of a new
     * switch. The one for the navigation bar lives in another process and is not reported here.
     */
    fun isTooOldFor(flag: String) = flag != HookFlags.NAVIGATION_SEARCH && flag !in hooks

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun encode(status: HookStatus): String = json.encodeToString(serializer(), status)
        fun decode(text: String?): HookStatus? =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}
