// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import kotlin.math.abs

/**
 * A touchscreen and the largest numbers it reports.
 * @param hasSlots whether it numbers the fingers and tells when one leaves. Those of HONOR do not.
 */
internal data class TouchScreen(val path: String, val maxX: Int, val maxY: Int, val hasSlots: Boolean = true) {
    override fun toString() = "$path $maxX x $maxY" + if (hasSlots) "" else " without slots"

    companion object {
        private val AXIS = Regex("""ABS_MT_POSITION_([XY])\s.*\bmax (\d+)""")

        /** @param text what "getevent -lp" prints. A touchpad is no screen: it lacks the "direct" mark. */
        fun parse(text: String): List<TouchScreen> = text.split("add device ").drop(1).mapNotNull { device ->
            val path = device.lineSequence().first().substringAfter(": ", "").trim()
            val max = AXIS.findAll(device).associate { it.groupValues[1] to it.groupValues[2].toInt() }
            if (!path.startsWith("/dev/input/") || "INPUT_PROP_DIRECT" !in device) return@mapNotNull null
            TouchScreen(
                path, max["X"]?.takeIf { it > 0 } ?: return@mapNotNull null, max["Y"]?.takeIf { it > 0 } ?: return@mapNotNull null,
                hasSlots = "ABS_MT_SLOT" in device,
            )
        }
    }
}

/**
 * Follows the fingers on one touchscreen and tells when a single one rests at the edge. Positions run from 0 to 1.
 * This is for systems whose navigation bar calls nobody but the brand's assistant and leaves no trace when held.
 */
internal class RestingFinger(
    private val screen: TouchScreen,
    /** Told a little after the finger came down, when it is not certain yet that it stays. */
    private val onTouch: ((Float, Float) -> Unit)? = null,
    private val onHeld: (Float, Float) -> Unit = { _, _ -> },
) : InputListener {
    // A screen does not repeat a number that stayed the same, not even for the next finger.
    private val xs = arrayOfNulls<Int>(SLOTS)
    private val ys = arrayOfNulls<Int>(SLOTS)
    private val down = BooleanArray(SLOTS)
    private var slot = 0
    private var start: Pair<Float, Float>? = null
    private var since = 0L
    private var touchTold = false
    private var spoiled = false

    override fun onEvent(type: Int, code: Int, value: Int, nowMs: Long) {
        if (screen.hasSlots) onSlotEvent(type, code, value, nowMs) else onPlainEvent(type, code, value, nowMs)
    }

    /** Without slots every report lists all fingers that are down, one after the other. None listed means none down. */
    private fun onPlainEvent(type: Int, code: Int, value: Int, nowMs: Long) {
        when {
            type == EV_ABS && slot < SLOTS -> when (code) {
                X -> xs[slot] = value
                Y -> ys[slot] = value
            }
            type == EV_SYN && code == SYN_MT_REPORT -> if (slot < SLOTS && xs[slot] != null && ys[slot] != null) down[slot++] = true
            type == EV_SYN && code == SYN_DROPPED -> {
                forget()
                start = null
                spoiled = true
            }
            type == EV_SYN && code == SYN_REPORT -> {
                onFrame(nowMs)
                forget()
            }
        }
    }

    private fun forget() {
        xs.fill(null)
        ys.fill(null)
        down.fill(false)
        slot = 0
    }

    private fun onSlotEvent(type: Int, code: Int, value: Int, nowMs: Long) {
        when {
            type == EV_ABS && code == SLOT -> slot = value
            type == EV_ABS && slot in 0 until SLOTS -> when (code) {
                X -> xs[slot] = value
                Y -> ys[slot] = value
                TRACKING_ID -> down[slot] = value != -1
            }
            type == EV_SYN && code == SYN_DROPPED -> {
                down.fill(false)
                start = null
                spoiled = true
            }
            type == EV_SYN && code == SYN_REPORT -> onFrame(nowMs)
        }
    }

    private fun onFrame(nowMs: Long) {
        val fingers = down.indices.filter { down[it] }
        if (fingers.isEmpty()) {
            start = null
            spoiled = false
            return
        }
        if (spoiled) return
        val finger = fingers.first()
        val at = xs[finger]?.let { x -> ys[finger]?.let { y -> x.toFloat() / screen.maxX to y.toFloat() / screen.maxY } }
        val from = start
        when {
            fingers.size > 1 || at == null -> spoil()
            from == null -> if (isAtEdge(at)) { start = at; since = nowMs; touchTold = onTouch == null } else spoil()
            abs(at.first - from.first) > SLACK_X || abs(at.second - from.second) > SLACK_Y -> spoil()
        }
    }

    /** Nothing counts until every finger has left the screen. */
    private fun spoil() {
        start = null
        spoiled = true
    }

    override fun remaining(nowMs: Long): Long? = start?.let { (since + (if (touchTold) HOLD_MS else TOUCH_MS) - nowMs).coerceAtLeast(0) }

    /** Where the finger rests. Told once for each touch. */
    fun held(nowMs: Long): Pair<Float, Float>? = start?.takeIf { nowMs - since >= HOLD_MS }?.also { spoil() }

    override fun onTime(nowMs: Long) {
        start?.takeIf { !touchTold && nowMs - since >= TOUCH_MS }?.let { (x, y) ->
            touchTold = true
            onTouch?.invoke(x, y)
        }
        held(nowMs)?.let { (x, y) -> onHeld(x, y) }
    }

    companion object {
        const val EV_SYN = 0
        const val EV_ABS = 3
        const val SYN_REPORT = 0
        const val SYN_MT_REPORT = 2
        const val SYN_DROPPED = 3
        const val SLOT = 0x2f
        const val X = 0x35
        const val Y = 0x36
        const val TRACKING_ID = 0x39
        const val HOLD_MS = 450L
        const val TOUCH_MS = 80L
        private const val SLOTS = 16
        // Turned sideways, some phones leave room for the camera next to the buttons.
        private const val EDGE = .1f
        private const val SLACK_X = .025f
        private const val SLACK_Y = .0125f

        private fun isAtEdge(at: Pair<Float, Float>) = minOf(at.first, at.second, 1 - at.first, 1 - at.second) < EDGE
    }
}

/** Where the navigation bar is right now. */
internal data class NavigationBar(
    val width: Int, val height: Int, val rotation: Int,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
) {
    /**
     * @param x and [y] from 0 to 1, as the touchscreen reports them, whichever way the phone is held
     * @param home where along the bar the home button is, or null for the bar of gesture navigation
     */
    fun isHeldAt(x: Float, y: Float, home: Float? = null): Boolean {
        val (across, along) = when (rotation) {
            90 -> y to 1 - x
            180 -> 1 - x to 1 - y
            270 -> 1 - y to x
            else -> x to y
        }
        val atX = across * width
        val atY = along * height
        if (atX < left || atX > right || atY < top || atY > bottom) return false
        // With buttons, the bar stays at the short end of a phone that is turned, and its left becomes the bottom.
        val part = if (bottom - top > right - left) (bottom - atY) / (bottom - top) else (atX - left) / (right - left)
        return abs(part - (home ?: MIDDLE)) <= if (home == null) BAR_REACH else BUTTON_REACH
    }

    companion object {
        private const val MIDDLE = .5f

        /** The bar itself is short and in the middle. */
        private const val BAR_REACH = .2f

        /** Half of the way to the next button at most. */
        private const val BUTTON_REACH = .085f
        private val DISPLAY = Regex("""(?m)^\s*Display: mDisplayId=(\d+)""")
        private val SIZE = Regex("""\bcur=(\d+)x(\d+)""")
        private val ROTATION = Regex("""\bmRotation=([0-3]) mDeferredRotationPauseCount""")

        /** What the motion sensor says, which is not the same while the picture is locked. */
        private val SENSOR_ROTATION = Regex("""mCurrentRotation=ROTATION_(\d+)""")

        /** Android 13 and older have another name for it. */
        const val TYPE = "type=(?:navigationBars|ITYPE_NAVIGATION_BAR)"
        private val BAR = Regex(TYPE + """ frame=\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)] visible=(\w+)""")

        private val KEYBOARD = Regex("""type=(?:ime|ITYPE_IME) frame=\S+ visible=true""")
        private val STATUS_BAR = Regex("""type=(?:statusBars|ITYPE_STATUS_BAR) frame=\S+ visible=true""")

        /** Of the longer edge. About as much as the line takes on the phones that were looked at. */
        private const val STRIP = .022f

        /**
         * @param text what "dumpsys window displays" prints
         * @return null while an app hides the bar or the phone is locked. Where the user has hidden the line for
         * gestures for good, the place it would have.
         */
        fun parse(text: String): NavigationBar? = parseDisplay(builtIn(text))

        /** While the screen is being recorded there is a second display, and it can come first. */
        private fun builtIn(text: String): String {
            val starts = DISPLAY.findAll(text).toList()
            val own = starts.indexOfFirst { it.groupValues[1] == "0" }
            if (own < 0) return text
            return text.substring(starts[own].range.first, starts.getOrNull(own + 1)?.range?.first ?: text.length)
        }

        private fun rotation(text: String): Int =
            ROTATION.find(text)?.let { it.groupValues[1].toInt() * 90 } ?: SENSOR_ROTATION.find(text)?.groupValues?.get(1)?.toInt() ?: 0

        private fun parseDisplay(text: String): NavigationBar? {
            if ("isKeyguardShowing=true" in text || "mAwake=false" in text) return null
            val size = SIZE.find(text) ?: return null
            val (width, height) = size.destructured.toList().map(String::toInt)
            val bar = BAR.find(text)
            val (left, top, right, bottom) = bar?.groupValues?.drop(1)?.take(4)?.map(String::toInt) ?: listOf(0, 0, 0, 0)
            if (bottom > top) return NavigationBar(width, height, rotation(text), left, top, right, bottom).takeIf { bar?.groupValues?.get(5) == "true" }
            // In a game or a film the status bar is gone as well, and a keyboard has its own keys down there.
            if (!STATUS_BAR.containsMatchIn(text) || KEYBOARD.containsMatchIn(text)) return null
            return NavigationBar(width, height, rotation(text), 0, height - (maxOf(width, height) * STRIP).toInt(), width, height)
        }
    }
}
