// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemFactsTest {
    @Test fun keepsNumbersOfTheScreenAndNoTitles() {
        val text = """
            Display: mDisplayId=0
              init=1280x2772 520dpi mMinSizeOfResizeableTaskDp=200 cur=2772x1280 app=2772x1280
              mCurrentFocus=Window{12ab u0 com.bank.secret/com.bank.secret.Main}
              mCurrentRotation=ROTATION_90
                InsetsSource id=c6770001 type=navigationBars frame=[0,1215][2772,1280] visible=true flags=
                InsetsSource id=c6770001 type=navigationBars frame=[0,1215][2772,1280] visible=true flags=
        """
        val facts = SystemFacts.screen(text)
        assertEquals(
            listOf("init=1280x2772 520dpi", "cur=2772x1280", "mCurrentRotation=ROTATION_90", "type=navigationBars frame=[0,1215][2772,1280] visible=true"), facts,
        )
        assertFalse(facts.any { "bank" in it })
    }

    @Test fun tellsHowThePanelIsBuiltIn() {
        val text = "  Viewport INTERNAL: displayId=0, uniqueId=local:4630946213010294403, port=131, orientation=1, " +
            "logicalFrame=[0, 0, 2400, 1600], physicalFrame=[0, 0, 1600, 2400], deviceSize=[1600, 2400], isActive=[1]"
        assertEquals(
            listOf("displayId=0 orientation=1 logicalFrame=[0, 0, 2400, 1600] physicalFrame=[0, 0, 1600, 2400] deviceSize=[1600, 2400] isActive=[1]"),
            SystemFacts.viewports("$text\n$text"),
        )
    }

    @Test fun listsSettingsOfLongPressesWithoutAccountsOrApps() {
        val text = """
            vivo_jovi_power_wakeup_switch=1
            navigation_mode=2
            long_press_home_key=launch_google_search
            long_press_target=com.vivo.agent/.Main
            assistant=com.someone.app/.Main
            gesture_note=Call me at home
            miui_sync_state_changed_assistant_307632510=1
            gesture.com.bank.secret=1
            screen_brightness=80
        """.trimIndent()
        assertEquals(
            listOf(
                "vivo_jovi_power_wakeup_switch=1", "navigation_mode=2", "long_press_home_key=launch_google_search", "long_press_target=com.vivo.agent/.Main",
                "assistant=(not shown)", "gesture_note=(not shown)",
            ),
            SystemFacts.pressSettings(text),
        )
        assertEquals(emptyList<String>(), SystemFacts.pressSettings(""))
    }

    /** Lines of ColorOS 16. */
    @Test fun tellsWhetherTheAssistantIsConnected() {
        val text = """
            mBound=true mService=android.service.voice.IVoiceInteractionService${'$'}Stub${'$'}Proxy@376149f
              mShown=true
        """
        assertEquals("mBound=true mService=IVoiceInteractionService\$Stub\$Proxy mShown=true", SystemFacts.assistant(text))
        assertEquals("nothing known", SystemFacts.assistant(""))
    }

    @Test fun looksForTheWindowOfTheAssistant() {
        fun window(type: String, visible: Boolean, owner: String = "com.example") =
            "  Window #1 Window{1 u0 x}:\n    mOwnerUid=10001 package=$owner appop=NONE\n    mAttrs={ty=$type fmt=TRANSLUCENT}\n    isVisible=$visible\n"
        val google = "com.google.android.googlequicksearchbox"
        assertEquals("none", SystemFacts.assistantWindow(window("BASE_APPLICATION", true)))
        assertEquals("VOICE_INTERACTION hidden", SystemFacts.assistantWindow(window("VOICE_INTERACTION", false) + window("BASE_APPLICATION", true)))
        // Circle to Search on ColorOS 16.
        assertEquals("BASE_APPLICATION visible", SystemFacts.assistantWindow(window("BASE_APPLICATION", false) + window("BASE_APPLICATION", true, google)))
    }

    @Test fun tellsAPanelFromAnOrdinaryPage() {
        fun window(pkg: String, visible: Boolean, type: String = "STATUS_BAR_SUB_PANEL") = """
            |  Window #1 Window{437d8c8 u0 voice_assist_root}:
            |    mOwnerUid=10154 showForAllUsers=false package=$pkg appop=NONE
            |    mAttrs={(0,0)(1280x2772) pkg = $pkg ty=$type fmt=TRANSPARENT
            |    isVisible=$visible
            |""".trimMargin()
        val xiaoAi = "com.miui.voiceassist"
        assertTrue(SystemFacts.hasPanel(window("com.miui.home", true) + window(xiaoAi, true), xiaoAi))
        assertFalse(SystemFacts.hasPanel(window("com.miui.home", true) + window(xiaoAi, false), xiaoAi))
        assertFalse(SystemFacts.hasPanel(window("${xiaoAi}overlay", true), xiaoAi))
        assertFalse(SystemFacts.hasPanel(window(xiaoAi, true, "BASE_APPLICATION"), xiaoAi))
    }

    @Test fun leavesOutTheNamesOfPens() {
        val text = """
            add device 1: /dev/input/event4
              name:     "Somebody's pen"
                ABS_MT_POSITION_X     : value 0, min 0, max 1599, fuzz 0
                ABS_MT_POSITION_Y     : value 0, min 0, max 2399, fuzz 0
              input props:
                INPUT_PROP_DIRECT
        """
        assertEquals(listOf("/dev/input/event4 1599 x 2399"), SystemFacts.touchscreens(text))
    }

    @Test fun onlyTheStartOfOurOwnProcessIsReported() {
        val log = """
            E/ShizukuServiceStarter( 4321): unable to start service com.kizakiworks.dejima/com.kizakiworks.dejima.privilege.ShizukuUserService
            E/ShizukuServiceStarter( 4321): java.lang.NullPointerException
            E/ShizukuServiceStarter( 8765): unable to start service com.example.other/.Service
            W/ActivityManager( 1500): Unable to launch app moe.shizuku.privileged.api for provider
            I/Chat    ( 2222): hello
        """.trimIndent()
        assertEquals(listOf("4321", "4321", "1500"), SystemFacts.serviceStart(log, "com.kizakiworks.dejima").map { Regex("""\d{4}""").find(it)!!.value })
    }
}
