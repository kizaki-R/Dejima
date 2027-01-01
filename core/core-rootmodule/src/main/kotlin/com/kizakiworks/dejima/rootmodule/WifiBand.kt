// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rootmodule

import com.kizakiworks.dejima.api.SixGhz

/**
 * Opens the 6 GHz band on phones that have the radio for it but whose system keeps it closed. Qualcomm drivers only.
 * Most of them do it in a settings file, which looks the same everywhere. Some do it inside the driver itself.
 */
object WifiBand {
    /** One build of a driver that was changed and then used on a phone. Any other build is left alone. */
    class Driver(
        val chip: String,
        val original: String,
        val patched: String,
        val offset: Int,
        /** As octal escapes for `printf`. */
        val bytes: String,
    )

    val DRIVERS = listOf(
        // REDMI K90 Pro Max. The driver drops 6 GHz when the board reports number 4. It now looks for one that no board has.
        Driver(
            "peach_v2", "d3140a1e28242773cf9947ba30dd6d17f8f261f0154fb74bfbadf7e9464766e8",
            "86975089c9a338cbd6be602dbba2ed04ad6f71421529cf36efd24e43c3bed064", 0x2b8fcd, "\\376\\077",
        ),
    )

    class Found(val state: SixGhz, val config: String, val driverFile: String, val driver: Driver?)

    /** Runs as the shell or as root. Only root can ask the driver which bands it has open. */
    val LOOK = """
        set -- ${'$'}(sed -n 's/^\(qca_cld3_[a-z0-9_]*\) .*/\1/p' /proc/modules)
        [ ${'$'}# = 1 ] || exit 0
        CHIP=${'$'}{1#qca_cld3_}
        CONFIG=${'$'}(readlink -f "/vendor/firmware/wlan/qca_cld/${'$'}CHIP/WCNSS_qcom_cfg.ini" 2>/dev/null)
        [ -f "${'$'}CONFIG" ] || CONFIG=/vendor/etc/wifi/${'$'}CHIP/WCNSS_qcom_cfg.ini
        LIMIT=${'$'}(sed -n 's/^BandCapability=\([0-9]*\).*/\1/p' "${'$'}CONFIG" 2>/dev/null | tail -n 1)
        DRIVER=/vendor_dlkm/lib/modules/${'$'}1.ko
        echo "chip=${'$'}CHIP"
        echo "config=${'$'}CONFIG"
        echo "limit=${'$'}LIMIT"
        echo "driver=${'$'}DRIVER"
        [ "${'$'}(id -u)" = 0 ] || exit 0
        command -v iw > /dev/null || { echo fixed=1; exit 0; }
        BANDS=${'$'}(iw phy 2>/dev/null) || exit 0
        case "${'$'}BANDS" in
          *'Band 4:'*) echo open=1 ;;
          *'Band 1:'*) echo open=0; [ -n "${'$'}LIMIT" ] || echo "hash=${'$'}(sha256sum "${'$'}DRIVER" | cut -d ' ' -f 1)" ;;
        esac
    """.trimIndent()

    fun read(answer: String): Found {
        val values = answer.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=').trim() }
        val chip = values["chip"].orEmpty()
        val driver = DRIVERS.firstOrNull { it.chip == chip && it.original == values["hash"] }
        val state = when {
            chip.isEmpty() -> SixGhz.NONE
            // Without the tool the module cannot tell whether the band is open. HONOR has none, and its kernel keeps the driver loaded.
            values["fixed"] == "1" -> SixGhz.NONE
            values["open"] == "1" -> SixGhz.OPEN
            values["limit"]?.toIntOrNull()?.let(::excludes) == true -> SixGhz.CONFIG
            driver != null -> SixGhz.DRIVER
            values["open"] == null && DRIVERS.any { it.chip == chip } -> SixGhz.NEEDS_ROOT
            else -> SixGhz.NONE
        }
        return Found(state, values["config"].orEmpty(), values["driver"].orEmpty(), driver)
    }

    /** One bit per band, the third for 6 GHz. Zero stands for 2.4 and 5 GHz. */
    private fun excludes(bands: Int) = bands and SIX == 0

    /**
     * Opens the band and drops the line that keeps 6 GHz out of every scan. Xiaomi phones sold with 6 GHz have no such line,
     * which leaves the driver at its own default.
     */
    fun openConfig(target: String, original: String): OverlayFile? {
        if (!PATH.matches(target) || ".." in target) return null
        val text = original.replace(LIMIT, "BandCapability=7").replace(SCAN, "")
        return if (text == original) null else OverlayFile(target, FeatureOverlay.sha256(original.toByteArray()), text)
    }

    private const val SIX = 4
    private val PATH = Regex("/vendor/[A-Za-z0-9_./-]+\\.ini")
    private val LIMIT = Regex("^BandCapability=[0-3]\\b", RegexOption.MULTILINE)
    private val SCAN = Regex("^scan_mode_6ghz=0[ \\t]*(\\r?\\n|\\z)", RegexOption.MULTILINE)
}
