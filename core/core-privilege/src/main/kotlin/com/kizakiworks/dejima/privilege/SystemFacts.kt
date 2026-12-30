// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

/**
 * Picks single numbers and names out of long system reports. Those also contain titles of windows and names of apps, so
 * everything that is not listed here stays out.
 */
object SystemFacts {
    private val SCREEN = listOf(
        Regex("""\binit=\d+x\d+ \d+dpi"""), Regex("""\bbase=\d+x\d+ \d+dpi"""), Regex("""\bcur=\d+x\d+"""), Regex("""\bmRotation=[0-3]\b"""), Regex("""\bmCurrentRotation=ROTATION_\d+"""),
        Regex(NavigationBar.TYPE + """ frame=\[-?\d+,-?\d+]\[-?\d+,-?\d+] visible=\w+"""),
    )
    private val VIEWPORT = Regex("""Viewport INTERNAL: .*""")
    private val VIEWPORT_PART = Regex("""\b(displayId|orientation|logicalFrame|physicalFrame|deviceSize|isActive)=(\[[^]]*]|[^,\s]+)""")
    private val ASSISTANT = Regex("""\b(mBound|mShown|mService|mSession)=(\S+)""")
    private val KEY = Regex("""[A-Za-z][A-Za-z_]*(\d{1,3}(?!\d)[A-Za-z_]*)*""")
    private val PRESS_KEY = Regex("""(?i)jovi|copilot|upslide|gesture|nav(igation)?_?(bar|mode)|long_?press|power_?(key|button|wake)|assistant""")
    private val VALUE = Regex("""-?[a-z0-9_.]{0,16}|(?=.{1,48}$)[a-z]+(_[a-z0-9]+)+|com\.(vivo|bbk|iqoo)\.[\w./]{1,80}""")
    private val WINDOW = Regex("""(?m)^\s*Window #\d+ """)
    private const val STARTER = "ShizukuServiceStarter"
    private val LOG_PID = Regex("""^./.*?\(\s*(\d+)\):""")
    private val WINDOW_TYPE = Regex("""\bty=(\w+)""")
    private val GOOGLE_APP = Regex("""\bpackage=com\.google\.android\.googlequicksearchbox\s""")

    /** @param text what "getevent -lp" prints. Names are left out, because a pen or a mouse may carry the one of its owner. */
    fun touchscreens(text: String): List<String> = TouchScreen.parse(text).map { "${it.path} ${it.maxX} x ${it.maxY}" }

    /** @param text what "dumpsys window displays" prints */
    fun screen(text: String): List<String> = SCREEN.flatMap { regex -> regex.findAll(text).map { it.value }.distinct().take(3) }

    /** @param text what "dumpsys input" prints: how the panel is built in, compared with the way Android counts */
    fun viewports(text: String): List<String> = VIEWPORT.findAll(text).map { line ->
        VIEWPORT_PART.findAll(line.value).joinToString(" ") { it.value }
    }.filter { it.isNotEmpty() }.distinct().take(4).toList()

    /** @param text what "dumpsys voiceinteraction" prints */
    fun assistant(text: String): String = ASSISTANT.findAll(text).map { "${it.groupValues[1]}=${it.groupValues[2].substringBefore('@').substringAfterLast('.')}" }
        .take(8).joinToString(" ").ifEmpty { "nothing known" }

    /**
     * Settings about the assistant, long presses and gestures, for brands whose own names nobody has listed yet.
     * A name with a long number may hold an account and one with a dot an app, so both are left out.
     * Values are shown only when they are a plain word or number, or part of the brand's own software.
     *
     * @param text what "settings list" prints
     */
    fun pressSettings(text: String): List<String> = text.lines().mapNotNull { line ->
        val key = line.substringBefore('=', "").trim()
        val value = line.substringAfter('=').trim()
        if (KEY.matches(key) && PRESS_KEY.containsMatchIn(key)) "$key=${if (VALUE.matches(value)) value else "(not shown)"}" else null
    }.take(60)

    /**
     * Whether the assistant is really there. What it says about itself stays true after it was closed.
     * On some phones Circle to Search has the window type meant for assistants, on ColorOS 16 it is a plain window of the Google app.
     *
     * @param text what "dumpsys window windows" prints
     */
    fun assistantWindow(text: String): String = text.split(WINDOW).drop(1)
        .filter { "ty=VOICE_INTERACTION" in it || GOOGLE_APP in it }
        .map { "${WINDOW_TYPE.find(it)?.groupValues?.get(1) ?: "unknown type"} ${if ("isVisible=true" in it) "visible" else "hidden"}" }
        .distinct().joinToString(", ").ifEmpty { "none" }

    /**
     * Whether an app shows a panel of its own over the others. Its ordinary pages do not count.
     *
     * @param text what "dumpsys window windows" prints
     */
    fun hasPanel(text: String, pkg: String): Boolean {
        val owner = Regex("""\bpackage=${Regex.escape(pkg)}(?!\S)""")
        return text.split(WINDOW).drop(1).any { "isVisible=true" in it && "ty=BASE_APPLICATION" !in it && owner.containsMatchIn(it) }
    }

    /**
     * Why the process that Shizuku starts for this app does not come up: what the process says itself, and what the phone
     * says about the Shizuku app, which has to be running to hand the process over.
     *
     * @param log what "logcat -v brief" prints
     */
    fun serviceStart(log: String, pkg: String): List<String> {
        val lines = log.lines().map { it.trim() }
        val ours = lines.filter { STARTER in it && pkg in it }.mapNotNull { LOG_PID.find(it)?.groupValues?.get(1) }.toSet()
        return lines.filter { line ->
            if (STARTER in line) LOG_PID.find(line)?.groupValues?.get(1) in ours else ShizukuConnection.MANAGER_PACKAGE in line
        }.takeLast(60)
    }
}
