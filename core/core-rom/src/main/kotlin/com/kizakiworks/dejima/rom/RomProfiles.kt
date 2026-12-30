// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rom

import com.kizakiworks.dejima.api.Identifiers
import com.kizakiworks.dejima.api.RomRegion
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Per-ROM facts. Data only: there is deliberately no field that could carry a command, because these files may be
 * updated separately from the app and must never become a way to run something with elevated rights.
 */
@Serializable
data class RomProfileSet(val schemaVersion: Int, val profiles: List<RomProfile>)

@Serializable
data class RomProfile(
    val id: String,
    val displayName: String,
    /** Any match is enough. */
    val match: List<PropMatcher> = emptyList(),
    val versionProps: List<String> = emptyList(),
    val regionRules: List<RegionRule> = emptyList(),
    val assistantPackages: List<Sourced> = emptyList(),
    val warningPackages: List<Sourced> = emptyList(),
    val settingsScreens: List<SettingsScreen> = emptyList(),
    val protectedPackages: List<String> = emptyList(),
)

@Serializable
data class PropMatcher(val prop: String, val regex: String = ".+")

@Serializable
data class RegionRule(val prop: String, val regex: String, val region: RomRegion)

/** A package name together with where it came from. [verifiedOn] stays null until seen on a real device. */
@Serializable
data class Sourced(val name: String, val source: String, val verifiedOn: String? = null)

@Serializable
data class SettingsScreen(val kind: String, val packageName: String, val className: String, val source: String)

data class DetectedRom(val profile: RomProfile, val version: String?, val region: RomRegion)

object RomProfiles {
    const val SCHEMA_VERSION = 1
    const val GENERIC_ID = "generic"
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): RomProfileSet {
        val set = json.decodeFromString<RomProfileSet>(text)
        require(set.schemaVersion == SCHEMA_VERSION) { "unsupported schema ${set.schemaVersion}" }
        require(set.profiles.map { it.id }.toSet().size == set.profiles.size) { "duplicate profile id" }
        set.profiles.forEach { p ->
            p.match.forEach { Regex(it.regex) }
            p.regionRules.forEach { Regex(it.regex) }
            val packages = p.assistantPackages.map { it.name } + p.warningPackages.map { it.name } +
                p.protectedPackages + p.settingsScreens.map { it.packageName }
            packages.forEach { require(Identifiers.isPackage(it)) { "invalid package in ${p.id}" } }
        }
        return set
    }

    /**
     * @param cnMarkerPresent whether the system declares cn.google.services; a present marker always means a
     * China build, while its absence proves nothing because it may have been removed
     */
    fun detect(set: RomProfileSet, cnMarkerPresent: Boolean, prop: (String) -> String?): DetectedRom {
        fun value(name: String) = prop(name)?.trim()?.takeIf { it.isNotEmpty() }
        val profile = set.profiles.firstOrNull { p ->
            p.id != GENERIC_ID && p.match.any { m -> value(m.prop)?.let { Regex(m.regex).containsMatchIn(it) } == true }
        } ?: set.profiles.firstOrNull { it.id == GENERIC_ID } ?: RomProfile(GENERIC_ID, "Android")
        val declared = profile.regionRules.firstOrNull { r ->
            value(r.prop)?.let { Regex(r.regex).containsMatchIn(it) } == true
        }?.region
        val region = if (cnMarkerPresent) RomRegion.CHINA else declared ?: RomRegion.UNKNOWN
        return DetectedRom(profile, profile.versionProps.firstNotNullOfOrNull(::value), region)
    }
}
