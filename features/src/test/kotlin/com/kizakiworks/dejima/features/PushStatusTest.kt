// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushStatusTest {
    @Test fun readsARunningConnection() {
        val text = """
            SERVICE com.google.android.gms/.gcm.GcmService a567c35 pid=1 user=0
                connected=mtalk.google.com/192.0.2.1,port=5228
                streamId=384/192,connects=2,failedLogins=0,lastConnectionDurationS=0
                connectTime=20:43/00:00
                Is client connected: true
        """.trimIndent()
        assertEquals(PushStatus(true, "mtalk.google.com", "20:43", 0), PushStatus.parse(text))
    }

    @Test fun aLostConnectionHasNoDuration() {
        val status = PushStatus.parse("streamId=0/0,connects=9,failedLogins=3\nconnectTime=00:00/05:10\nIs client connected: false")
        assertEquals(PushStatus(false, null, null, 3), status)
    }

    @Test fun anythingElseIsNoAnswer() {
        assertNull(PushStatus.parse("No services match: com.google.android.gms/.gcm.GcmService"))
    }
}
