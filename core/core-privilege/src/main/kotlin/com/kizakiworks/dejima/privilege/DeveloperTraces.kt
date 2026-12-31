// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import java.io.File

/** The settings this part reads and writes, apart so that it can be tested. Keys look like `global/adb_enabled`. */
internal interface TraceSettings {
    fun read(key: String): String?
    fun write(key: String, value: String): Boolean
}

/**
 * Switches the traces of developer use off while an app the user picked is in use, and back on once the screen is off.
 * Waiting for the screen matters: many bank apps sign the user out when these values change while they are running.
 *
 * @param file what was changed, so that a new process can finish what an old one could not
 * @param stopAdb only with root. Many phones restart the adb service when its USB side goes, even while wireless
 * debugging is in use, and that takes Shizuku and this process down with it. Without root the value is only [mask]ed.
 * @param finished when the app has done that already, the time of that file. The user may have changed the values since.
 */
internal class DeveloperTraces(
    private val settings: TraceSettings,
    private val file: File,
    finished: Long,
    private val stopAdb: Boolean,
) {
    private val hidden = LinkedHashMap<String, String>()

    val isHiding: Boolean @Synchronized get() = hidden.isNotEmpty()

    init {
        if (finished != 0L && file.lastModified() == finished) file.delete()
        runCatching { file.readLines() }.getOrDefault(emptyList()).filter { '=' in it }
            .forEach { hidden[it.substringBefore('=')] = it.substringAfter('=') }
    }

    @Synchronized
    fun hide(developer: Boolean, accessibility: Boolean) {
        if (developer) {
            if (stopAdb) {
                unmask()
                hide(ADB, "0")
            } else {
                mask()
            }
            hide(DEVELOPER, "0")
        }
        if (accessibility) {
            hide(ACCESSIBILITY, "")
            hide(ACCESSIBILITY_ON, "0")
        }
    }

    /** Some apps switch their own accessibility service back on as soon as they notice. */
    @Synchronized
    fun hideAgain() {
        if (ACCESSIBILITY in hidden) hide(developer = false, accessibility = true)
    }

    private fun hide(key: String, off: String) {
        val now = settings.read(key)
        if (now.isNullOrEmpty() || now == "null" || now == off) return
        // Saved first: a phone that dies right after the change must still be able to go back.
        hidden[key] = hidden[key]?.takeIf { key == ACCESSIBILITY }?.let { join(it, now) } ?: now
        save()
        settings.write(key, off)
    }

    /** Android takes every number above 0 as on and changes nothing, while an app that looks for 1 no longer finds it. */
    private fun mask() {
        if (settings.read(ADB) != ON) return
        hidden[MASK] = ON
        save()
        settings.write(ADB, MASKED)
    }

    /** Anything else means that the user has changed USB debugging in the meantime. */
    private fun unmask() = settings.read(ADB) != MASKED || settings.write(ADB, ON)

    @Synchronized
    fun restore() {
        if (hidden.isEmpty()) return
        val left = hidden.filterNot { (key, before) ->
            if (key == MASK) return@filterNot unmask()
            val now = settings.read(key).takeUnless { it == "null" }
            when {
                // An app may have switched its own service back on in the meantime.
                key == ACCESSIBILITY -> settings.write(key, join(before, now.orEmpty()))
                now == before -> true
                else -> settings.write(key, before)
            }
        }
        hidden.clear()
        hidden += left
        save()
    }

    private fun join(first: String, second: String) = (first.split(':') + second.split(':')).filter { it.isNotEmpty() }.distinct().joinToString(":")

    private fun save() {
        runCatching {
            if (hidden.isEmpty()) file.delete() else {
                // A new file each time, because the last one may belong to root while this runs as the shell.
                val fresh = File("${file.path}.new")
                fresh.delete()
                fresh.writeText(hidden.entries.joinToString("") { "${it.key}=${it.value}\n" })
                // After a restart the app may have to finish this without Shizuku.
                fresh.setReadable(true, false)
                // Whoever could write here could have settings changed.
                fresh.setWritable(false, false)
                fresh.setWritable(true, true)
                fresh.renameTo(file)
            }
        }
    }

    companion object {
        const val DEVELOPER = "global/development_settings_enabled"
        const val ADB = "global/adb_enabled"

        /** Stands for [ADB] in the file, so that nobody mistakes a masked value for one that was switched off. */
        const val MASK = "masked_adb"
        const val MASKED = "2"
        const val ON = "1"
        const val ACCESSIBILITY = "secure/enabled_accessibility_services"
        const val ACCESSIBILITY_ON = "secure/accessibility_enabled"

        // "am" up to Android 10, "wm" after that. The first is written before the app's own process has started.
        private val OPENED = listOf("create_activity", "restart_activity", "set_resumed_activity").flatMap { listOf("am_$it", "wm_$it") }
        private val COMPONENT = Regex("[\\[,]([A-Za-z0-9_.]+)/")

        fun logCommand(sinceMs: Long, sdk: Int): List<String> =
            listOf("logcat", "-b", "events", "-v", "raw", "-T", LogFollower.since(sinceMs)) +
                // Older versions cannot filter by writer. The worst a forged line can do is to hide these values.
                (if (sdk >= 33) listOf("--uid=1000") else emptyList()) + "-s" + OPENED.map { "$it:I" }

        /** The app a line is about, such as `[0,28717155,1156,com.example/.Main,NULL]`. */
        fun openedApp(line: String): String? = COMPONENT.find(line)?.groupValues?.get(1)
    }
}
