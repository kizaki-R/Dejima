// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.rootmodule

import com.kizakiworks.dejima.api.SixGhz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiBandTest {
    private val known = WifiBand.DRIVERS.first()

    private fun state(vararg lines: String) = WifiBand.read(lines.joinToString("\n")).state

    /** The two lines as they are on the REDMI K90 Ultra. */
    @Test fun settingsFileIsRecognised() {
        assertEquals(SixGhz.CONFIG, state("chip=kiwi_v2", "limit=3"))
        assertEquals(SixGhz.CONFIG, state("chip=kiwi_v2", "limit=3", "open=0"))
        assertEquals(SixGhz.CONFIG, state("chip=kiwi_v2", "limit=0", "open=0"))
        assertEquals(SixGhz.OPEN, state("chip=kiwi_v2", "limit=3", "open=1"))
        assertEquals(SixGhz.NONE, state("chip=kiwi_v2", "limit=7", "open=0", "hash="))
        // HONOR WIN RT2, as root.
        assertEquals(SixGhz.NONE, state("chip=kiwi_v2", "limit=3", "fixed=1"))
    }

    @Test fun onlyTheDriverThatWasTriedIsChanged() {
        assertEquals(SixGhz.DRIVER, state("chip=${known.chip}", "limit=", "open=0", "hash=${known.original}"))
        assertEquals(SixGhz.NONE, state("chip=${known.chip}", "limit=", "open=0", "hash=${known.patched}"))
        assertEquals(SixGhz.NONE, state("chip=other", "limit=", "open=0", "hash=${known.original}"))
        assertEquals(SixGhz.NEEDS_ROOT, state("chip=${known.chip}", "limit="))
        assertEquals(SixGhz.NONE, state("chip=kiwi_v2", "limit="))
        assertEquals(SixGhz.NONE, state(""))
    }

    @Test fun changesNothingButTheTwoLines() {
        val path = "/vendor/etc/wifi/kiwi_v2/WCNSS_qcom_cfg.ini"
        val text = "gCountryCodePriority=1\n# Disabled 6G\nBandCapability=3\nscan_mode_6ghz=0\noem_6g_support_disable=1\nEND\n"
        val copy = WifiBand.openConfig(path, text)!!
        assertEquals(text.replace("Capability=3", "Capability=7").replace("scan_mode_6ghz=0\n", ""), copy.content)
        assertEquals(FeatureOverlay.sha256(text.toByteArray()), copy.originalHash)
        assertNull(WifiBand.openConfig(path, copy.content))
        assertNull(WifiBand.openConfig(path, "#BandCapability=3\nBandCapability=7\n"))
        assertNull(WifiBand.openConfig("/data/local/tmp/a.ini", text))
        assertNull(WifiBand.openConfig("/vendor/../data/a.ini", text))
    }
}
