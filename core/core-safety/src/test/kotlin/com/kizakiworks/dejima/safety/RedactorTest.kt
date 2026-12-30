// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {
    @Test fun removesPersonalData() {
        val secrets = listOf(
            "someone.name+x@example.com.tw", "192.168.1.23", "fe80:1:2:3:4:5:6:7", "aa:bb:cc:dd:ee:ff",
            "+886 912 345 678", "0912-345-678", "13800138000", "356938035643809",
            "/sdcard/Download/salary.pdf", "/storage/emulated/0/DCIM/a.jpg",
        )
        val out = Redactor().redact(secrets.joinToString("\n") { "value $it end" })
        secrets.forEach { assertFalse("$it leaked in $out", it in out) }
        assertEquals(secrets.size, out.lines().size)
    }

    @Test fun removesLabelledSecrets() {
        val out = Redactor().redact("serialno=ABC123DEF token: s3cr3t Authorization: Bearer abc.def imei 123")
        listOf("ABC123DEF", "s3cr3t", "abc.def").forEach { assertFalse("$it leaked in $out", it in out) }
    }

    @Test fun hidesChosenAppsButKeepsLongerNames() {
        val out = Redactor(setOf("com.bank", "com.bank.pay")).redact("com.bank com.bank.pay com.bankrupt")
        assertFalse("com.bank " in out)
        assertFalse("com.bank.pay" in out)
        assertTrue("com.bankrupt" in out)
    }

    @Test fun hidesTheUsersOwnValues() {
        assertEquals("put <value> now", Redactor(values = setOf("ab12.dns.example.io")).redact("put ab12.dns.example.io now"))
    }

    @Test fun keepsTechnicalValues() {
        val text = "Android 17 build 11.0.0.108 exit 0 took 12:34:56 density 600"
        assertEquals(text, Redactor(keep = setOf("11.0.0.108")).redact(text))
        assertEquals("ver 4.0.0 at <ip>", Redactor(keep = setOf("4.0.0")).redact("ver 4.0.0 at 14.0.0.2"))
        assertEquals("ver 11.0.0.108 at <ip>", Redactor(keep = setOf("11.0.0.108")).redact("ver 11.0.0.108 at 10.0.0.1"))
    }
}
