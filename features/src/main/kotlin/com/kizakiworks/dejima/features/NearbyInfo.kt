// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.SixGhz as WifiBand
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class SixGhz {
    CONNECTED, FOUND, REGION, WIFI_OFF, CLOSED, NOT_FOUND, UNKNOWN;

    companion object {
        /**
         * @param built what Android says about the band, false when Dejima knows that the system has it closed
         * @param found whether a scan heard such a network, null if that could not be read
         * @param region the country the Wi-Fi follows. Mainland China has no 6 GHz Wi-Fi.
         */
        fun of(built: Boolean?, found: Boolean?, wifiOn: Boolean, band: String?, region: String?): SixGhz = when {
            band == "6" -> CONNECTED
            found == true -> FOUND
            region == "CN" -> REGION
            !wifiOn -> WIFI_OFF
            built == false -> CLOSED
            built == null || found == null -> UNKNOWN
            else -> NOT_FOUND
        }
    }
}

enum class AirDrop {
    READY, DRIVER_ONLY, NOT_FOUND, UNKNOWN;

    companion object {
        /**
         * @param google whether the part of Google's Quick Share for it is there
         * @param driver whether the Wi-Fi driver has it switched on, null if that could not be read
         */
        fun of(google: Boolean, driver: Boolean?, service: Boolean): AirDrop = when {
            google || driver == true && service -> READY
            driver == null -> UNKNOWN
            driver -> DRIVER_ONLY
            else -> NOT_FOUND
        }
    }
}

enum class CarLink {
    READY, STUB, NO_ACCESS, DISABLED, MISSING;

    companion object {
        /** @param version null if it is not installed. What comes with a system is often only a placeholder. */
        fun of(version: String?, enabled: Boolean, access: Boolean): CarLink = when {
            version == null -> MISSING
            !enabled -> DISABLED
            !access -> NO_ACCESS
            version.endsWith("stub") -> STUB
            else -> READY
        }
    }
}

/** @param band the one in use, such as "5". The Wi-Fi list of many phones does not tell 6 GHz apart. */
data class Nearby(val sixGhz: SixGhz, val band: String?, val airDrop: AirDrop, val car: CarLink, val widevine: Widevine)

/** Read only. All of it depends on the driver, the firmware or system apps, which Dejima does not touch. */
class NearbyInfo @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val environment: EnvironmentRepository,
    private val executor: ModeAwareExecutor,
) {
    suspend fun collect(): Nearby {
        val shell = Capability.SHELL in environment.status.value.capabilities
        val band = wifiBand()
        val region = if (shell && band != "6") REGION.find(executor.exec(Command("cmd", "wifi", "get-country-code")).stdout)?.groupValues?.get(1) else null
        val found = if (shell && band != "6") executor.exec(Command("sh", "-c", COUNT_6GHZ)).stdout.trim().toIntOrNull()?.let { it > 0 } else null
        val google = installed(MOSEY)?.enabled == true
        val driver = if (shell && !google) driver() else null
        val auto = installed(ANDROID_AUTO)
        return Nearby(
            SixGhz.of(builtForSixGhz(), found, Settings.Global.getInt(context.contentResolver, Settings.Global.WIFI_ON, 1) != 0, band, region),
            band,
            AirDrop.of(google, driver, driver == true && executor.exec(Command("service", "check", SERVICE)).stdout.trim().endsWith(": found")),
            CarLink.of(
                auto?.let { context.packageManager.getPackageInfo(ANDROID_AUTO, 0).versionName.orEmpty() },
                auto?.enabled == true,
                context.packageManager.checkPermission(CAR_ACCESS, ANDROID_AUTO) == PackageManager.PERMISSION_GRANTED,
            ),
            Widevine.read(),
        )
    }

    private fun installed(pkg: String) = runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()

    /** Android repeats what the model was built for, also when the driver or its settings have the band closed. */
    private fun builtForSixGhz(): Boolean? = when {
        environment.status.value.sixGhz in CLOSED -> false
        Build.VERSION.SDK_INT < 30 -> null
        else -> runCatching { context.getSystemService(WifiManager::class.java).is6GHzBandSupported }.getOrNull()
    }

    /** Android tells apps the frequency without the name of the network, from Android 12 on. */
    @Suppress("DEPRECATION")
    private fun wifiBand(): String? = runCatching {
        val networks = context.getSystemService(ConnectivityManager::class.java)
        networks.allNetworks.firstNotNullOfOrNull { networks.getNetworkCapabilities(it)?.transportInfo as? WifiInfo }?.let { band(it.frequency) }
    }.getOrNull()

    private suspend fun driver(): Boolean? {
        val answer = executor.exec(Command("cat", DRIVER))
        return when {
            answer.exitCode == 0 -> answer.stdout.trim() == "1"
            "No such file" in answer.stderr -> false
            else -> null
        }
    }

    companion object {
        private const val MOSEY = "com.google.android.mosey"
        private const val ANDROID_AUTO = "com.google.android.projection.gearhead"
        private const val DRIVER = "/proc/sys/net/wonder/wonder_enable"
        private const val SERVICE = "com.domestic.xoscomm.IDomesticXOsComm/default"

        /** Only a system app gets it, and Android Auto cannot talk to a car over USB without. */
        private const val CAR_ACCESS = "android.permission.MANAGE_USB"

        /** Counts on the phone, so that the names of the networks around never reach Dejima. */
        private const val COUNT_6GHZ = "cmd wifi list-scan-results | awk '\$2 + 0 >= 5925 { n++ } END { print n + 0 }'"
        private val CLOSED = setOf(WifiBand.CONFIG, WifiBand.DRIVER)
        private val REGION = Regex("Country Code = ([A-Z]{2})")

        internal fun band(mhz: Int): String? = when (mhz) {
            in 2400..2500 -> "2.4"
            in 4900..5924 -> "5"
            in 5925..7125 -> "6"
            else -> null
        }
    }
}
