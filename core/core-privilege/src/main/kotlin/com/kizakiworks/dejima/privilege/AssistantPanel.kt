// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shows an assistant as a panel over whatever is on the screen, the way it opens where it is the default one. Apps only
 * do that when Android itself calls them as the assistant, so it takes the place of Google until its panel is there.
 * Circle to Search needs Google in that place, which is why the change does not last.
 */
internal class AssistantPanel(
    private val settings: TraceSettings,
    private val dump: (List<String>) -> String?,
    /** Asks for whoever is the assistant right now. Nothing on the screen is handed over. */
    private val show: () -> Boolean,
    private val wait: (Long) -> Unit = Thread::sleep,
) {
    private val busy = AtomicBoolean()

    /** The assistant that belongs there, and the one in its place. */
    @Volatile private var changed: Pair<String, String>? = null

    /** Keeps both, because the phone may end this process in between. */
    @Volatile private var file: File? = null

    /**
     * Returns once the panel is there and the other assistant is back. That can take as long as the user talks to an
     * app whose panel closes together with its place, see [IN_SESSION].
     *
     * @param service the assistant part of the app
     * @return whether the app is on the screen
     */
    fun open(service: String): Boolean {
        // Held again while the first panel is still on its way.
        if (!busy.compareAndSet(false, true)) return true
        try {
            val before = settings.read(RUNNING)?.takeIf { '/' in it }.orEmpty()
            // YOYO takes the place back at once.
            if (before.startsWith("${HonorNavigation.YOYO}/")) return false
            val pkg = service.substringBefore('/')
            val window = window(displays())
            if (before == service) return show() && appears(pkg, window)
            changed = before to service
            file?.writeText("$before\n$service")
            try {
                val shown = settings.write(RUNNING, service) && isActive(pkg) && show() && appears(pkg, window)
                if (shown && pkg in IN_SESSION) waitUntilClosed(pkg)
                return shown
            } finally {
                restore()
            }
        } finally {
            busy.set(false)
        }
    }

    /** Also for the end of this process. Does not wait for [open]. */
    fun restore() {
        val (before, service) = changed ?: return
        // Somebody else may have chosen another one in the meantime.
        if (settings.read(RUNNING) == service) settings.write(RUNNING, before)
        changed = null
        file?.delete()
    }

    /** For whoever needs the assistant that belongs there now. Closes a panel that is still open. */
    fun giveBack() {
        val (before, _) = changed ?: return
        restore()
        isActive(before.substringBefore('/'))
    }

    /** Puts back what an earlier process could not. */
    fun prepare(file: File) {
        this.file = file
        if (busy.get() || !file.exists()) return
        val lines = file.readLines()
        changed = lines.first() to lines.last()
        restore()
    }

    private fun isActive(pkg: String): Boolean {
        repeat(CONNECT_LOOKS) {
            if (dump(listOf("dumpsys", "voiceinteraction"))?.let { "mComponent=$pkg/" in it } == true) return true
            wait(LOOK_MS)
        }
        return false
    }

    /** Ends as well when the place was given back in the meantime, which closes the panel. */
    private fun waitUntilClosed(pkg: String) {
        var gone = 0
        while (gone < GONE_LOOKS && changed != null) {
            wait(OPEN_LOOK_MS)
            if (isInSession(pkg) || asksForPermission(displays())) gone = 0 else gone++
        }
    }

    private fun isInSession(pkg: String) =
        pkg in IN_SESSION && dump(listOf("dumpsys", "window", "windows"))?.let { SystemFacts.hasPanel(it, pkg) } == true

    private fun appears(pkg: String, before: String): Boolean {
        var asked = 0
        var looks = 0
        while (looks < APPEAR_LOOKS && asked < ASK_LOOKS) {
            wait(LOOK_MS)
            val now = displays()
            when {
                // The first time, the user is asked for the microphone.
                asksForPermission(now) -> asked++
                window(now).let { it != before && it != NO_WINDOW } && isInFront(now, pkg) -> return true
                isInSession(pkg) -> return true
                asked > 0 && !isInFront(now, pkg) -> return true
                else -> looks++
            }
        }
        // It may have been there all along.
        return asked > 0 || isInFront(displays(), pkg)
    }

    private fun displays() = dump(listOf("dumpsys", "window", "displays")).orEmpty()

    companion object {
        private const val RUNNING = "secure/voice_interaction_service"
        private const val LOOK_MS = 100L
        private const val CONNECT_LOOKS = 10
        private const val APPEAR_LOOKS = 40
        private const val ASK_LOOKS = 600
        private const val NO_WINDOW = "mCurrentFocus=null"
        private const val OPEN_LOOK_MS = 500L
        private const val GONE_LOOKS = 4

        /**
         * The others only use their place to open a page of their own, which stays. Grok draws its panel in the window
         * that Android gives to the assistant, and loses it together with the place.
         */
        private val IN_SESSION = setOf("ai.x.grok")

        private fun window(displays: String) = displays.lineSequence().firstOrNull { "mCurrentFocus=" in it }?.trim() ?: NO_WINDOW
        private fun app(displays: String) = displays.lineSequence().firstOrNull { "mFocusedApp=" in it }.orEmpty()
        private fun asksForPermission(displays: String) = "permissioncontroller/" in app(displays)

        /** The windows of an app may have any title, so the page they belong to is what counts. */
        private fun isInFront(displays: String, pkg: String) = " $pkg/" in app(displays)

        /** HyperOS: whether an app may open something while another one is in use. Android has no such switch. */
        fun mayPopUp(appOps: String?) = appOps == null || "($POP_UP): " !in appOps || "($POP_UP): allow" in appOps
        const val POP_UP = "10021"
    }
}
