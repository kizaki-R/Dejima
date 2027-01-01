// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.media.MediaDrm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/** What Netflix and similar apps can expect from the phone itself. */
enum class Playback {
    HD, SD, SETUP, BROKEN, UNKNOWN;

    companion object {
        /** @param request whether the phone could write a request for its certificate, null if that was not tried */
        fun of(level: String?, systemId: String?, model: String?, request: Boolean?): Playback = when {
            level == "L3" -> SD
            level != "L1" || systemId == null -> UNKNOWN
            systemId != NO_ID -> HD
            model !in PROVES_ITSELF || request == null -> UNKNOWN
            request -> SETUP
            else -> BROKEN
        }

        /** What Widevine gives as long as the phone has no certificate. It may say L1 all the same. */
        internal const val NO_ID = "2147483647"

        /** Phones that get the certificate by proving which device they are, instead of leaving the factory with a key. */
        private val PROVES_ITSELF = setOf("BootCertificateChain", "Sigma")
    }
}

/** Nothing in here tells one phone from another of the same model. */
data class Widevine(val playback: Playback, val level: String? = null, val systemId: String? = null, val model: String? = null, val version: String? = null) {
    companion object {
        private val ID = UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")

        suspend fun read(): Widevine = withContext(Dispatchers.IO) {
            runCatching {
                val (level, systemId, model, version) = open { drm -> listOf("securityLevel", "systemId", "provisioningModel", "version").map { runCatching { drm.getPropertyString(it) }.getOrNull() } }
                // The request is thrown away. Sending it is up to the system.
                val request = if (level == "L1" && systemId == Playback.NO_ID) runCatching { open { it.provisionRequest } }.isSuccess else null
                Widevine(Playback.of(level, systemId, model, request), level, systemId, model, version)
            }.getOrElse { Widevine(Playback.UNKNOWN) }
        }

        private fun <T> open(use: (MediaDrm) -> T): T {
            val drm = MediaDrm(ID)
            return try { use(drm) } finally { drm.close() }
        }
    }
}
