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
    const val VERSION_CODE = 1

    const val CN_MARKER = "cn_marker"
    const val START_SHIZUKU = "start_shizuku"
    val COMPONENTS = setOf(CN_MARKER, START_SHIZUKU)

    fun flagPath(component: String): String {
        require(component in COMPONENTS) { "unknown component" }
        return "$DATA_DIR/on/$component"
    }
}

object ModulePackage {
    private val FILES = listOf("module.prop", "post-fs-data.sh", "service.sh", "uninstall.sh", "skip_mount")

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

data class OverlayFile(val target: String, val originalHash: String, val content: String) {
    /** Also the file name of the copy, so a new copy never replaces one that is in use. */
    val contentHash = FeatureOverlay.sha256(content.toByteArray())
}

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

    private fun withoutComments(xml: String) = xml.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")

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
