// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CellTest {
    private fun CommandCell.parse(out: String, exit: Int = 0) =
        parse(CommandResult(readCommand(), exit, out, "", 0, 0))

    @Test fun settingDistinguishesMissingFromEmpty() {
        val cell = SettingCell(SettingsNamespace.GLOBAL, "private_dns_mode")
        assertEquals(CellRead.Known(null), cell.parse("null\n"))
        assertEquals(CellRead.Known(""), cell.parse("\n"))
        assertEquals(CellRead.Known("a b"), cell.parse("a b\n"))
        assertEquals("delete", cell.writeCommand(null).argv[3])
        assertEquals("a; rm -rf /", cell.writeCommand("a; rm -rf /").argv.last())
    }

    @Test fun dozeTreatsSystemEntryAsSatisfiedButKeepsUserStateSeparate() {
        val cell = DozeWhitelistCell("com.google.android.gms")
        val read = cell.parse("system-excidle,com.android.vending,1\nsystem,com.google.android.gms,10211\n") as CellRead.Known
        assertEquals(null, read.value)
        assertTrue(cell.satisfies(read, "1"))
        val excidleOnly = cell.parse("system-excidle,com.google.android.gms,10211\n") as CellRead.Known
        assertFalse(cell.satisfies(excidleOnly, "1"))
        val similar = cell.parse("user,com.google.android.gms.policy,1\n") as CellRead.Known
        assertFalse(cell.satisfies(similar, "1"))
    }

    @Test fun appOpParsesAllKnownShapes() {
        val cell = AppOpCell("a.b", "RUN_ANY_IN_BACKGROUND")
        val default = cell.parse("No operations.\nDefault mode: allow\n") as CellRead.Known
        assertEquals("allow", default.value)
        assertEquals("default", (cell.parse("RUN_ANY_IN_BACKGROUND: default") as CellRead.Known).effective)
        assertTrue(cell.satisfies(default, "allow"))
        val own = cell.parse("RUN_ANY_IN_BACKGROUND: ignore; rejectTime=+1s ago") as CellRead.Known
        assertEquals("ignore", own.value)
        assertFalse(cell.satisfies(own, "allow"))
        val uid = cell.parse("Uid mode: RUN_ANY_IN_BACKGROUND: ignore\nRUN_ANY_IN_BACKGROUND: allow") as CellRead.Known
        assertFalse(cell.satisfies(uid, "allow"))
        assertTrue(cell.parse("Error: No UID for a.b in user 0") is CellRead.Unknown)
    }

    @Test fun bucketExemptedCountsAsActive() {
        val cell = StandbyBucketCell("a.b")
        assertTrue(cell.satisfies(cell.parse("5\n") as CellRead.Known, "active"))
        assertFalse(cell.satisfies(cell.parse("40\n") as CellRead.Known, "active"))
        assertEquals("active", cell.writeCommand("exempted").argv.last())
        // After the app was opened the system takes over again, which is not a fault.
        assertTrue(cell.satisfies(cell.parse("20\n") as CellRead.Known, "active"))
    }

    @Test fun packageStateNeedsExactName() {
        val cell = PackageStateCell("com.vendor.app")
        assertEquals(CellRead.Known("enabled"), cell.parse("package:com.vendor.app.extra\n"))
        assertEquals(CellRead.Known("disabled"), cell.parse("package:com.vendor.app\n"))
        assertEquals("disable-user", cell.writeCommand("disabled").argv[1])
    }

    @Test fun suspendingIsReadPerUserAndStopsTheApp() {
        val cell = PackageSuspendCell("com.vendor.app")
        val dump = "  Package [com.vendor.app] (1):\n    User 0: ceDataInode=1 hidden=false suspended=%s stopped=false enabled=0\n    User 10: hidden=false suspended=true enabled=0\n"
        assertEquals(CellRead.Known(null), cell.parse(dump.format("false")))
        assertEquals(CellRead.Known("1"), cell.parse(dump.format("true")))
        assertTrue(cell.parse("Unable to find package: com.vendor.app\n") is CellRead.Unknown)
        assertEquals(listOf("suspend", "force-stop"), listOf(cell.writeCommand("1"), cell.followUp("1")).map { it.argv[1] })
        assertEquals("unstop", cell.followUp(null).argv[2])
    }

    @Test fun densityKeepsOverrideSeparateFromPhysical() {
        assertEquals(CellRead.Known(null, "600"), DensityCell.parse("Physical density: 600\n"))
        assertEquals(CellRead.Known("480", "480"), DensityCell.parse("Physical density: 600\nOverride density: 480\n"))
        assertEquals(listOf("wm", "density", "reset"), DensityCell.writeCommand(null).argv)
        assertThrows(IllegalArgumentException::class.java) { DensityCell.writeCommand("9") }
    }

    @Test fun roleImeAndLocale() {
        val role = RoleCell("android.app.role.ASSISTANT")
        assertEquals(CellRead.Known("com.google.android.googlequicksearchbox"), role.parse("com.google.android.googlequicksearchbox\n"))
        assertEquals(CellRead.Known(null), role.parse("\n"))
        // Up to Android 13 only the complete listing exists.
        val dump = """ROLE STATE (dumpsys role):
            |{ user_states={
            |    user_id=10
            |      name=android.app.role.ASSISTANT
            |      holders=other.user
            |    user_id=0
            |      name=android.app.role.HOME
            |      holders=a.launcher
            |      name=android.app.role.ASSISTANT
            |      %s
            |      name=android.app.role.SMS
            |      holders=a.sms""".trimMargin()
        assertEquals(CellRead.Known("a.b"), role.parse(dump.format("holders=a.b")))
        assertEquals(CellRead.Known(null), role.parse(dump.format("")))
        assertEquals(CellRead.Known("a.b"), role.parse(dump.replace("ROLE STATE", "ROLE MANAGER STATE").format("holders=a.b")))
        assertTrue(RoleCell("android.app.role.NONE").parse(dump.format("")) is CellRead.Unknown)
        val ime = ImeEnabledCell("com.a/.Ime")
        assertEquals(CellRead.Known("1"), ime.parse("com.b/.X\ncom.a/.Ime\n"))
        assertEquals(CellRead.Known(null), ime.parse("com.a/.Ime2\n"))
        val locale = AppLocaleCell("a.b")
        assertEquals(CellRead.Known("zh-TW,en-US"), locale.parse("Locales for a.b for user 0 are [zh-TW,en-US]"))
        assertEquals(CellRead.Known(null), locale.parse("Locales for a.b for user 0 are []"))
        assertThrows(IllegalArgumentException::class.java) { locale.writeCommand("zh TW") }
    }

    @Test fun numericAppOps() {
        val uid = AppOpCell("a.b", "READ_SCREEN_CONTEXT", wholeUid = true)
        assertEquals(CellRead.Known("ignore"), uid.parse("No operations.\nDefault mode: ignore\n"))
        assertEquals(CellRead.Known("ignore", "allow"), uid.parse("READ_SCREEN_CONTEXT: allow\nDefault mode: ignore\n"))
        assertEquals(CellRead.Known("allow"), uid.parse("Uid mode: READ_SCREEN_CONTEXT: allow\nDefault mode: ignore\n"))
        assertEquals(listOf("--uid", "a.b", "READ_SCREEN_CONTEXT", "allow"), uid.writeCommand("allow").argv.takeLast(4))
        val cell = AppOpCell("a.b", "10008")
        assertEquals(CellRead.Known("ignore"), cell.parse("MIUIOP(10008): ignore; rejectTime=+1d2h ago\n"))
        assertTrue(cell.parse("OTHER(10009): allow\n") is CellRead.Unknown)
        // A mode of the brand's own has to be written back as its number.
        assertEquals(CellRead.Known("5"), cell.parse("MIUIOP(10008): mode=5; time=+1d ago\n"))
        assertEquals(CellRead.Known("default", "ignore"), cell.parse("Uid mode: MIUIOP(10008): ignore\n"))
    }

    @Test fun listenerMatchesShortAndLongNames() {
        val cell = NotificationListenerCell("a.b/a.b.C")
        assertEquals(CellRead.Known("1"), cell.parse("x.y/.Z:a.b/.C\n"))
        assertEquals(CellRead.Known(null), cell.parse("null\n"))
    }

    @Test fun rejectsHostileIdentifiers() {
        listOf("", "a b", "a;b", "-d", "a/b", "a\nb", "\$x").forEach {
            assertThrows(it, IllegalArgumentException::class.java) { DozeWhitelistCell(it) }
        }
        assertThrows(IllegalArgumentException::class.java) { SettingCell(SettingsNamespace.GLOBAL, "a b") }
    }

    @Test fun cellsSurviveSerialization() {
        val cells: List<Cell> = listOf(
            SettingCell(SettingsNamespace.SECURE, "assistant"), DozeWhitelistCell("a.b"), AppOpCell("a.b", "WAKE_LOCK"),
            StandbyBucketCell("a.b"), PackageStateCell("a.b"), PackageSuspendCell("a.b"), DensityCell, RoleCell("a.b"), ImeEnabledCell("a.b/.C"),
            DefaultImeCell, AppLocaleCell("a.b"), AppFlagCell("z"), NotificationListenerCell("a.b/.C"), HookFlagCell("x"), ModuleComponentCell("y"),
        )
        val text = Json.encodeToString(cells)
        assertEquals(cells, Json.decodeFromString<List<Cell>>(text))
        assertEquals(cells.size, cells.map { it.id }.toSet().size)
    }

    @Test fun displayQuotesButNeverChangesArgv() {
        val c = Command("settings", "put", "it's")
        assertEquals("settings put 'it'\\''s'", c.display())
        assertEquals("it's", c.argv[2])
    }
}
