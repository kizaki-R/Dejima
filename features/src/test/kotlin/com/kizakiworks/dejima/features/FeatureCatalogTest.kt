// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.AppFlagCell
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.CommandCell
import com.kizakiworks.dejima.api.DefaultImeCell
import com.kizakiworks.dejima.api.DeviceInfo
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.EnvironmentStatus
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.ImeEnabledCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PackageSuspendCell
import com.kizakiworks.dejima.api.RoleCell
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.SixGhz
import com.kizakiworks.dejima.api.StrategySelector
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.HookFlags
import com.kizakiworks.dejima.privilege.AppFlags
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureCatalogTest {
    private class Phone(
        val rom: String = "generic",
        val region: RomRegion = RomRegion.UNKNOWN,
        val sdk: Int = 36,
        override val env: EnvironmentStatus = ALL,
        val picks: Set<String> = setOf("jp.naver.line.android"),
        val installed: (String) -> Boolean = { true },
        val features: Set<String> = setOf(Google.CN_MARKER),
        val options: Map<String, String> = emptyMap(),
        val values: Map<Cell, String?> = emptyMap(),
        val locked: Set<String> = emptySet(),
        val privileged: Boolean = true,
        val missingConfig: List<String>? = emptyList(),
        val version: String = "1",
        val assistants: List<String> = listOf("com.brand.voice"),
        val present: List<String> = listOf("com.brand.voice"),
        val fixedCheck: Boolean = false,
        val undone: Set<String> = emptySet(),
        override val passkeyWindow: String? = "",
    ) : FeatureContext {
        override val device = DeviceInfo("m", "b", "x", sdk, "f", rom, rom, version, region, 1200)
        override fun selection(key: String) = picks
        override fun option(featureId: String, key: String) = options["$featureId/$key"]
        override fun isInstalled(pkg: String) = installed(pkg)
        override fun hasSystemFeature(name: String) = name in features
        override fun hasService(component: String) = installed(component.substringBefore('/'))
        override fun holdsPermission(pkg: String, permission: String) = privileged
        override val missingGoogleConfig = missingConfig
        override val fixedConnectivityCheck = fixedCheck
        override fun keyboards(pkg: String) = listOf("$pkg/.Ime")
        override val brandAssistants = assistants
        override val installedAssistants = present
        override fun mayDisable(pkg: String) = pkg !in locked
        override fun undoneSinceStart(featureId: String) = featureId in undone
        override suspend fun read(cell: Cell): CellRead = CellRead.Known(values[cell])
    }

    private fun feature(id: String): Feature = allFeatures().single { it.id == id }

    @Test fun everyCombinationProducesValidUniqueChanges() = runTest {
        for (rom in listOf("generic", "hyperos", "coloros", "originos", "magicos")) for (region in RomRegion.entries) for (sdk in 29..37) {
            val phone = Phone(rom, region, sdk)
            allFeatures().forEach { feature ->
                feature.diagnose(phone)
                feature.strategies.forEach { way ->
                    way.support(phone)
                    val changes = way.changes(phone)
                    assertTrue("${feature.id}/${way.id} is empty", changes.isNotEmpty())
                    assertEquals("${feature.id}/${way.id} repeats a cell", changes.size, changes.map { it.cell }.toSet().size)
                    changes.forEach { c -> (c.cell as? CommandCell)?.let { it.readCommand(); it.writeCommand(c.target) } }
                }
            }
        }
    }

    @Test fun idsAreUniqueAndEveryFeatureHasAWay() {
        val all = allFeatures()
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { f -> f.strategies.isNotEmpty() && f.strategies.map { it.id }.toSet().size == f.strategies.size })
    }

    @Test fun aSecondUserCanChangeNothing() {
        val phone = Phone(env = EnvironmentStatus(mode = WorkingMode.NONE, shizuku = ShizukuState.READY, rootGranted = true))
        assertTrue(allFeatures().all { StrategySelector.select(it, phone) == null })
    }

    @Test fun globalSystemsAreLeftAlone() {
        val support = feature("push_connection").strategies.map { it.support(Phone("hyperos", RomRegion.GLOBAL)) }
        assertTrue(support.all { it == SupportLevel.NOT_NEEDED })
    }

    @Test fun userChoiceOfWayWins() {
        val connection = feature("push_connection")
        assertEquals("list", StrategySelector.select(connection, Phone("hyperos"))?.id)
        val phone = Phone("hyperos", options = mapOf("push_connection/strategy" to "hook"))
        assertEquals("hook", StrategySelector.select(connection, phone)?.id)
        assertEquals("hook", StrategySelector.select(connection, Phone("coloros"))?.id)
    }

    @Test fun assistantWritesSettingsAfterTheRole() = runTest {
        val changes = feature("google_assistant").strategies.first().changes(Phone())
        val role = changes.indexOfFirst { it.cell is RoleCell }
        val service = changes.indexOfFirst { (it.cell as? SettingCell)?.key == "voice_interaction_service" }
        assertTrue(role in 0 until service)
        assertFalse(changes.any { (it.cell as? SettingCell)?.key == "assist_structure_enabled" })
        val blocked = Phone(values = mapOf(secure("assist_structure_enabled") to "0"))
        assertTrue(feature("google_assistant").strategies.first().changes(blocked).any { (it.cell as? SettingCell)?.key == "assist_structure_enabled" })
    }

    @Test fun yoyoIsTurnedOffBeforeTheAssistantIsSet() = runTest {
        val shizuku = Phone("magicos", env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY))
        val way = StrategySelector.select(feature("google_assistant"), shizuku)!!
        assertEquals(PackageStateCell("com.hihonor.magicvoice"), way.changes(shizuku).first().cell)
        // With LSPosed it can stay.
        val hooked = StrategySelector.select(feature("google_assistant"), Phone("magicos"))!!
        assertEquals(HookFlagCell(HookFlags.KEEP_ASSISTANT), hooked.changes(Phone("magicos")).first().cell)
        val without = Phone("magicos", installed = { it != "com.hihonor.magicvoice" })
        assertEquals("shell", StrategySelector.select(feature("google_assistant"), without)?.id)
        assertEquals("shell", StrategySelector.select(feature("google_assistant"), Phone("hyperos"))?.id)
    }

    @Test fun navigationSearchTellsWhatIsInTheWay() = runTest {
        val feature = feature("google_navigation")
        val on = mapOf<Cell, String?>(AppFlagCell(AppFlags.NAVIGATION_SEARCH) to "1", secure("display_indicator") to "1")
        fun phone(values: Map<Cell, String?>, yoyo: Boolean) = Phone("magicos", values = values, installed = { yoyo || it != "com.hihonor.magicvoice" })
        assertEquals(null, feature.diagnose(phone(emptyMap(), yoyo = true)))
        assertEquals(R.string.google_navigation_yoyo, feature.diagnose(phone(on, yoyo = true))?.detailRes)
        assertEquals(null, feature.diagnose(phone(on, yoyo = false)))
        assertEquals(R.string.google_navigation_hidden, feature.diagnose(phone(on + (secure("display_indicator") to "0"), yoyo = false))?.detailRes)
        val buttons = on + mapOf(secure("display_indicator") to "0", secure("navigation_mode") to "100")
        assertEquals(null, feature.diagnose(phone(buttons, yoyo = false)))
        assertEquals(null, StrategySelector.select(feature, Phone("originos")))
    }

    @Test fun whatNeedsGoogleAsTheAssistantSaysSoBeforeItIsApplied() = runTest {
        val key = secure("voice_interaction_service")
        fun phone(rom: String, assistant: String?) = Phone(rom, values = mapOf(key to assistant))
        val bar = feature("google_navigation")
        for (rom in listOf("hyperos", "coloros", "magicos")) {
            val told = bar.diagnose(phone(rom, "com.brand.voice/.Service"))!!
            assertEquals(R.string.google_navigation_assistant, told.detailRes)
            assertTrue(told.blocks)
            assertNull(bar.diagnose(phone(rom, Google.VOICE)))
            // Forgotten with a restart, and Dejima is about to put it back.
            assertNull(bar.diagnose(phone(rom, "")))
        }
        // There is no way to do it here, which must not turn into a request.
        assertNull(bar.diagnose(phone("originos", "com.brand.voice/.Service")))

        val power = feature("google_power_key")
        for (rom in listOf("coloros", "originos", "magicos")) {
            val told = power.diagnose(phone(rom, "com.brand.voice/.Service"))!!
            assertEquals(R.string.google_brand_off_current, told.detailRes)
            assertEquals(false, told.blocks)
            assertNull(power.diagnose(phone(rom, Google.VOICE)))
        }
        // The key may open any assistant the user has picked, only not the brand's own.
        assertNull(power.diagnose(phone("magicos", "com.openai.chatgpt/.Service")))
        assertNull(power.diagnose(phone("generic", "com.brand.voice/.Service")))
    }

    @Test fun whatOthersNeedComesFirst() {
        val google = allFeatures().filter { it.category == FeatureCategory.GOOGLE }.map { it.id }
        assertEquals("google_assistant", google.first())
        val tools = allFeatures().map { it.id }
        assertTrue(tools.indexOf("tool_keyboard") < tools.indexOf("tool_keyboard_hide"))
    }

    @Test fun colorOsNeedsNoRootForThePowerKeyAndTheNavigationBar() = runTest {
        val phone = Phone("coloros", env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY))
        val power = StrategySelector.select(feature("google_power_key"), phone)!!
        assertEquals("watch", power.id)
        assertEquals("1", power.changes(phone).single { it.cell == AppFlagCell(AppFlags.POWER_KEY) }.target)
        assertEquals("hook", StrategySelector.select(feature("google_power_key"), Phone("coloros"))?.id)
        val bar = StrategySelector.select(feature("google_navigation"), phone)!!
        assertEquals("touch", bar.id)
        val cells = bar.changes(phone).map { it.cell }
        assertTrue(secure("oplus_home_handle_wake_up_ocr_enable") in cells)
        assertFalse(secure("NavLongPress") in cells)
        val on = mapOf<Cell, String?>(AppFlagCell(AppFlags.NAVIGATION_SEARCH) to "1")
        assertEquals(R.string.google_navigation_assistant, feature("google_navigation").diagnose(Phone("coloros", values = on))?.detailRes)
    }

    @Test fun changingTheKindOfNavigationAsksForNothingNewOnColorOs() = runTest {
        val home = secure("assist_long_press_home_enabled")
        val mode = secure("navigation_mode")
        val on = AppFlagCell(AppFlags.NAVIGATION_SEARCH)
        val bar = feature("google_navigation").strategies.single { it.id == "touch" }
        suspend fun asked(vararg values: Pair<Cell, String?>) = bar.changes(Phone("coloros", values = mapOf(*values))).singleOrNull { it.cell == home }?.target
        listOf("0", "2").forEach {
            assertEquals("0", asked(mode to it))
            assertEquals("0", asked(mode to it, on to "1", home to "0"))
        }
        // Applied with gestures by an earlier version.
        assertNull(asked(mode to "2", on to "1"))
        assertEquals("0", asked(mode to "0", on to "1"))
    }

    @Test fun hyperOsGivesUpItsOwnAnswerToTheNavigationBar() = runTest {
        val feature = feature("google_navigation")
        val way = StrategySelector.select(feature, Phone("hyperos"))!!
        assertEquals("touch", way.id)
        // Frozen, the Google app would not answer.
        listOf("google_navigation", "google_assistant").forEach { id ->
            val cells = StrategySelector.select(feature(id), Phone("hyperos"))!!.changes(Phone("hyperos")).map { it.cell }
            assertTrue(id, cells.any { it is SettingListItemCell && it.item == Google.APP })
        }
        assertEquals("None", way.changes(Phone("hyperos")).single { it.cell == secure("NavLongPress") }.target)
        val on = mapOf<Cell, String?>(AppFlagCell(AppFlags.NAVIGATION_SEARCH) to "1", secure("voice_interaction_service") to Google.VOICE)
        assertEquals(null, feature.diagnose(Phone("hyperos", values = on)))
        assertEquals(
            R.string.google_navigation_assistant,
            feature.diagnose(Phone("hyperos", values = on + (secure("voice_interaction_service") to "com.miui.voiceassist/.Any")))?.detailRes,
        )
        // Dejima knows where the line would be.
        assertEquals(null, feature.diagnose(Phone("hyperos", values = on + (global("hide_gesture_line") to "1"))))
    }

    @Test fun hyperOsMayNotFreezeAppsThatRunInTheBackground() = runTest {
        suspend fun unfrozen(id: String, phone: Phone) = StrategySelector.select(feature(id), phone)!!.changes(phone)
            .mapNotNull { (it.cell as? SettingListItemCell)?.item }.toSet()
        val picked = "jp.naver.line.android"
        assertEquals(setOf(picked), unfrozen("push_apps_background", Phone("hyperos")))
        // Dejima takes over when Shizuku stops, so it must not be frozen either.
        assertEquals(setOf(Google.GMS, Google.GSF, picked, HookContract.APPLICATION_ID), unfrozen("push_connection", Phone("hyperos")))
        assertEquals(emptySet<String>(), unfrozen("push_apps_background", Phone("coloros")))
    }

    @Test fun theOwnAlarmsAreExemptBeforeAnythingSetsOne() = runTest {
        val exemption = Change(DozeWhitelistCell(HookContract.APPLICATION_ID), "1")
        for (id in listOf("push_connection", "push_wake", "push_check")) {
            suspend fun changes(rom: String): List<Change> {
                val phone = Phone(rom, env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY))
                return StrategySelector.select(feature(id), phone)?.changes(phone).orEmpty()
            }
            assertEquals(id, exemption, changes("hyperos").first())
            assertFalse(id, exemption in changes("coloros"))
        }
    }

    @Test fun everyBrandHasItsOwnSwitchForTheNight() = runTest {
        val feature = feature("push_night")
        suspend fun targets(rom: String) = StrategySelector.select(feature, Phone(rom))!!.changes(Phone(rom)).associate { it.cell to it.target }
        assertEquals(mapOf<Cell, String?>(secure("deepsleep_switch_state") to "0"), targets("coloros"))
        assertEquals(mapOf<Cell, String?>(secure("sec_pc_config_scenario_policies_open") to "0"), targets("hyperos"))
        assertEquals(mapOf<Cell, String?>(system("power_saving_on") to "0", global("wifi_sleep_policy") to "2"), targets("magicos"))
        assertNull(StrategySelector.select(feature, Phone("generic")))
        assertNull(StrategySelector.select(feature, Phone("originos")))
        assertNull(StrategySelector.select(feature, Phone("hyperos", RomRegion.GLOBAL)))
        // Without Shizuku the permission is enough, except where a system setting is involved.
        val permission = EnvironmentStatus(mode = WorkingMode.BASIC, hasSecureSettings = true)
        assertEquals("permission", StrategySelector.select(feature, Phone("hyperos", env = permission))?.id)
        assertNull(StrategySelector.select(feature, Phone("magicos", env = permission)))
    }

    @Test fun theConnectionCheckIsAnExtraForMainlandSystems() = runTest {
        val feature = feature("push_check")
        val shizuku = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY)
        for (rom in listOf("coloros", "hyperos", "magicos", "originos")) {
            val phone = Phone(rom, env = shizuku)
            assertEquals("1", StrategySelector.select(feature, phone)!!.changes(phone).first { it.cell == AppFlagCell(AppFlags.CONNECTION_CHECK) }.target)
        }
        // Without a run through the night nobody may read that it is confirmed.
        assertTrue(feature.strategies.all { it.support(Phone("coloros", RomRegion.CHINA, version = "V16.0.0")) == SupportLevel.POSSIBLE })
        assertFalse(feature.partOfCheckup)
        assertNull(StrategySelector.select(feature, Phone("generic")))
        assertNull(StrategySelector.select(feature, Phone("hyperos", installed = { it != Google.GMS })))
    }

    @Test fun whatTheHookKeepsInTheListCanBeTakenOutAgain() = runTest {
        val way = feature("push_connection").strategies.single { it.id == "hook" }
        val changes = way.changes(Phone("hyperos"))
        assertEquals(setOf(Google.GMS, Google.GSF, "jp.naver.line.android"), changes.mapNotNull { (it.cell as? SettingListItemCell)?.item }.toSet())
        // Undone in reverse order. While it is on, the hook would put the entries back.
        assertEquals(HookFlagCell(HookFlags.PUSH_UNFREEZE), changes.last().cell)
        assertTrue(way.changes(Phone("magicos")).none { it.cell is SettingListItemCell })
    }

    @Test fun aMarkerThatComesBackCanBeRemovedAgain() = runTest {
        val feature = feature("google_region")
        val gone = Phone("hyperos", features = emptySet())
        assertEquals(HealthState.HEALTHY, feature.diagnose(gone)?.state)
        assertNull(StrategySelector.select(feature, gone))
        val undone = Phone("hyperos", features = emptySet(), undone = setOf("google_region"))
        assertEquals(R.string.google_region_returns, feature.diagnose(undone)?.detailRes)
        assertEquals("module", StrategySelector.select(feature, undone)?.id)
    }

    @Test fun hyperOsClearsTheAndroidSettingOfThePowerKey() = runTest {
        suspend fun cells(rom: String) = feature("google_power_key").strategies.first().changes(Phone(rom)).map { it.cell }
        assertEquals(listOf(system("long_press_power_key")), cells("hyperos"))
        assertEquals(listOf(global("power_button_long_press")), cells("magicos"))
    }

    @Test fun thePowerKeyOpensWhatIsPicked() = runTest {
        val feature = feature("google_power_key")
        val google = mapOf<Cell, String?>(secure("voice_interaction_service") to Google.VOICE)
        fun phone(rom: String, target: String, values: Map<Cell, String?> = google, installed: (String) -> Boolean = { true }) =
            Phone(rom, options = mapOf("google_power_key/target" to target), values = values, installed = installed)
        val circle = WatchList.CIRCLE_TO_SEARCH
        val chat = "com.openai.chatgpt"
        for ((rom, quiet) in mapOf("hyperos" to (system("long_press_power_key") to "dejima"), "magicos" to (global("power_button_long_press") to "0"), "coloros" to null)) {
            for (target in listOf(circle, chat)) {
                val phone = phone(rom, target)
                assertNull("$rom $target", feature.diagnose(phone))
                val changes = StrategySelector.select(feature, phone)!!.changes(phone)
                assertTrue(rom, changes.any { it.cell == WatchAppCell(WatchList.POWER_TARGET, target) && it.target == "1" })
                assertTrue(rom, changes.any { it.cell == AppFlagCell(AppFlags.POWER_KEY) && it.target == "1" })
                quiet?.let { (cell, value) -> assertEquals(rom, value, changes.single { it.cell == cell }.target) }
                // Only HyperOS has a switch for it, and only an app has a panel.
                val panel = changes.filter { (it.cell as? AppOpCell)?.op == "10021" }
                assertEquals(rom, if (rom == "hyperos" && target == chat) listOf(Change(AppOpCell(chat, "10021"), "allow")) else emptyList<Change>(), panel)
            }
            // As before, the system opens it wherever it can.
            val before = phone(rom, Google.APP)
            assertTrue(rom, StrategySelector.select(feature, before)!!.changes(before).none { it.cell is WatchAppCell })
        }
        assertEquals(R.string.google_navigation_assistant, feature.diagnose(phone("hyperos", circle, emptyMap()))?.detailRes)
        assertEquals(chat, feature.diagnose(phone("hyperos", chat) { it != chat })?.getApp)
        for (rom in listOf("generic", "originos")) {
            val refused = feature.diagnose(phone(rom, chat))!!
            assertEquals(R.string.google_power_default_only, refused.detailRes)
            assertTrue(refused.blocks)
        }
    }

    @Test fun nothingElseCallsBreenoWhenTheBarIsHeld() = runTest {
        suspend fun changes(values: Map<Cell, String?>) = Phone("coloros", values = values).let { StrategySelector.select(feature("google_navigation"), it)!!.changes(it) }
        val key = secure("oplus_gesture_handle_cui_enable")
        assertEquals("0", changes(mapOf(key to "1")).single { it.cell == key }.target)
        assertTrue(changes(mapOf(key to "0")).any { it.cell == key })
        assertTrue(changes(emptyMap()).none { it.cell == key })
    }

    @Test fun assistantMaySeeTheScreenSinceAndroid17() = runTest {
        suspend fun cells(sdk: Int) = feature("google_assistant").strategies.first()
            .changes(Phone("hyperos", sdk = sdk, values = mapOf(secure("assist_screenshot_enabled") to "0"))).map { it.cell }
        val permission = AppOpCell(Google.APP, "READ_SCREEN_CONTEXT", wholeUid = true)
        assertTrue(permission in cells(37))
        assertFalse(secure("assist_screenshot_enabled") in cells(37))
        assertTrue(secure("assist_screenshot_enabled") in cells(36))
        assertFalse(permission in cells(36))
    }

    @Test fun assistantSurvivesARestart() = runTest {
        val assistant = feature("google_assistant")
        val key = secure("voice_recognition_service")
        suspend fun recognizer(phone: Phone) = assistant.strategies.first().changes(phone).singleOrNull { it.cell == key }?.target
        assertEquals(Google.RECOGNIZERS.first(), recognizer(Phone("hyperos")))
        assertNull(assistant.diagnose(Phone("hyperos")))
        // The Google app of today no longer has one, and the brand's assistant would be back after the next start.
        class Bare(val inner: Phone) : FeatureContext by inner {
            override fun hasService(component: String) = component !in Google.RECOGNIZERS && inner.hasService(component)
        }
        val bare = Bare(Phone("hyperos"))
        assertFalse(assistant.strategies.first().changes(bare).any { it.cell == key })
        assertEquals(R.string.google_assistant_restart, assistant.diagnose(bare)?.detailRes)
        assertNull(assistant.diagnose(Bare(Phone("hyperos", values = mapOf(key to "com.brand.speech/.Asr")))))
        assertNull(assistant.diagnose(Bare(Phone(assistants = emptyList()))))
    }

    @Test fun hyperOsMayStartDejimaForWhatRunsInTheBackground() = runTest {
        val own = AppOpCell("com.kizakiworks.dejima", "10008")
        suspend fun allows(id: String, rom: String) = StrategySelector.select(feature(id), Phone(rom))!!.changes(Phone(rom))
            .let { all -> all.any { it.cell == own } && all.any { (it.cell as? SettingListItemCell)?.item == own.pkg } }
        listOf("google_navigation", "google_handover").forEach { assertTrue(it, allows(it, "hyperos")) }
        assertFalse(allows("google_handover", "coloros"))
    }

    @Test fun speechOutputNamesTheAppItNeeds() = runTest {
        val speech = feature("google_tts")
        assertEquals(R.string.google_tts_missing, speech.diagnose(Phone("hyperos", installed = { it != Google.TTS }))?.detailRes)
        assertNull(speech.diagnose(Phone("hyperos")))
    }

    @Test fun thePasskeyFixIsOnlyForTheWindowOfXiaomi() = runTest {
        val fix = feature("google_passkey")
        for (way in fix.strategies) {
            assertTrue(way.support(Phone("hyperos", RomRegion.CHINA, sdk = 37)).canApply)
            assertEquals(SupportLevel.NOT_NEEDED, way.support(Phone("hyperos", RomRegion.GLOBAL, sdk = 37)))
            // Whatever the region says, the system does not use its own window.
            assertEquals(SupportLevel.NOT_NEEDED, way.support(Phone("hyperos", RomRegion.CHINA, sdk = 37, passkeyWindow = "${Google.GMS}/.Window")))
            assertEquals(SupportLevel.UNSUPPORTED, way.support(Phone("hyperos", RomRegion.CHINA, sdk = 34)))
            assertEquals(SupportLevel.UNSUPPORTED, way.support(Phone("hyperos", RomRegion.CHINA, sdk = 37, installed = { it != Google.GMS })))
            assertEquals(SupportLevel.UNSUPPORTED, way.support(Phone("coloros", RomRegion.CHINA, sdk = 37)))
        }
        assertNull(fix.diagnose(Phone("hyperos", RomRegion.CHINA, sdk = 37)))
        assertEquals(HealthState.UNSUPPORTED, fix.diagnose(Phone("magicos", RomRegion.CHINA, sdk = 36))?.state)
        assertEquals(R.string.google_passkey_fine, fix.diagnose(Phone("magicos", RomRegion.CHINA, sdk = 36))?.detailRes)
        assertNull(fix.diagnose(Phone("magicos", RomRegion.CHINA, sdk = 33)))
        assertEquals(HealthState.NOT_NEEDED, fix.diagnose(Phone("hyperos", RomRegion.GLOBAL, sdk = 37))?.state)
    }

    @Test fun thePasskeyFixWorksWithoutLsposed() {
        val fix = feature("google_passkey")
        assertEquals("hook", StrategySelector.select(fix, Phone("hyperos", RomRegion.CHINA, sdk = 37))?.id)
        val shizuku = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY)
        assertEquals("helper", StrategySelector.select(fix, Phone("hyperos", RomRegion.CHINA, sdk = 37, env = shizuku))?.id)
    }

    @Test fun newPasskeysGoToGoogleEitherWay() = runTest {
        val phone = Phone("hyperos", RomRegion.CHINA, sdk = 37)
        for (way in feature("google_passkey").strategies) assertTrue(Change(secure("credential_service_primary"), Google.PASSKEYS) in way.changes(phone))
    }

    @Test fun savedPasswordsComeFromGoogleUnlessTheUserChoseAnotherManager() = runTest {
        val cell = secure("autofill_service")
        suspend fun change(now: String?) = feature("google_passkey").strategies.map { way ->
            way.changes(Phone("hyperos", RomRegion.CHINA, sdk = 37, values = mapOf(cell to now))).single { it.cell == cell }.target
        }.distinct().single()
        assertEquals(Google.AUTOFILL, change("com.miui.passwords/.newautofill.MiuiAutofillService"))
        assertEquals(Google.AUTOFILL, change(Google.AUTOFILL))
        val short = "com.google.android.gms/.autofill.service.AutofillService"
        assertEquals(short, change(short))
        assertEquals("com.x8bit.bitwarden/.Autofill", change("com.x8bit.bitwarden/.Autofill"))
        assertNull(change(null))
    }

    @Test fun stoppedAppsHearNotificationsWithoutLsposedToo() = runTest {
        val wake = feature("push_wake")
        assertEquals("hook", StrategySelector.select(wake, Phone("coloros", RomRegion.CHINA, version = "V16.0.0"))?.id)
        val phone = Phone("hyperos", RomRegion.CHINA, env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY))
        val way = StrategySelector.select(wake, phone)!!
        assertEquals("watch", way.id)
        assertTrue(Change(WatchAppCell(WatchList.WAKE, "jp.naver.line.android"), "1") in way.changes(phone))
    }

    @Test fun settingsThatTheSystemIgnoresAreNotOffered() = runTest {
        val check = feature("tool_connectivity")
        val fixed = Phone("hyperos", fixedCheck = true)
        assertEquals(R.string.tool_connectivity_fixed, check.diagnose(fixed)?.detailRes)
        assertNull(StrategySelector.select(check, fixed))
        assertNull(check.diagnose(Phone("magicos")))
        assertTrue(StrategySelector.select(check, Phone("magicos")) != null)

        val time = feature("tool_time")
        assertEquals(HealthState.NOT_NEEDED, time.diagnose(Phone("hyperos", RomRegion.CHINA, version = "OS4.0.0.15"))?.state)
        assertNull(time.diagnose(Phone("hyperos", RomRegion.GLOBAL, version = "OS4.0.0.15")))
    }

    @Test fun rootModuleIsSuggestedBeforeLsposed() {
        val phone = Phone("magicos", RomRegion.CHINA, features = setOf(Google.CN_MARKER), env = EnvironmentStatus(mode = WorkingMode.BASIC))
        assertEquals("module", StrategySelector.locked(feature("google_region"), phone)?.id)
    }

    @Test fun onlyPlayServicesNeedsTheBatteryExemption() = runTest {
        val cells = feature("push_google").strategies.single().changes(Phone()).map { it.cell }
        assertEquals(listOf(Google.GMS), cells.filterIsInstance<DozeWhitelistCell>().map { it.pkg })
    }

    @Test fun systemNameIsNotRepeated() {
        fun label(name: String, version: String?) = DeviceInfo("m", "b", "x", 36, "f", "id", name, version, RomRegion.CHINA).systemLabel
        assertEquals("HONOR MagicOS 11.0.0", label("HONOR MagicOS", "MagicOS_11.0.0"))
        assertEquals("OriginOS 6", label("OriginOS", "OriginOS 6"))
        assertEquals("ColorOS V16.1.0", label("ColorOS", "V16.1.0"))
        assertEquals("Android", label("Android", null))
    }

    @Test fun lockedAppsNeverReachThePlan() = runTest {
        val phone = Phone(picks = setOf("a.ok", "com.android.phone"), locked = setOf("com.android.phone"))
        val cells = feature("system_debloat").strategies.first().changes(phone).map { it.cell }
        assertEquals(listOf(PackageStateCell("a.ok")), cells)
    }

    @Test fun hyperOs4FreezesInsteadOfDisabling() = runTest {
        val shizuku = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY)
        fun phone(env: EnvironmentStatus) = Phone("hyperos", RomRegion.CHINA, version = "OS4.0.0.15.XHPCNXM", picks = setOf("a.ok"), env = env)
        val phone = phone(shizuku)
        val way = StrategySelector.select(feature("system_debloat"), phone)!!
        assertEquals("freeze", way.id)
        // Root may disable them for good.
        assertEquals("root", StrategySelector.select(feature("system_debloat"), phone(ALL))?.id)
        // Last, because the app has to be stopped after its background work was forbidden.
        assertEquals(PackageSuspendCell("a.ok"), way.changes(phone).last().cell)
        assertEquals("shell", StrategySelector.select(feature("system_debloat"), Phone("magicos"))?.id)
    }

    @Test fun tabletDensityReachesTheLimit() {
        for (px in listOf(720, 1080, 1200, 1216, 1264, 1280, 1440)) {
            assertTrue("$px", px * 160 / tabletDensity(px) >= 640)
        }
    }

    @Test fun editedBackupCannotInjectAServer() = runTest {
        val phone = Phone(options = mapOf("tool_dns/host" to "evil.example"))
        assertEquals("dns.google", feature("tool_dns").strategies.first().changes(phone).first().target)
    }

    private companion object {
        val ALL = EnvironmentStatus(
            mode = WorkingMode.FULL, shizuku = ShizukuState.READY, rootGranted = true, hasSecureSettings = true,
            bootModuleActive = true, lsposedConnected = true, systemHookLoaded = true,
        ).also { check(it.capabilities == Capability.entries.toSet()) }
    }

    @Test fun googleConfigSaysWhatIsMissing() = runTest {
        val config = feature("google_config")
        assertEquals(HealthState.HEALTHY, config.diagnose(Phone())?.state)
        assertEquals(HealthState.UNKNOWN, config.diagnose(Phone(missingConfig = null))?.state)
        val open = Phone(missingConfig = listOf("allow-in-power-save"))
        assertEquals("allow-in-power-save", config.diagnose(open)?.detail)
        assertEquals(SupportLevel.POSSIBLE, config.strategies.single().support(open))
        // Permissions cannot be added, so there is nothing to offer.
        val plain = Phone(privileged = false)
        assertEquals(HealthState.WARNING, config.diagnose(plain)?.state)
        assertEquals(SupportLevel.NOT_NEEDED, config.strategies.single().support(plain))
    }

    @Test fun sixGhzIsOfferedOnlyWhereItIsClosed() = runTest {
        val six = feature("system_six_ghz")
        suspend fun seen(state: SixGhz, undone: Set<String> = emptySet()) =
            Phone(env = ALL.copy(sixGhz = state), undone = undone).let { six.diagnose(it)?.state to six.strategies.single().support(it) }
        assertEquals(HealthState.UNSUPPORTED to SupportLevel.UNSUPPORTED, seen(SixGhz.NONE))
        assertEquals(HealthState.WARNING to SupportLevel.POSSIBLE, seen(SixGhz.CONFIG))
        assertEquals(HealthState.WARNING to SupportLevel.VERIFIED, seen(SixGhz.DRIVER))
        assertEquals(HealthState.UNKNOWN to SupportLevel.POSSIBLE, seen(SixGhz.NEEDS_ROOT))
        assertEquals(HealthState.HEALTHY to SupportLevel.NOT_NEEDED, seen(SixGhz.OPEN))
        // Switched off but still open until the restart, so it must be possible to change one's mind.
        assertEquals(HealthState.WARNING to SupportLevel.POSSIBLE, seen(SixGhz.OPEN, setOf("system_six_ghz")))
    }

    @Test fun theCurrentKeyboardIsNeverHidden() = runTest {
        val way = feature("tool_keyboard_hide").strategies.single()
        val phone = Phone(picks = setOf("a.one", "b.two"), values = mapOf(DefaultImeCell to "a.one/.Ime"))
        assertEquals(listOf(Change(ImeEnabledCell("b.two/.Ime"), null)), way.changes(phone))
    }

    @Test fun hidingWorksWithoutLsposed() {
        val shizuku = Phone("coloros", env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY))
        listOf("system_hide_developer", "system_hide_accessibility").forEach {
            assertEquals("watch", StrategySelector.select(feature(it), shizuku)?.id)
            assertEquals("hook", StrategySelector.select(feature(it), Phone("coloros"))?.id)
        }
    }

    @Test fun theBrandsAssistantIsReplacedOnlyWhereThereIsOne() = runTest {
        val feature = feature("google_handover")
        assertEquals(null, StrategySelector.select(feature, Phone("generic")))
        val off = Phone("magicos", assistants = emptyList())
        assertEquals(null, StrategySelector.select(feature, off))
        assertEquals(HealthState.NOT_NEEDED, feature.diagnose(off)?.state)
        assertEquals(R.string.google_handover_off, feature.diagnose(off)?.detailRes)
        val phone = Phone("originos", options = mapOf("google_handover/target" to "com.openai.chatgpt"))
        // The target comes first, so that nothing is closed before it is known what opens instead.
        assertEquals(
            listOf(WatchAppCell(WatchList.ASSISTANT_TARGET, "com.openai.chatgpt"), WatchAppCell(WatchList.ASSISTANT, "com.brand.voice")),
            StrategySelector.select(feature, phone)!!.changes(phone).map { it.cell },
        )
        val without = Phone("originos", installed = { it != Google.APP })
        assertEquals(R.string.google_handover_missing, feature.diagnose(without)?.detailRes)
    }

    @Test fun aMissingAppIsNamedWithItsPageInThePlayStore() = runTest {
        suspend fun asked(id: String, rom: String, pkg: String) = feature(id).diagnose(Phone(rom, installed = { it != pkg }))
        for (rom in listOf("hyperos", "coloros", "magicos")) for (id in listOf("google_assistant", "google_navigation")) {
            assertEquals(Google.APP, asked(id, rom, Google.APP)?.getApp)
        }
        assertEquals(Google.APP, asked("google_power_key", "coloros", Google.APP)?.getApp)
        // Here the key opens the assistant of the user's choice, which need not be Google.
        assertNull(asked("google_power_key", "magicos", Google.APP))
        assertEquals(Google.TTS, asked("google_tts", "generic", Google.TTS)?.getApp)
        assertEquals("com.google.android.inputmethod.latin", asked("tool_keyboard", "generic", "com.google.android.inputmethod.latin")?.getApp)
        assertEquals("moe.shizuku.privileged.api", asked("system_shizuku", "generic", "moe.shizuku.privileged.api")?.getApp)
        val copilot = Phone("coloros", installed = { it != "com.microsoft.copilot" }, options = mapOf("google_handover/target" to "com.microsoft.copilot"))
        assertEquals(R.string.google_handover_missing, feature("google_handover").diagnose(copilot)?.detailRes)
        assertNull(feature("google_handover").diagnose(copilot)?.getApp)
        // The brand's assistant would be closed and nothing opened instead.
        assertEquals(true, feature("google_handover").diagnose(copilot)?.blocks)
    }

    @Test fun theBrandsAssistantIsSwitchedOffOnlyWhereTheSystemAllowsIt() = runTest {
        val feature = feature("google_brand_off")
        assertEquals(HealthState.UNSUPPORTED, feature.diagnose(Phone(present = emptyList()))?.state)
        assertNull(StrategySelector.select(feature, Phone(present = emptyList())))
        val shizuku = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY)
        assertEquals("shell", StrategySelector.select(feature, Phone("coloros", env = shizuku))?.id)
        // HyperOS refuses it to Shizuku.
        assertNull(StrategySelector.select(feature, Phone("hyperos", env = shizuku)))
        assertEquals("root", StrategySelector.locked(feature, Phone("hyperos", env = shizuku))?.id)
        assertEquals("root", StrategySelector.select(feature, Phone("hyperos"))?.id)
        // Once it is off it is no longer among those that are on, which must not empty the list of what was changed.
        val off = Phone("coloros", assistants = emptyList())
        assertEquals(listOf(PackageStateCell("com.brand.voice") to "disabled"), feature.strategies.first().changes(off).map { it.cell to it.target })
        val current = mapOf<Cell, String?>(secure("voice_interaction_service") to "com.brand.voice/.Assistant")
        assertEquals(R.string.google_brand_off_current, feature.diagnose(Phone("coloros", values = current))?.detailRes)
        assertNull(feature.diagnose(Phone("coloros", assistants = emptyList(), values = current)))
    }

    @Test fun onlyTheTriedVersionCountsAsConfirmed() {
        val way = feature("google_power_key").strategies.first()
        assertEquals(SupportLevel.VERIFIED, way.support(Phone("magicos", version = "MagicOS_11.0.0")))
        assertEquals(SupportLevel.POSSIBLE, way.support(Phone("magicos", version = "MagicOS_10.0.0")))
        assertEquals(SupportLevel.VERIFIED, way.support(Phone("hyperos", RomRegion.CHINA, version = "OS4.0.0.15.XHPCNXM")))
        assertEquals(SupportLevel.POSSIBLE, way.support(Phone("hyperos", RomRegion.CHINA, version = "OS3.0.2.0.XHPCNXM")))
        assertEquals(SupportLevel.POSSIBLE, way.support(Phone("hyperos", RomRegion.GLOBAL, version = "OS4.0.0.15.XHPMIXM")))
    }

    @Test fun anEmptySimSlotIsLeftOut() {
        assertEquals("IWLAN", networkTypes("IWLAN,Unknown"))
        assertEquals("LTE, NR", networkTypes("LTE, NR"))
        assertEquals("", networkTypes("Unknown,Unknown"))
    }
}
