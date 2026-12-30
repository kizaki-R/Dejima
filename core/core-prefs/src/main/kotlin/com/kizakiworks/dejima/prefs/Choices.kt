// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.prefs

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which apps and options the user picked, per feature. This is what backup files contain. */
@Serializable
data class Choices(
    val version: Int = 1,
    val selections: Map<String, Set<String>> = emptyMap(),
    val options: Map<String, String> = emptyMap(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
        fun encode(choices: Choices): String = json.encodeToString(serializer(), choices)

        /** Null for anything that is not a readable file of a known version. */
        fun decode(text: String?): Choices? =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }?.takeIf { it.version == 1 }
    }
}
