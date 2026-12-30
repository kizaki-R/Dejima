// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

/**
 * Tells when the power key itself is held, whatever the system makes of it. ColorOS 17 does not write the line that
 * version 16 does, and once its own assistant is turned off nothing else shows that the key was held.
 */
internal class HeldPowerKey(private val holdMs: Long = HOLD_MS, private val onHeld: () -> Unit) : InputListener {
    private val volume = mutableSetOf<Int>()
    private var since: Long? = null

    /** Qualcomm phones report the one key through several devices, some of them only after it was held for a while. */
    private var pressed = false

    override fun onEvent(type: Int, code: Int, value: Int, nowMs: Long) {
        when {
            type == EV_SYN && code == SYN_DROPPED -> {
                volume.clear()
                pressed = false
                since = null
            }
            type != EV_KEY -> Unit
            code == POWER && value == DOWN -> {
                if (!pressed) since = nowMs.takeIf { volume.isEmpty() }
                pressed = true
            }
            code == POWER && value == UP -> {
                pressed = false
                since = null
            }
            // Together they take a screenshot or restart the phone.
            code in VOLUME && value == DOWN -> {
                volume += code
                since = null
            }
            code in VOLUME && value == UP -> volume -= code
        }
    }

    override fun remaining(nowMs: Long): Long? = since?.let { (it + holdMs - nowMs).coerceAtLeast(0) }

    override fun onTime(nowMs: Long) {
        if (nowMs - (since ?: return) < holdMs) return
        // Told once for each press.
        since = null
        onHeld()
    }

    companion object {
        const val EV_SYN = 0
        const val EV_KEY = 1
        const val SYN_DROPPED = 3
        const val UP = 0
        const val DOWN = 1
        const val POWER = 116
        const val VOLUME_DOWN = 114
        const val VOLUME_UP = 115
        private val VOLUME = setOf(VOLUME_DOWN, VOLUME_UP)

        /** A little longer than the system waits, so that its own assistant has been called by then and can be ended. */
        const val HOLD_MS = 650L

        /** Where the system does nothing by itself, there is nobody to wait for. */
        const val QUIET_HOLD_MS = 450L
        private val KEY = Regex("""\bKEY_(POWER|VOLUMEDOWN|VOLUMEUP)\b""")

        /** @param text what "getevent -lp" prints. @return the devices with the power key or a volume key, or none without a power key */
        fun devices(text: String): List<String> {
            val found = text.split("add device ").drop(1).mapNotNull { device ->
                val path = device.lineSequence().first().substringAfter(": ", "").trim()
                val keys = KEY.findAll(device).map { it.groupValues[1] }.toSet()
                (path to keys).takeIf { path.startsWith("/dev/input/") && keys.isNotEmpty() }
            }
            return if (found.any { "POWER" in it.second }) found.map { it.first } else emptyList()
        }
    }
}
