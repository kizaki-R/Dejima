// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.DOWN
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.EV_KEY
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.EV_SYN
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.POWER
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.SYN_DROPPED
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.UP
import com.kizakiworks.dejima.privilege.HeldPowerKey.Companion.VOLUME_DOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeldPowerKeyTest {
    private var told = 0
    private val key = HeldPowerKey { told++ }

    @Test fun aHeldKeyIsToldOnce() {
        assertNull(key.remaining(0))
        key.onEvent(EV_KEY, POWER, DOWN, 0)
        assertEquals(550L, key.remaining(100))
        key.onTime(649)
        assertEquals(0, told)
        key.onTime(650)
        key.onTime(2_000)
        assertEquals(1, told)
        assertNull(key.remaining(2_000))
    }

    @Test fun aShortPressDoesNotCount() {
        key.onEvent(EV_KEY, POWER, DOWN, 0)
        key.onEvent(EV_KEY, POWER, UP, 300)
        key.onTime(1_000)
        assertEquals(0, told)
    }

    @Test fun togetherWithAVolumeKeyItDoesNotCount() {
        key.onEvent(EV_KEY, VOLUME_DOWN, DOWN, 0)
        key.onEvent(EV_KEY, POWER, DOWN, 50)
        key.onTime(1_000)
        key.onEvent(EV_KEY, POWER, UP, 1_100)
        key.onEvent(EV_KEY, VOLUME_DOWN, UP, 1_100)

        key.onEvent(EV_KEY, POWER, DOWN, 2_000)
        key.onEvent(EV_KEY, VOLUME_DOWN, DOWN, 2_100)
        key.onEvent(EV_KEY, VOLUME_DOWN, UP, 2_200)
        key.onTime(3_000)
        assertEquals(0, told)

        key.onEvent(EV_KEY, POWER, UP, 3_100)
        key.onEvent(EV_KEY, POWER, DOWN, 4_000)
        key.onTime(4_650)
        assertEquals(1, told)
    }

    @Test fun aSecondDeviceForTheSameKeyIsNoNewPress() {
        key.onEvent(EV_KEY, POWER, DOWN, 0)
        key.onEvent(EV_KEY, POWER, DOWN, 300)
        assertEquals(250L, key.remaining(400))
        key.onTime(650)
        key.onEvent(EV_KEY, POWER, DOWN, 3_000)
        key.onTime(4_000)
        assertEquals(1, told)
    }

    @Test fun lostEventsEndThePress() {
        key.onEvent(EV_KEY, POWER, DOWN, 0)
        key.onEvent(EV_SYN, SYN_DROPPED, 0, 100)
        key.onTime(1_000)
        assertEquals(0, told)
    }

    private fun device(n: Int, keys: String) = "add device $n: /dev/input/event$n\n  name:     \"keys\"\n  events:\n    KEY (0001): $keys\n"

    @Test fun findsThePowerKeyAndTheVolumeKeys() {
        val volume = device(1, "KEY_VOLUMEUP          KEY_VOLUMEDOWN")
        val other = device(2, "KEY_POWER2            BTN_TOUCH")
        assertEquals(
            listOf("/dev/input/event1", "/dev/input/event0"),
            HeldPowerKey.devices(volume + other + device(0, "KEY_POWER")),
        )
        assertEquals(emptyList<String>(), HeldPowerKey.devices(volume + other))
    }
}
