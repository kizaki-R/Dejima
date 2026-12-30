// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import com.kizakiworks.dejima.api.DeviceInfo
import com.kizakiworks.dejima.rom.DetectedRom
import com.kizakiworks.dejima.rom.RomProfiles
import com.kizakiworks.dejima.rom.SettingsScreen
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepository @Inject constructor(@param:ApplicationContext private val context: Context) {
    val hasCnMarker: Boolean get() = context.packageManager.hasSystemFeature(CN_MARKER)

    private val rules by lazy {
        RomProfiles.parse(context.assets.open("rom_profiles.json").bufferedReader().use { it.readText() })
    }
    private val rom: DetectedRom by lazy { RomProfiles.detect(rules, hasCnMarker, ::prop) }

    /** Of every brand, so a system that was not recognised is not left without protection. */
    val protectedPackages: Set<String> by lazy { rules.profiles.flatMapTo(mutableSetOf()) { it.protectedPackages } }

    /** The brand's own pages for limits that Android does not know about. */
    val settingsScreens: List<SettingsScreen> by lazy { rom.profile.settingsScreens }

    val assistantPackages: List<String> by lazy { rom.profile.assistantPackages.map { it.name } }

    /** Goes up with every start of the phone. */
    val bootCount: Int get() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    val info: DeviceInfo by lazy {
        DeviceInfo(
            manufacturer = Build.MANUFACTURER, brand = Build.BRAND, model = Build.MODEL, sdk = Build.VERSION.SDK_INT,
            fingerprint = Build.FINGERPRINT, romId = rom.profile.id, romName = rom.profile.displayName,
            romVersion = rom.version, region = rom.region,
            shortEdgePx = shortEdge(), marketName = MARKET_NAMES.firstNotNullOfOrNull(::prop)?.trim(),
        )
    }

    private fun shortEdge(): Int {
        val mode = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.mode ?: return 0
        return minOf(mode.physicalWidth, mode.physicalHeight)
    }

    @SuppressLint("PrivateApi")
    fun prop(name: String): String? = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as? String
    }.getOrNull()?.takeIf { it.isNotBlank() }

    companion object {
        /** Declared by mainland builds; Google apps switch off several services when they see it. */
        const val CN_MARKER = "cn.google.services"

        /** Android has no common place for it. Never the device name, which people change to their own. */
        val MARKET_NAMES = listOf(
            "ro.product.marketname", "ro.product.odm.marketname", "ro.config.marketing_name", "ro.vendor.oplus.market.name", "ro.vendor.oplus.market.enname",
            "ro.oppo.market.name", "ro.vivo.market.name",
        )
    }
}
