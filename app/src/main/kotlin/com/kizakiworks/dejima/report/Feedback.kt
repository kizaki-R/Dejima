// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.report

import com.kizakiworks.dejima.api.DeviceInfo
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Set up for this project only. */
const val REPORT_ADDRESS = "dejima@kizakiworks.com"

enum class Outcome { ALL_PASSED, PARTLY_PASSED, NOT_WORKING }

/** What the user adds to a report. Goes into the file as well, so that it arrives whichever way the file is sent. */
data class Feedback(val outcome: Outcome? = null, val picked: Set<String> = emptySet(), val note: String = "") {
    /** Picked before the result was changed to "all passed", they no longer count. */
    val troubled: Set<String> get() = if (outcome == Outcome.ALL_PASSED) emptySet() else picked

    /** Null while nothing has been filled in. */
    fun section(): String? {
        if (outcome == null && troubled.isEmpty() && note.isBlank()) return null
        return listOfNotNull(
            "[feedback]", "result: ${outcome ?: "not given"}", troubled.takeIf { it.isNotEmpty() }?.let { "features: ${it.sorted().joinToString()}" },
            // A blank line would look like the start of the next section.
            note.trim().takeIf { it.isNotEmpty() }?.let { text -> "note: ${text.replace(Regex("\\s*\\n\\s*"), "\n    ")}" },
        ).joinToString("\n")
    }

    /** Right below the version, where it is seen first. */
    fun addTo(report: String): String {
        val section = section() ?: return report
        val head = report.substringBefore("\n\n")
        return "$head\n\n$section\n\n${report.removePrefix(head).trimStart('\n')}"
    }
}

object ReportNames {
    private val STAMP = DateTimeFormatter.ofPattern("yyMMdd-HHmmss")

    /** Version, phone and time, so that reports of several people do not get mixed up. */
    fun file(version: String, device: DeviceInfo, made: LocalDateTime): String {
        // Some brands name their phones in Chinese, which not every mail app keeps intact.
        val phone = device.phoneName.takeIf { name -> name.all { it.code in 32..126 } } ?: device.model
        return "Dejima_${version}_${phone.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')}_${made.format(STAMP)}.txt"
    }

    fun subject(version: String, outcome: String, device: DeviceInfo) = "[Dejima $version] $outcome｜${device.phoneName}・${system(device)}"

    /** Short, as in "HyperOS 4". The full version is in the text. */
    fun system(device: DeviceInfo): String {
        val name = device.romName.substringAfterLast(' ')
        // An unknown system has no version of its own.
        if (device.romVersion == null) return "$name (API ${device.sdk})"
        val major = Regex("\\d+").find(device.romVersion.orEmpty())?.value?.toIntOrNull()
        return if (major == null || major > 99) name else "$name $major"
    }
}
