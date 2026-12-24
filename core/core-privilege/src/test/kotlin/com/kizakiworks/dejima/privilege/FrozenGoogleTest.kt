package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrozenGoogleTest {
    @Test
    fun onlyTheBrandsWithColorOsNeedToBeWoken() {
        listOf("OPPO", "OnePlus", "realme").forEach { assertTrue(it, FrozenGoogle.isExpectedOn(it)) }
        listOf("HONOR", "Xiaomi", "vivo", "Google").forEach { assertFalse(it, FrozenGoogle.isExpectedOn(it)) }
    }
}
