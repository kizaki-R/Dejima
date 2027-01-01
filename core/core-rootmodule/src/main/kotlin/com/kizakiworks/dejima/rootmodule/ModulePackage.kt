// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rootmodule

import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Paths and names the app and the module scripts agree on. */
object ModuleLayout {
    const val ID = "dejima"
    const val MODULE_DIR = "/data/adb/modules/$ID"
    const val PENDING_DIR = "/data/adb/modules_update/$ID"
    const val DATA_DIR = "/data/adb/dejima"

    /** Raise together with any change to the scripts. */
    const val VERSION_CODE = 5

    const val CN_MARKER = "cn_marker"
    const val START_SHIZUKU = "start_shizuku"
    const val GOOGLE_CONFIG = "google_config"
    const val SIX_GHZ = "six_ghz"
    val COMPONENTS = setOf(CN_MARKER, START_SHIZUKU, GOOGLE_CONFIG, SIX_GHZ)

    /** Where the start script looks for the prepared files of a component. */
    fun overlayDir(component: String) = when (component) {
        CN_MARKER -> "$DATA_DIR/overlay"
        GOOGLE_CONFIG -> "$DATA_DIR/overlay_google"
        SIX_GHZ -> "$DATA_DIR/overlay_wifi"
        else -> error("no files for $component")
    }

    fun flagPath(component: String): String {
        require(component in COMPONENTS) { "unknown component" }
        return "$DATA_DIR/on/$component"
    }
}

object ModulePackage {
    private val FILES = listOf("module.prop", "post-fs-data.sh", "service.sh", "wifi-band.sh", "emulated-soft-reboot.sh", "uninstall.sh", "skip_mount")

    /** Installable with Magisk, KernelSU and APatch. */
    fun write(output: OutputStream, versionName: String) {
        require(versionName.matches(Regex("[0-9A-Za-z.+-]+"))) { "invalid version" }
        ZipOutputStream(output).use { zip ->
            FILES.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(read(name, versionName).toByteArray())
                zip.closeEntry()
            }
        }
    }

    internal fun read(name: String, versionName: String): String {
        val stream = checkNotNull(javaClass.getResourceAsStream("/dejima-module/$name")) { "missing $name" }
        return stream.bufferedReader().use { it.readText() }
            // A carriage return would break every line of a shell script.
            .replace("\r\n", "\n")
            .replace("@VERSION@", versionName)
            .replace("@VERSION_CODE@", ModuleLayout.VERSION_CODE.toString())
    }
}

/**
 * @param content empty when the copy is made on the phone itself
 * @param contentHash also the file name of the copy, so a new copy never replaces one that is in use
 */
data class OverlayFile(
    val target: String,
    val originalHash: String,
    val content: String,
    val contentHash: String = FeatureOverlay.sha256(content.toByteArray()),
)

/**
 * Creates copies of system permission files in which the marks of a China build are declared unavailable. Android
 * applies `unavailable-feature` after reading every file, so a second declaration elsewhere is covered as well.
 */
object FeatureOverlay {
    val MARKERS = listOf("cn.google.services", "com.google.android.feature.services_updater")

    /** Partitions that may hold such files. Brands use their own ones and move the files between versions. */
    val ROOTS = listOf(
        "system", "system_ext", "product", "vendor", "odm", "my_product", "my_region", "my_stock", "my_heytap",
        "my_carrier", "my_company", "my_engineering", "my_bigball", "my_manifest", "my_preload", "mi_ext", "cust",
        "hn_product", "hw_product", "version", "preas",
    ).map { "/$it" }

    private val PATH = Regex("(/[A-Za-z0-9_][A-Za-z0-9_.+-]*)+\\.xml")

    /** @return null when the file does not declare a marker or is not something we should touch */
    fun create(target: String, original: String): OverlayFile? {
        if (!PATH.matches(target) || ROOTS.none { target.startsWith("$it/") }) return null
        if ("/permissions/" !in target && "/sysconfig/" !in target) return null
        var text = original
        MARKERS.forEach { name ->
            val attributes = "(\\b[^<>]*\\bname\\s*=\\s*([\"'])${Regex.escape(name)}\\2[^<>/]*)"
            text = Regex("<feature$attributes/>").replace(text, "<unavailable-feature$1/>")
            text = Regex("<feature$attributes>\\s*</feature\\s*>").replace(text, "<unavailable-feature$1/>")
        }
        // Declarations in a shape we do not understand are left alone rather than half converted.
        val leftOver = MARKERS.any { Regex("<feature\\b[^<>]*${Regex.escape(it)}").containsMatchIn(withoutComments(text)) }
        if (withoutComments(text) == withoutComments(original) || leftOver) return null
        return OverlayFile(target, sha256(original.toByteArray()), text)
    }

    internal fun withoutComments(xml: String) = xml.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

    /**
     * One line per file: hash of the copy, hash of the original, path.
     *
     * @param previous the manifest so far, of which the lines for [keep] stay unless there is a new copy
     */
    fun manifest(files: List<OverlayFile>, previous: String = "", keep: Set<String> = emptySet()): String {
        val fresh = files.map { "${it.contentHash} ${it.originalHash} ${it.target}" }
        val targets = files.mapTo(mutableSetOf()) { it.target }
        val kept = previous.lines().filter { line -> line.substringAfterLast(' ').let { it in keep && it !in targets } }
        return (kept + fresh).joinToString("") { "$it\n" }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

/**
 * Adds what Google Play services need from the system where a mainland system left it out. Android reads every file in
 * the folder, but a start script cannot add one without replacing the folder, so the lines go into a copy of a file that
 * is already there. Only files on the system partition may grant all of this.
 */
object GoogleConfig {
    const val FOLDER = "/system/etc/sysconfig"
    private const val GMS = "com.google.android.gms"

    /** Exempt from battery optimisation, from data saver and from the limits on background location. */
    val TAGS = listOf("allow-in-power-save", "allow-in-data-usage-save", "allow-unthrottled-location")

    /** @return those of [TAGS] that none of the [files] grants */
    fun missing(files: Collection<String>): List<String> {
        val all = files.map(FeatureOverlay::withoutComments)
        return TAGS.filter { tag -> all.none { grants(it, tag) } }
    }

    private fun grants(xml: String, tag: String) = Regex("<$tag\\s[^>]*package\\s*=\\s*([\"'])${Regex.escape(GMS)}\\1").containsMatchIn(xml)

    /** @return null when the file is not a plain configuration file */
    fun extend(target: String, original: String, tags: List<String>): OverlayFile? {
        val end = original.lastIndexOf("</config>")
        if (!target.startsWith("$FOLDER/") || !target.endsWith(".xml") || end < 0 || tags.isEmpty()) return null
        // The other component replaces such files, and one file can only have one copy on top.
        if (FeatureOverlay.MARKERS.any { it in original }) return null
        val lines = tags.joinToString("") { "    <$it package=\"$GMS\" />\n" }
        val text = original.substring(0, end).trimEnd() + "\n" + lines + original.substring(end)
        return OverlayFile(target, FeatureOverlay.sha256(original.toByteArray()), text)
    }
}
