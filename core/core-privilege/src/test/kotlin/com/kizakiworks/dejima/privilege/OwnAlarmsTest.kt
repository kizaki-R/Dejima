// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.safety.SnapshotEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnAlarmsTest {
    private val own = unfrozen(HookContract.APPLICATION_ID)
    private val check = AppFlagCell(AppFlags.CONNECTION_CHECK)

    private fun unfrozen(pkg: String) = SettingListItemCell(SettingCell(SettingsNamespace.SYSTEM, ListSetting.HYPEROS_NO_FREEZE), pkg)
    private fun applied(owner: String, vararg cells: Cell) = cells.map { SnapshotEntry(owner, it, null, "1", 0) }

    @Test fun olderChangesGetTheExemptionToo() {
        val entries = applied("check", own, check) + applied("wake", own, WatchAppCell(WatchList.WAKE, "a.b")) +
            applied("connection", own, unfrozen("com.google.android.gms"))
        assertEquals(listOf("check", "wake", "connection"), lackingAlarms(entries))
    }

    @Test fun nothingIsAddedWhereNoAlarmIsNeeded() {
        assertEquals(emptyList<String>(), lackingAlarms(applied("check", own, check, DozeWhitelistCell(HookContract.APPLICATION_ID))))
        // Other systems have no such list.
        assertEquals(emptyList<String>(), lackingAlarms(applied("check", check)))
        assertEquals(emptyList<String>(), lackingAlarms(applied("key", own, AppFlagCell(AppFlags.POWER_KEY))))
        // With LSPosed, Dejima itself is not on the list.
        assertEquals(emptyList<String>(), lackingAlarms(applied("connection", unfrozen("com.google.android.gms"))))
    }
}
