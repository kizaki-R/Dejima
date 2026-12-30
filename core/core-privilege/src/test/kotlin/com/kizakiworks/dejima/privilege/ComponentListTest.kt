// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.prefs.ComponentList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentListTest {
    private val own = "com.kizakiworks.dejima/com.kizakiworks.dejima.privilege.PasskeyHelper"
    private val others = "a.b/a.b.Vault:com.google.android.gms/.auth.Passkeys"

    @Test fun theOthersKeepTheirPlace() {
        val added = ComponentList.add(others, own)
        assertEquals("$others:$own", added)
        assertEquals(added, ComponentList.add(added, own))
        assertEquals(others, ComponentList.remove(added, own))
    }

    @Test fun shortAndLongNamesAreTheSame() {
        assertTrue(ComponentList.contains(others, "com.google.android.gms/com.google.android.gms.auth.Passkeys"))
        assertFalse(ComponentList.contains(others, own))
    }

    @Test fun anEmptyListIsNoList() {
        assertEquals(own, ComponentList.add(null, own))
        assertEquals(own, ComponentList.add("null", own))
        assertNull(ComponentList.remove(own, own))
        assertNull(ComponentList.remove(null, own))
    }
}
