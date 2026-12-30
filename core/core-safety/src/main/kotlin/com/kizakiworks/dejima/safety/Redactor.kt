// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.safety

/** Removes personal data from support reports. Runs on the final text, whatever produced it. */
class Redactor(sensitivePackages: Set<String> = emptySet(), keep: Set<String> = emptySet(), values: Set<String> = emptySet()) {
    /** Known harmless strings that look like personal data, such as dotted ROM versions. */
    private val kept = keep.filter { it.length >= 3 }.sortedByDescending { it.length }
        .map { it to Regex("(?<![A-Za-z0-9.])${Regex.escape(it)}(?![A-Za-z0-9]|\\.[0-9])") }

    /** Settings of the user, such as the address of a private server. */
    private val hidden = values.filter { it.length >= 4 }.sortedByDescending { it.length }

    private val aliases = sensitivePackages.sortedByDescending { it.length }
        .mapIndexed { i, pkg -> Regex("(?<![A-Za-z0-9_.])${Regex.escape(pkg)}(?![A-Za-z0-9_])") to "<app-${i + 1}>" }

    fun redact(text: String): String {
        var out = text
        hidden.forEach { out = out.replace(it, "<value>") }
        kept.forEachIndexed { i, (_, regex) -> out = regex.replace(out, "\u0001$i\u0002") }
        aliases.forEach { (regex, alias) -> out = regex.replace(out, alias) }
        RULES.forEach { (regex, label) -> out = regex.replace(out, label) }
        kept.forEachIndexed { i, (value, _) -> out = out.replace("\u0001$i\u0002", value) }
        return out
    }

    private companion object {
        val RULES = listOf(
            Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+") to "<email>",
            Regex("(?i)\\bauthorization\\s*[=:]\\s*([a-z]+\\s+)?[^\\s,;\"']+") to "<credential>",
            Regex("(?i)\\b(bearer|token|secret|password|passwd|api[_-]?key)(\\s*[=:]\\s*|\\s+)[^\\s,;\"']+") to "<credential>",
            Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)?") to "<token>",
            Regex("(?i)\\b(serial(no)?|imei|imsi|iccid|meid|android_id)(\\s*[=:]\\s*|\\s+)[A-Za-z0-9]+") to "<device-id>",
            Regex("(?i)\\b([0-9a-f]{2}:){5}[0-9a-f]{2}\\b") to "<mac>",
            Regex("(?i)(?<![0-9a-f:])(?:[0-9a-f]{1,4}:){3,7}[0-9a-f]{1,4}(?![0-9a-f:])") to "<ip>",
            Regex("(?i)(?<![0-9a-f:])(?:[0-9a-f]{1,4}:){2,6}:(?:[0-9a-f]{1,4})?") to "<ip>",
            Regex("(?<![0-9.])(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?![0-9.])") to "<ip>",
            Regex("(?<![0-9A-Za-z])\\+\\d[\\d -]{7,16}\\d(?![0-9])") to "<phone>",
            Regex("(?<![0-9A-Za-z.])(?:09\\d{2}[ -]?\\d{3}[ -]?\\d{3}|1[3-9]\\d{9})(?![0-9])") to "<phone>",
            Regex("(?<![0-9])\\d{15,20}(?![0-9])") to "<number>",
            Regex("/storage/emulated/\\d+/[^\\s\"']+") to "<user-file>",
            Regex("/sdcard/[^\\s\"']+") to "<user-file>",
        )
    }
}
