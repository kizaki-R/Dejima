// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearbyInfoTest {
    @Test fun tellsTheBandsApart() {
        assertEquals("2.4", NearbyInfo.band(2437))
        assertEquals("5", NearbyInfo.band(5180))
        assertEquals("5", NearbyInfo.band(5885))
        assertEquals("6", NearbyInfo.band(5955))
        assertEquals("6", NearbyInfo.band(5975))
        assertNull(NearbyInfo.band(-1))
    }

    @Test fun aConnectionProvesMoreThanAnySetting() {
        assertEquals(SixGhz.CONNECTED, SixGhz.of(built = false, found = null, wifiOn = true, band = "6", region = "CN"))
        assertEquals(SixGhz.FOUND, SixGhz.of(built = true, found = true, wifiOn = true, band = "5", region = "CN"))
    }

    @Test fun theRegionRulesOverWhatTheModelWasBuiltFor() {
        assertEquals(SixGhz.REGION, SixGhz.of(built = true, found = false, wifiOn = true, band = "5", region = "CN"))
        assertEquals(SixGhz.CLOSED, SixGhz.of(built = false, found = false, wifiOn = true, band = "5", region = "TW"))
    }

    @Test fun whatTheModelWasBuiltForDoesNotMeanTheBandIsOpen() {
        assertEquals(SixGhz.NOT_FOUND, SixGhz.of(built = true, found = false, wifiOn = true, band = "5", region = "TW"))
        assertEquals(SixGhz.UNKNOWN, SixGhz.of(built = true, found = null, wifiOn = true, band = "5", region = null))
    }

    @Test fun withoutWifiNothingIsClosed() {
        assertEquals(SixGhz.WIFI_OFF, SixGhz.of(built = true, found = false, wifiOn = false, band = null, region = null))
        assertEquals(SixGhz.UNKNOWN, SixGhz.of(built = null, found = false, wifiOn = true, band = null, region = null))
    }

    @Test fun airDropNeedsTheDriverAndTheService() {
        assertEquals(AirDrop.READY, AirDrop.of(google = true, driver = null, service = false))
        assertEquals(AirDrop.READY, AirDrop.of(google = false, driver = true, service = true))
        assertEquals(AirDrop.DRIVER_ONLY, AirDrop.of(google = false, driver = true, service = false))
        assertEquals(AirDrop.NOT_FOUND, AirDrop.of(google = false, driver = false, service = false))
        assertEquals(AirDrop.UNKNOWN, AirDrop.of(google = false, driver = null, service = false))
    }

    @Test fun androidAutoFromThePlayStoreAloneIsNotEnough() {
        assertEquals(CarLink.MISSING, CarLink.of(null, enabled = false, access = false))
        assertEquals(CarLink.DISABLED, CarLink.of("18.2.664664-release", enabled = false, access = true))
        assertEquals(CarLink.NO_ACCESS, CarLink.of("18.2.664664-release", enabled = true, access = false))
        assertEquals(CarLink.STUB, CarLink.of("1.2.558700-stub", enabled = true, access = true))
        assertEquals(CarLink.READY, CarLink.of("18.2.664664-release", enabled = true, access = true))
    }
}
