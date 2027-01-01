// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rootmodule

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulePackageTest {
    private val path = "/my_region/etc/permissions/com.oplus.features.cn_google_features.xml"

    @Test fun zipHasUnixScriptsAndFilledProps() {
        val bytes = ByteArrayOutputStream().also { ModulePackage.write(it, "1.0.0") }.toByteArray()
        val files = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
        }
        assertEquals(setOf("module.prop", "post-fs-data.sh", "service.sh", "wifi-band.sh", "emulated-soft-reboot.sh", "uninstall.sh", "skip_mount"), files.keys)
        assertTrue(files.values.none { '\r' in it || "@VERSION" in it })
        assertTrue("id=dejima\n" in files.getValue("module.prop"))
        assertTrue(files.filterKeys { it.endsWith(".sh") }.values.all { it.startsWith("#!/system/bin/sh\n") })
    }

    @Test fun convertsOnlyTheMarker() {
        val xml = """<?xml version="1.0"?>
            |<!-- note about cn.google.services -->
            |<permissions>
            |    <feature name="cn.google.services" />
            |    <feature name='com.google.android.feature.services_updater'></feature>
            |    <feature name="android.hardware.nfc" />
            |</permissions>""".trimMargin()
        val result = FeatureOverlay.create(path, xml)!!
        assertFalse("<feature name=\"cn.google.services\"" in result.content)
        assertTrue("<unavailable-feature name=\"cn.google.services\" />" in result.content)
        assertTrue("<unavailable-feature name='com.google.android.feature.services_updater'/>" in result.content)
        assertTrue("android.hardware.nfc" in result.content)
        assertTrue("note about cn.google.services" in result.content)
        assertEquals(FeatureOverlay.sha256(xml.toByteArray()), result.originalHash)
        assertEquals("${FeatureOverlay.sha256(result.content.toByteArray())} ${result.originalHash} $path\n", FeatureOverlay.manifest(listOf(result)))
    }

    /** vivo writes a space after the equals sign and keeps the file in sysconfig. */
    @Test fun acceptsUnusualSpacing() {
        val result = FeatureOverlay.create(
            "/product/etc/sysconfig/cn_feature.xml", "<config><feature name= \"cn.google.services\" /></config>",
        )
        assertEquals("<config><unavailable-feature name= \"cn.google.services\" /></config>", result!!.content)
    }

    /** A system update may replace only one of the files; the copy that is in use must not get lost. */
    @Test fun manifestKeepsCopiesInUse() {
        val file = OverlayFile("/product/b.xml", "new", "text")
        val old = "c1 o1 /product/a.xml\nc2 o2 /product/b.xml\nc3 o3 /product/gone.xml\n"
        assertEquals(
            "c1 o1 /product/a.xml\n${file.contentHash} new /product/b.xml\n",
            FeatureOverlay.manifest(listOf(file), old, setOf("/product/a.xml", "/product/b.xml")),
        )
    }

    @Test fun ignoresCommentedDeclarations() {
        assertNull(FeatureOverlay.create(path, "<permissions><!-- <feature name=\"cn.google.services\"/> --></permissions>"))
    }

    @Test fun refusesUnknownFilesAndPaths() {
        val xml = "<permissions><feature name=\"cn.google.services\"/></permissions>"
        assertNull(FeatureOverlay.create("/data/local/tmp/etc/permissions/x.xml", xml))
        assertNull(FeatureOverlay.create("/system/etc/permissions/a b.xml", xml))
        assertNull(FeatureOverlay.create("/system/etc/permissions/../../x.xml", xml))
        assertNull(FeatureOverlay.create(path, "<permissions/>"))
        assertNull(FeatureOverlay.create(path, "<permissions><feature name=\"cn.google.services\">odd</feature></permissions>"))
    }

    @Test fun missingGoogleEntriesAreFoundAndAdded() {
        val plain = "<?xml version=\"1.0\"?>\n<config>\n    <allow-in-power-save package=\"com.android.shell\" />\n</config>\n"
        val partly = "<config><allow-in-power-save package='com.google.android.gms'/>" +
            "<!-- <allow-in-data-usage-save package=\"com.google.android.gms\" /> --></config>"
        assertEquals(GoogleConfig.TAGS, GoogleConfig.missing(listOf(plain)))
        val missing = GoogleConfig.missing(listOf(plain, partly))
        assertEquals(listOf("allow-in-data-usage-save", "allow-unthrottled-location"), missing)
        val copy = GoogleConfig.extend("/system/etc/sysconfig/a.xml", plain, missing)!!
        assertEquals(emptyList<String>(), GoogleConfig.missing(listOf(copy.content, partly)))
        assertTrue(copy.content.trim().endsWith("</config>") && "com.android.shell" in copy.content)
        assertEquals(FeatureOverlay.sha256(plain.toByteArray()), copy.originalHash)
    }

    @Test fun onlyPlainFilesOfTheSystemPartitionAreExtended() {
        val config = "<config></config>"
        assertNull(GoogleConfig.extend("/product/etc/sysconfig/a.xml", config, GoogleConfig.TAGS))
        assertNull(GoogleConfig.extend("/system/etc/sysconfig/a.xml", "<permissions></permissions>", GoogleConfig.TAGS))
        assertNull(GoogleConfig.extend("/system/etc/sysconfig/a.xml", "<config><feature name=\"cn.google.services\"/></config>", GoogleConfig.TAGS))
        assertNull(GoogleConfig.extend("/system/etc/sysconfig/a.xml", config, emptyList()))
    }
}
