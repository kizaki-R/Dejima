// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import com.kizakiworks.dejima.api.DeviceInfo
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.report.Feedback
import com.kizakiworks.dejima.report.Outcome
import com.kizakiworks.dejima.report.ReportNames
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedbackTest {
    private fun phone(name: String?, rom: String = "Xiaomi HyperOS", version: String? = "OS4.0.2.0.WABCDEF") =
        DeviceInfo("Xiaomi", "Redmi", "2603ABC12C", 37, "f", "hyperos", rom, version, RomRegion.CHINA, marketName = name)

    private val made = LocalDateTime.of(2026, 12, 30, 9, 5, 7)

    @Test fun theFileIsNamedAfterVersionPhoneAndTime() {
        assertEquals("Dejima_0.4.6_REDMI-K90-Ultra_261230-090507.txt", ReportNames.file("0.4.6", phone("REDMI K90 Ultra"), made))
        assertEquals("Dejima_0.4.6_2603ABC12C_261230-090507.txt", ReportNames.file("0.4.6", phone("手機 5 至尊版"), made))
        assertEquals("Dejima_0.4.6_2603ABC12C_261230-090507.txt", ReportNames.file("0.4.6", phone(null), made))
    }

    @Test fun theSubjectNamesResultPhoneAndSystem() {
        assertEquals("[Dejima 0.4.6] 部分通過｜REDMI K90 Ultra・HyperOS 4", ReportNames.subject("0.4.6", "部分通過", phone("REDMI K90 Ultra")))
        assertEquals("MagicOS 11", ReportNames.system(phone(null, "HONOR MagicOS", "MagicOS_11.0.0")))
        assertEquals("Android (API 37)", ReportNames.system(phone(null, "Android", null)))
    }

    @Test fun whatWasFilledInComesRightAfterTheVersion() {
        val report = "Dejima 0.4.6\nmade now\n\n[device]\nphone\n"
        assertEquals(report, Feedback().addTo(report))
        assertEquals(
            "Dejima 0.4.6\nmade now\n\n[feedback]\nresult: PARTLY_PASSED\nfeatures: a, b\nnote: one\n    two\n\n[device]\nphone\n",
            Feedback(Outcome.PARTLY_PASSED, setOf("b", "a"), " one\n\ntwo ").addTo(report),
        )
    }

    @Test fun featuresPickedEarlierDoNotCountWhenEverythingPassed() {
        assertFalse(Feedback(Outcome.ALL_PASSED, setOf("a")).section()!!.contains("features"))
    }
}
