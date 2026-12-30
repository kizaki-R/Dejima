// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

/**
 * Some systems open the default assistant themselves when the home button is held, even with
 * "assist_long_press_home_enabled" switched off: the navigation bar then leaves the press to the system, which follows
 * a value that is built in. It would cover Circle to Search. With nobody named as the default assistant for that
 * moment there is nothing to open, while the assistant that is running still answers Dejima.
 *
 * The name is put back right after. Leaving it out for good would be undone by the system with every update of the
 * Google app, and other apps would no longer find an assistant.
 */
internal class AssistantPause(
    private val settings: TraceSettings,
    /** Takes the name away if it is Google's and tells what it was. In one step, because there is no time for more. */
    private val take: () -> String?,
    private val wait: (Long) -> Unit = Thread::sleep,
) {
    @Volatile private var original: String? = null

    /** Whether there are buttons and Google is the assistant, as far as known. Being wrong once does no harm. */
    @Volatile private var ready = false

    /** Returns once the name is back. @return whether there was anything to do */
    @Synchronized
    fun hold(): Boolean {
        val before = if (ready) take() else null
        if (before != null) {
            original = before
            try {
                wait(PAUSE_MS)
            } finally {
                restore()
            }
        }
        refresh()
        return before != null
    }

    private fun refresh() {
        ready = settings.read(BUTTONS) == "0" && settings.read(RUNNING)?.startsWith(GOOGLE) == true
    }

    /** For the end of this process. Does not wait for [hold]. */
    fun restore() {
        val before = original ?: return
        // Somebody else may have chosen another one in the meantime.
        if (settings.read(DEFAULT).isNullOrEmpty()) settings.write(DEFAULT, before)
        original = null
    }

    /** Puts back what an earlier process could not, because it was ended in between. */
    @Synchronized
    fun prepare() {
        refresh()
        val running = settings.read(RUNNING)?.takeIf { it.startsWith(GOOGLE) } ?: return
        if (settings.read(DEFAULT) == "") settings.write(DEFAULT, running)
    }

    companion object {
        const val DEFAULT = "secure/assistant"
        const val RUNNING = "secure/voice_interaction_service"
        const val BUTTONS = "secure/navigation_mode"
        private const val GOOGLE = "com.google.android.googlequicksearchbox/"

        val TAKE = listOf(
            "sh", "-c",
            "a=\$(cmd settings get --user 0 secure assistant); " +
                "case \"\$a\" in $GOOGLE*) cmd settings put --user 0 secure assistant '' && echo \"\$a\";; esac",
        )

        /** The system reacts within half a second. */
        const val PAUSE_MS = 1_200L

        /** Android 16 and later were seen to open nothing by themselves. */
        fun isNeeded(sdk: Int, isHonor: Boolean) = sdk < 36 && !isHonor

        /** Good enough to act early. Whether the bar is really there is asked later, which takes longer. */
        fun isNearHomeButton(x: Float, y: Float) = x in .4f..<.6f && (y > .9f || y < .1f)
    }
}
