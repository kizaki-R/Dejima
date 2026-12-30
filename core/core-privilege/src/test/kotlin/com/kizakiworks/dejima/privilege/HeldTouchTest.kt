// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.privilege.RestingFinger.Companion.EV_ABS
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.EV_SYN
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.SLOT
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.SYN_DROPPED
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.SYN_MT_REPORT
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.TRACKING_ID
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.X
import com.kizakiworks.dejima.privilege.RestingFinger.Companion.Y
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeldTouchTest {
    private val finger = RestingFinger(TouchScreen("/dev/input/event7", 1000, 2000))

    private fun touch(at: Long, x: Int? = null, y: Int? = null, id: Int? = null, slot: Int = 0) {
        finger.onEvent(EV_ABS, SLOT, slot, at)
        id?.let { finger.onEvent(EV_ABS, TRACKING_ID, it, at) }
        x?.let { finger.onEvent(EV_ABS, X, it, at) }
        y?.let { finger.onEvent(EV_ABS, Y, it, at) }
        finger.onEvent(EV_SYN, 0, 0, at)
    }

    @Test fun aRestingFingerIsToldOnce() {
        assertNull(finger.remaining(0))
        touch(0, 500, 1980, id = 7)
        touch(100, 505)
        assertEquals(350L, finger.remaining(100))
        assertNull(finger.held(449))
        assertEquals(.5f to .99f, finger.held(450))
        assertNull(finger.held(900))
        assertNull(finger.remaining(900))
    }

    @Test fun aTouchIsToldEarlyAndOnce() {
        val told = mutableListOf<String>()
        val early = RestingFinger(TouchScreen("/dev/input/event7", 1000, 2000), { _, _ -> told += "touch" }) { _, _ -> told += "held" }
        early.onEvent(EV_ABS, TRACKING_ID, 7, 0)
        early.onEvent(EV_ABS, X, 500, 0)
        early.onEvent(EV_ABS, Y, 1980, 0)
        early.onEvent(EV_SYN, 0, 0, 0)
        assertEquals(80L, early.remaining(0))
        listOf(79L, 80L, 200L).forEach(early::onTime)
        assertEquals(listOf("touch"), told)
        assertEquals(250L, early.remaining(200))
        listOf(450L, 900L).forEach(early::onTime)
        assertEquals(listOf("touch", "held"), told)
    }

    /** What the touchscreens of HONOR phones report. */
    @Test fun screensWithoutSlotsListEveryFingerEachTime() {
        val plain = RestingFinger(TouchScreen("/dev/input/event8", 1000, 2000, hasSlots = false))
        fun report(at: Long, vararg fingers: Pair<Int, Int>) {
            fingers.forEach { (x, y) ->
                plain.onEvent(EV_ABS, TRACKING_ID, 0, at)
                plain.onEvent(EV_ABS, X, x, at)
                plain.onEvent(EV_ABS, Y, y, at)
                plain.onEvent(EV_SYN, SYN_MT_REPORT, 0, at)
            }
            if (fingers.isEmpty()) plain.onEvent(EV_SYN, SYN_MT_REPORT, 0, at)
            plain.onEvent(EV_SYN, 0, 0, at)
        }
        // A tap, which ends.
        report(0, 500 to 1980)
        report(50)
        assertNull(plain.remaining(60))
        assertNull(plain.held(600))
        // Held, and again after that.
        listOf(1_000L, 3_000L).forEach { at ->
            report(at, 500 to 1980)
            report(at + 100, 505 to 1982)
            assertEquals(.5f to .99f, plain.held(at + 450))
            assertNull(plain.held(at + 900))
            report(at + 1_000)
        }
        // A second finger.
        report(5_000, 500 to 1980)
        report(5_100, 500 to 1980, 100 to 100)
        report(5_200, 500 to 1980)
        assertNull(plain.held(5_600))
        report(5_700)
        report(6_000, 500 to 1980)
        assertNotNull(plain.held(6_450))
    }

    @Test fun knowsWhichScreensHaveSlots() {
        fun device(slot: String) = """
            add device 1: /dev/input/event8
              events:
                ABS (0003): $slot
                            ABS_MT_POSITION_X     : value 0, min 0, max 10175, fuzz 0, flat 0, resolution 0
                            ABS_MT_POSITION_Y     : value 0, min 0, max 22399, fuzz 0, flat 0, resolution 0
              input props:
                INPUT_PROP_DIRECT
        """.trimIndent()
        assertTrue(TouchScreen.parse(device("ABS_MT_SLOT           : value 0, min 0, max 9")).single().hasSlots)
        val honor = TouchScreen.parse(device("ABS_X                 : value 0, min 0, max 1271")).single()
        assertFalse(honor.hasSlots)
        assertEquals("/dev/input/event8 10175 x 22399 without slots", honor.toString())
    }

    @Test fun theNextTouchMayLeaveOutWhatStayedTheSame() {
        touch(0, 500, 1980, id = 7)
        touch(50, id = -1)
        assertNull(finger.remaining(60))
        touch(1_000, id = 8)
        assertNotNull(finger.held(1_450))
    }

    @Test fun swipesSecondFingersAndTheMiddleOfTheScreenDoNotCount() {
        touch(0, 500, 1980, id = 7)
        touch(100, y = 1900)
        touch(120, y = 1980)
        assertNull(finger.held(600))
        touch(700, id = -1)

        touch(1_000, 500, 1980, id = 8)
        touch(1_100, 100, 100, id = 9, slot = 1)
        touch(1_200, id = -1, slot = 1)
        assertNull(finger.held(1_600))
        touch(1_700, id = -1)

        touch(2_000, 500, 1000, id = 10)
        touch(2_100, y = 1980)
        assertNull(finger.held(3_000))
    }

    @Test fun lostEventsSpoilTheTouch() {
        touch(0, 500, 1980, id = 7)
        finger.onEvent(EV_SYN, SYN_DROPPED, 0, 100)
        assertNull(finger.held(600))
    }

    @Test fun findsTouchscreensOnly() {
        val text = """
            add device 1: /dev/input/event7
              name:     "goodix_ts"
                            ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                            ABS_MT_POSITION_X     : value 0, min 0, max 127999, fuzz 0, flat 0, resolution 0
                            ABS_MT_POSITION_Y     : value 0, min 0, max 277199, fuzz 0, flat 0, resolution 0
              input props:
                INPUT_PROP_DIRECT
            add device 2: /dev/input/event5
              name:     "touchpad"
                            ABS_MT_POSITION_X     : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0
                            ABS_MT_POSITION_Y     : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0
              input props:
                INPUT_PROP_POINTER
            add device 3: /dev/input/event0
              name:     "gpio-keys"
        """.trimIndent()
        assertEquals(listOf(TouchScreen("/dev/input/event7", 127999, 277199)), TouchScreen.parse(text))
    }

    /** Lines of HyperOS 4. */
    private fun dump(size: String = "1280x2772", rotation: Int = 0, frame: String = "[0,2707][1280,2772]", visible: Boolean = true, locked: Boolean = false) = """
        init=1280x2772 520dpi mMinSizeOfResizeableTaskDp=200 cur=$size app=$size
        mAwake=true mScreenOnEarly=true
        isKeyguardShowing=$locked
        mCurrentRotation=ROTATION_$rotation
        InsetsSource id=c6770001 type=navigationBars frame=$frame visible=$visible flags=SUPPRESS_SCRIM sideHint=BOTTOM
    """

    @Test fun onlyTheMiddleOfTheBarCounts() {
        val bar = NavigationBar.parse(dump())!!
        assertTrue(bar.isHeldAt(.5f, .99f))
        assertFalse(bar.isHeldAt(.5f, .96f))
        assertFalse(bar.isHeldAt(.1f, .99f))
        assertFalse(bar.isHeldAt(.5f, .01f))
    }

    /** The same phone with the line for gestures switched off, which leaves no bar at all. */
    private fun withoutLine(size: String = "1280x2772", rotation: Int = 0, statusBar: Boolean = true, keyboard: Boolean = false) = """
        init=1280x2772 520dpi mMinSizeOfResizeableTaskDp=200 cur=$size app=$size
        mAwake=true mScreenOnEarly=true
        isKeyguardShowing=false
        mCurrentRotation=ROTATION_$rotation
        InsetsSource id=3 type=ime frame=[0,1700][1280,2772] visible=$keyboard flags= sideHint=BOTTOM
        InsetsSource id=83f10000 type=statusBars frame=[0,0][1280,152] visible=$statusBar flags= sideHint=TOP
    """

    @Test fun aLineTheUserHasHiddenKeepsItsPlace() {
        val bar = NavigationBar.parse(withoutLine())!!
        assertTrue(bar.isHeldAt(.5f, .99f))
        assertFalse(bar.isHeldAt(.5f, .96f))
        assertFalse(bar.isHeldAt(.1f, .99f))
        assertTrue(NavigationBar.parse(withoutLine("2772x1280", 90))!!.isHeldAt(.01f, .5f))
        assertNull(NavigationBar.parse(withoutLine(statusBar = false)))
        assertNull(NavigationBar.parse(withoutLine(keyboard = true)))
        assertNull(NavigationBar.parse(dump(visible = false) + "InsetsSource id=1 type=statusBars frame=[0,0][1280,152] visible=true"))
    }

    @Test fun followsTheWayThePhoneIsHeld() {
        val wide = "[0,1215][2772,1280]"
        val left = NavigationBar.parse(dump("2772x1280", 90, wide))!!
        assertTrue(left.isHeldAt(.01f, .5f))
        assertFalse(left.isHeldAt(.5f, .99f))
        val right = NavigationBar.parse(dump("2772x1280", 270, wide))!!
        assertTrue(right.isHeldAt(.99f, .5f))
        assertTrue(NavigationBar.parse(dump(rotation = 180))!!.isHeldAt(.5f, .01f))
    }

    /** Lines of MagicOS 11 with button navigation. */
    private fun buttons(size: String = "1440x3104", rotation: Int = 0, frame: String = "[0,2956][1440,3104]") = """
          Display: mDisplayId=0 (organized)
            init=1440x3104 600dpi mMinSizeOfResizeableTaskDp=220 cur=$size app=$size rng=1440x1440-3104x3104
            mAwake=true mScreenOnEarly=true mScreenOnFully=true
            isKeyguardShowing=false
            mRotation=$rotation mDeferredRotationPauseCount=0
              mCurrentRotation=ROTATION_270
                InsetsSource id=fd950001 type=navigationBars frame=$frame visible=true flags= sideHint=BOTTOM
    """

    @Test fun aRecordingAddsADisplayThatDoesNotCount() {
        val second = """
          Display: mDisplayId=2 (organized)
            init=1080x2414 420dpi mMinSizeOfResizeableTaskDp=220 cur=1080x2414 app=1080x2414 rng=1080x1080-2414x2414
            mAwake=true mScreenOnEarly=true mScreenOnFully=true
            isKeyguardShowing=false
            mRotation=1 mDeferredRotationPauseCount=0
        """
        val alone = NavigationBar.parse(buttons())!!
        assertEquals(1440 to 3104, alone.width to alone.height)
        assertEquals(alone, NavigationBar.parse(second + buttons()))
        assertEquals(alone, NavigationBar.parse(buttons() + second))
    }

    @Test fun thePictureCountsAndNotTheMotionSensor() {
        assertEquals(0, NavigationBar.parse(buttons())!!.rotation)
    }

    @Test fun findsTheHomeButton() {
        val middle = HonorNavigation.homeButton("100")!!
        val second = HonorNavigation.homeButton("103\n")!!
        assertNull(HonorNavigation.homeButton("105"))
        assertNull(HonorNavigation.homeButton(null))
        val bar = NavigationBar.parse(buttons())!!
        assertTrue(bar.isHeldAt(.5f, .975f, middle))
        listOf(.291f, .708f).forEach { assertFalse(bar.isHeldAt(it, .975f, middle)) }
        assertTrue(bar.isHeldAt(.414f, .975f, second))
        listOf(.243f, .584f, .756f).forEach { assertFalse(bar.isHeldAt(it, .975f, second)) }
        assertFalse(bar.isHeldAt(.5f, .9f, middle))
    }

    /** Turned, the buttons are on the right. The frames come from the phone. */
    @Test fun findsTheHomeButtonOfATurnedPhone() {
        val left = NavigationBar.parse(buttons("3104x1440", 1, "[2956,0][3104,1440]"))!!
        val right = NavigationBar.parse(buttons("3104x1440", 3, "[2806,0][3104,1440]"))!!
        // The short end of the phone where the charger goes is on the right one time and on the left the other time.
        assertTrue(left.isHeldAt(.5f, .975f, .5f))
        assertFalse(left.isHeldAt(.291f, .975f, .5f))
        assertTrue(left.isHeldAt(.414f, .975f, .414f))
        assertTrue(right.isHeldAt(.5f, .072f, .5f))
        assertFalse(right.isHeldAt(.5f, .975f, .5f))
        assertFalse(right.isHeldAt(.708f, .072f, .5f))
    }

    /** Lines of Android 13. */
    @Test fun knowsTheOlderNameOfTheBar() {
        fun old(visible: Boolean) = """
            init=1080x2400 420dpi mMinSizeOfResizeableTaskDp=220 cur=1080x2400 app=1080x2146 rng=1080x1017-2146x2146
            mAwake=true mScreenOnEarly=true mScreenOnFully=true
            isKeyguardShowing=false
              mCurrentRotation=ROTATION_0
                InsetsSource type=ITYPE_STATUS_BAR frame=[0,0][1080,128] visible=true insetsRoundedCornerFrame=false
                InsetsSource type=ITYPE_NAVIGATION_BAR frame=[0,2274][1080,2400] visible=$visible insetsRoundedCornerFrame=false
                InsetsSource type=ITYPE_BOTTOM_TAPPABLE_ELEMENT frame=[0,2274][1080,2400] visible=true insetsRoundedCornerFrame=false
        """
        val bar = NavigationBar.parse(old(visible = true))!!
        assertTrue(bar.isHeldAt(.529f, .961f))
        assertFalse(bar.isHeldAt(.5f, .5f))
        assertNull(NavigationBar.parse(old(visible = false)))
        assertTrue("type=ITYPE_NAVIGATION_BAR frame=[0,2274][1080,2400] visible=true" in SystemFacts.screen(old(visible = true)))
    }

    @Test fun aHiddenBarOrALockedPhoneDoesNotCount() {
        assertNull(NavigationBar.parse(dump(visible = false)))
        assertNull(NavigationBar.parse(dump(locked = true)))
        assertNull(NavigationBar.parse(""))
    }
}
