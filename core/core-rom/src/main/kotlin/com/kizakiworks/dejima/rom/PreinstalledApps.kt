// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rom

import com.kizakiworks.dejima.api.Identifiers
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Preinstalled apps that others have switched off without breaking the phone. Anything not listed stays locked. */
@Serializable
data class PreinstalledApps(
    val schemaVersion: Int,
    val source: String,
    val optional: Set<String>,
    /** Something useful may stop working, but the phone still starts. */
    val careful: Set<String>,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): PreinstalledApps = json.decodeFromString<PreinstalledApps>(text)
            .let { it.copy(optional = it.optional.filterNotTo(mutableSetOf(), ::isLocked), careful = it.careful.filterNotTo(mutableSetOf(), ::isLocked)) }
            .also { apps ->
            require(apps.schemaVersion == 1) { "unsupported schema" }
            require((apps.optional + apps.careful).all(Identifiers::isPackage)) { "invalid package" }
        }

        private fun isLocked(pkg: String) = isOverlay(pkg) || ESSENTIAL.containsMatchIn(pkg)

        /**
         * Unlocking, SIM cards, calls, finding a caller in an emergency, payment, updates and the first setup. Lists made for one brand or one country call many
         * of these harmless, and a brand nobody has checked names them in the same way.
         */
        private val ESSENTIAL = Regex(
            "fingerprint|biometric|faceunlock|keyguard|soter|ifaa|[._]ims([._]|$)|imsservice|volte|vowifi|[._]wfo|mapcon|" +
                "carrierconfig|telephony|euicc|simapp|simlock|[._]uim|qualcomm\\.location|[._]stk|mbn|cota|setupwizard|fota|[._]ota([._]|$)|captiveportal|" +
                "remoteprovision|rkpd|systemui|permission|packageinstaller|securitykeyboard|secime",
            RegexOption.IGNORE_CASE,
        )

        /** Packages without a program that only adapt system resources, for example to the screen cutout. */
        fun isOverlay(pkg: String) = OVERLAY.containsMatchIn(pkg)
        private val OVERLAY = Regex("auto_generated_rro|overlay|[._]rro([._]|$)", RegexOption.IGNORE_CASE)

        /** Never offered, whatever a list says. */
        val ALWAYS_LOCKED = setOf(
            "android", "com.android.systemui", "com.android.settings", "com.android.providers.settings",
            "com.android.providers.telephony", "com.android.providers.contacts", "com.android.providers.media",
            "com.android.providers.media.module", "com.android.providers.downloads", "com.android.server.telecom",
            "com.android.shell", "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.phone",
            "com.android.inputdevices", "com.android.nfc", "com.android.bluetooth", "com.android.keychain",
            "com.android.certinstaller", "com.android.networkstack", "com.google.android.networkstack",
            "com.android.webview", "com.google.android.webview", "com.google.android.gms", "com.google.android.gsf",
            "com.android.vending", "com.android.documentsui", "com.google.android.documentsui", "com.android.providers.calendar",
        )
    }
}
