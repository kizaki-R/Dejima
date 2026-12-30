// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rom

import com.kizakiworks.dejima.api.RomRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RomProfilesTest {
    private val set by lazy { RomProfiles.parse(File("../../rom-rules/rom_profiles.json").readText()) }

    private fun detect(marker: Boolean = false, vararg props: Pair<String, String>) =
        RomProfiles.detect(set, marker) { props.toMap()[it] }

    @Test fun bundledRulesAreValid() {
        assertTrue(set.profiles.map { it.id }.containsAll(listOf("hyperos", "coloros", "originos", "magicos", "generic")))
    }

    @Test fun magicOsFromRealDeviceValues() {
        val rom = detect(true, "ro.build.version.magic" to "MagicOS_11.0.0", "ro.product.locale.region" to "CN")
        assertEquals("magicos", rom.profile.id)
        assertEquals("MagicOS_11.0.0", rom.version)
        assertEquals(RomRegion.CHINA, rom.region)
    }

    @Test fun regionComesFromTheSystemNotTheHardware() {
        val global = detect(false, "ro.mi.os.version.name" to "OS3.0", "ro.miui.build.region" to "global", "ro.boot.hwc" to "CN")
        assertEquals("hyperos" to RomRegion.GLOBAL, global.profile.id to global.region)
        val china = detect(false, "ro.build.version.oplusrom" to "V16.1.0", "ro.vendor.oplus.regionmark" to "CN")
        assertEquals("coloros" to RomRegion.CHINA, china.profile.id to china.region)
        val export = detect(false, "ro.build.version.oplusrom" to "V16.1.0", "ro.vendor.oplus.regionmark" to "EUEX")
        assertEquals(RomRegion.GLOBAL, export.region)
        val vivo = detect(false, "ro.vivo.os.build.display.id" to "OriginOS 6", "ro.vivo.product.overseas" to "no")
        assertEquals("originos" to RomRegion.CHINA, vivo.profile.id to vivo.region)
    }

    @Test fun preinstalledListLocksWhatThePhoneNeeds() {
        val apps = PreinstalledApps.parse(File("../../rom-rules/preinstalled_apps.json").readText())
        assertTrue(apps.optional.size > 1000)
        // Listed as harmless elsewhere, but removing it stops mainland Xiaomi phones from starting.
        assertTrue("com.miui.packageinstaller" in set.profiles.single { it.id == "hyperos" }.protectedPackages)
        assertTrue((apps.optional + apps.careful).none { "auto_generated_rro" in it || "overlay" in it })
        assertTrue("com.android.systemui" !in apps.optional + apps.careful)
        val listed = apps.optional + apps.careful
        listOf(
            "com.goodix.fingerprint", "com.qualcomm.qti.ims", "com.sec.android.app.SecSetupWizard", "com.vivo.setupwizard",
            "com.android.captiveportallogin", "miui.systemui.plugin", "com.xiaomi.mbnloader", "com.tencent.soter.soterserver",
            "com.qualcomm.qti.uim", "com.qualcomm.qti.remoteSimlockAuth", "com.qualcomm.location",
        ).forEach { assertTrue(it, it !in listed) }
        assertTrue("com.miui.analytics" in listed)
        // Push services of every brand are protected, on every phone.
        val protected = set.profiles.flatMap { it.protectedPackages }
        assertTrue(protected.containsAll(listOf("com.xiaomi.xmsf", "com.heytap.mcs", "com.vivo.pushservice", "com.sec.spp.push")))
    }

    @Test fun unknownBrandFallsBackToGeneric() {
        val rom = detect()
        assertEquals("generic", rom.profile.id)
        assertEquals(RomRegion.UNKNOWN, rom.region)
    }

    @Test fun rejectsWrongSchemaAndBadPackages() {
        assertThrows(IllegalArgumentException::class.java) { RomProfiles.parse("""{"schemaVersion":9,"profiles":[]}""") }
        assertThrows(IllegalArgumentException::class.java) {
            RomProfiles.parse("""{"schemaVersion":1,"profiles":[{"id":"x","displayName":"x","protectedPackages":["a;b"]}]}""")
        }
    }
}
