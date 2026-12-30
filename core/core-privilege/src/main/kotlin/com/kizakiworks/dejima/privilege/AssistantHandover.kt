// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.service.voice.VoiceInteractionService
import android.util.Log
import com.kizakiworks.dejima.api.WatchList
import kotlin.concurrent.thread

/** One app that is using the microphone. */
internal data class Recording(val session: Int, val pkg: String, val source: Int, val silenced: Boolean = false)

/** Tells when an assistant starts to listen to the user, which every assistant does first, however it was called. */
internal class ListeningAssistant(private val cooldownMs: Long = COOLDOWN_MS) {
    private var known = emptySet<Recording>()
    private var last: Long? = null

    /**
     * @param recordings everything that records right now
     * @param isShown whether an assistant shows its panel. HyperOS at times reports XiaoAi as silenced although it
     * hears the user, so what a silenced recording means can only be told from that. It may take a while to answer.
     */
    fun started(recordings: List<Recording>, assistants: Set<String>, nowMs: Long, isShown: (String) -> Boolean): String? {
        val before = known
        known = recordings.toSet()
        // Waiting for the wake word is recording too, and goes on all day.
        val new = recordings.filter { it.pkg in assistants && it.source != HOTWORD && it !in before }
        // What opens instead might call the brand's assistant again. That must not turn into a loop.
        if (new.isEmpty() || last?.let { nowMs - it < cooldownMs } == true) return null
        val next = new.firstOrNull { !it.silenced } ?: new.firstOrNull { isShown(it.pkg) } ?: return null
        last = nowMs
        return next.pkg
    }

    companion object {
        /** MediaRecorder.AudioSource.HOTWORD, which is hidden. */
        const val HOTWORD = 1999
        const val COOLDOWN_MS = 5_000L
    }
}

/** Where the apps begin that people talk to. */
internal class AssistantPages(
    private val context: Context,
    /** Shows the assistant part of an app over the others. @return false when nothing appeared */
    private val openPanel: (String) -> Boolean,
    private val run: (List<String>) -> String?,
) {
    /** The page for a conversation, or whatever the app shows on the home screen. */
    fun find(pkg: String): Intent? = find(pkg, ENTRIES)

    private fun find(pkg: String, entries: List<Pair<String, String?>>): Intent? = entries.firstNotNullOfOrNull { (action, category) ->
        val intent = Intent(action).setPackage(pkg).apply { category?.let(::addCategory) }
        context.packageManager.queryIntentActivities(intent, 0).firstOrNull { it.activityInfo.exported }
            ?.let { intent.setComponent(ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
    }

    fun open(page: Intent): Boolean {
        val service = panelOf(page.component!!.packageName) ?: return openPage(page)
        thread(name = "dejima-panel", isDaemon = true) { if (!openPanel(service)) openPage(page) }
        return true
    }

    /** Only for the apps this was tried with. */
    private fun panelOf(pkg: String): String? {
        if (pkg !in WatchList.PANEL_ASSISTANTS) return null
        val service = context.packageManager.queryIntentServices(Intent(VoiceInteractionService.SERVICE_INTERFACE).setPackage(pkg), 0)
            .firstOrNull()?.serviceInfo ?: return null
        if (!AssistantPanel.mayPopUp(run(listOf("cmd", "appops", "get", "--user", "0", pkg, AssistantPanel.POP_UP)))) return null
        return ComponentName(service.packageName, service.name).flattenToString()
    }

    /** ChatGPT closes its page for this at once unless it is the default assistant. What it shows on the home screen works. */
    private fun openPage(page: Intent): Boolean {
        val pkg = page.component!!.packageName
        val opened = start(page)
        if (page.action != Intent.ACTION_MAIN) thread(name = "dejima-page", isDaemon = true) {
            if (!isDefault(pkg) && !stays(pkg)) find(pkg, listOf(HOME))?.let(::start)
        }
        return opened
    }

    private fun start(page: Intent) =
        run(listOf("cmd", "activity", "start-activity", "--user", "0", "-a", page.action!!, "-n", page.component!!.flattenToString())) != null

    private fun isDefault(pkg: String) =
        run(listOf("settings", "--user", "0", "get", "secure", "voice_interaction_service"))?.startsWith("$pkg/") == true

    private fun stays(pkg: String): Boolean {
        repeat(LOOKS) {
            Thread.sleep(LOOK_MS)
            isShown(run(listOf("dumpsys", "window", "displays")) ?: return true, pkg)?.let { shown -> return shown }
        }
        return true
    }

    internal companion object {
        private const val LOOKS = 10
        private const val LOOK_MS = 300L
        private val HOME = Intent.ACTION_MAIN to Intent.CATEGORY_LAUNCHER
        private val ENTRIES = listOf("android.intent.action.VOICE_ASSIST" to null, Intent.ACTION_ASSIST to null, HOME)

        /** @return null while the app is still starting */
        fun isShown(displays: String, pkg: String): Boolean? {
            fun has(key: String) = displays.lineSequence().any { "$key=" in it && " $pkg/" in it }
            return if (has("mCurrentFocus")) true else if (has("mFocusedApp")) null else false
        }
    }
}

/**
 * Opens the assistant the user wants in place of the brand's own. The order was learned from the behaviour people
 * describe for these phones: close the panel first, and stop the app only when it keeps the microphone.
 */
internal class AssistantHandover(
    private val context: Context,
    private val beforeTakeOver: () -> Unit,
    private val isAnswered: () -> Boolean,
    private val openGoogle: () -> Boolean,
    private val pages: AssistantPages,
    private val note: (String) -> Unit,
    private val run: (List<String>) -> String?,
) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val worker = HandlerThread("dejima-handover").apply { start() }
    private val handler = Handler(worker.looper)
    private val listening = ListeningAssistant()
    @Volatile private var assistants = emptySet<String>()
    @Volatile private var target = ""

    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            val pkg = listening.started(configs.map(::describe), assistants, SystemClock.elapsedRealtime(), ::comesUp) ?: return
            runCatching { takeOver(pkg) }.onFailure { Log.w(LogFollower.LOG_TAG, "handover", it) }
        }
    }

    init {
        audio.registerAudioRecordingCallback(callback, handler)
    }

    val isAlive get() = worker.isAlive

    fun configure(assistants: Set<String>, target: String) {
        this.target = target
        this.assistants = assistants
    }

    fun stop() {
        audio.unregisterAudioRecordingCallback(callback)
        worker.quit()
    }

    private fun takeOver(pkg: String) {
        beforeTakeOver()
        // The power key called it, and Google is opening already.
        if (isAnswered()) return note("$pkg listens, left to the power key")
        // Rather the brand's assistant than none at all.
        val page = pages.find(target) ?: return note("$pkg listens, but $target has nothing to open")
        note("$pkg listens, opening $target instead")
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (target == GOOGLE_APP) {
            // Asking every panel to close would close the assistant as well, because some systems ask late.
            stopAssistant(pkg)
            // The page Google has for this is a plain voice search, not the assistant.
            if (openGoogle()) return keepAudible(volume)
        }
        // This command returns once every app has received it, which some systems put off for seconds.
        thread(name = "dejima-close") {
            runCatching { run(listOf("cmd", "activity", "broadcast", "--user", "0", "--receiver-foreground", "-a", CLOSE_PANELS)) }
        }
        if (!fallsSilent(pkg)) stopAssistant(pkg)
        pages.open(page)
        keepAudible(volume)
    }

    private fun stopAssistant(pkg: String) {
        run(listOf("cmd", "activity", "force-stop", "--user", "0", pkg))
        // A stopped app would not hear its wake word again until somebody opens it.
        if (Build.VERSION.SDK_INT >= 35) run(listOf("cmd", "package", "unstop", "--user", "0", pkg))
    }

    /** Assistants begin to listen a moment before they are on the screen. */
    private fun comesUp(pkg: String): Boolean {
        val end = SystemClock.elapsedRealtime() + SHOW_MS
        while (run(listOf("dumpsys", "window", "windows"))?.let { SystemFacts.hasPanel(it, pkg) } != true) {
            if (SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(200)
        }
        return true
    }

    private fun fallsSilent(pkg: String): Boolean {
        val end = SystemClock.elapsedRealtime() + CLOSE_MS
        while (audio.activeRecordingConfigurations.map(::describe).any { it.pkg == pkg && it.source != ListeningAssistant.HOTWORD }) {
            if (SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(100)
        }
        return true
    }

    /** Assistants mute music while they listen. One that was stopped half way does not undo that. */
    private fun keepAudible(volume: Int, until: Long = SystemClock.elapsedRealtime() + AUDIBLE_MS) {
        if (volume <= 0) return
        handler.postDelayed({
            when {
                audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ->
                    runCatching { setVolume(volume) }.onFailure { Log.w(LogFollower.LOG_TAG, "volume", it) }
                SystemClock.elapsedRealtime() < until -> keepAudible(volume, until)
            }
        }, 1_000)
    }

    /** Android only accepts this from a package that belongs to the caller, which "cmd media_session" is not for the shell. */
    private fun setVolume(volume: Int) {
        if (Process.myUid() == 0) {
            run(listOf("cmd", "media_session", "volume", "--stream", AudioManager.STREAM_MUSIC.toString(), "--set", volume.toString()))
            return
        }
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio") as IBinder
        val service = Class.forName("android.media.IAudioService\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val methods = Class.forName("android.media.IAudioService").methods
        val method = methods.firstOrNull { it.name == "setStreamVolumeWithAttribution" } ?: methods.first { it.name == "setStreamVolume" }
        val numbers = listOf(AudioManager.STREAM_MUSIC, volume, 0).iterator()
        val names = listOf(SHELL).iterator()
        val args = method.parameterTypes.map<Class<*>, Any?> { type ->
            when (type) {
                Int::class.javaPrimitiveType -> if (numbers.hasNext()) numbers.next() else 0
                String::class.java -> if (names.hasNext()) names.next() else null
                else -> null
            }
        }
        method.invoke(service, *args.toTypedArray())
    }

    private fun describe(config: AudioRecordingConfiguration) = Recording(
        config.clientAudioSessionId, clientOf(config), config.clientAudioSource.takeIf { it >= 0 } ?: MediaRecorder.AudioSource.DEFAULT,
        config.isClientSilenced,
    )

    /** Hidden, but open to the identity this runs with. Others only see empty names. */
    private fun clientOf(config: AudioRecordingConfiguration): String =
        AudioRecordingConfiguration::class.java.getMethod("getClientPackageName").invoke(config) as? String ?: ""

    private companion object {
        const val CLOSE_PANELS = "android.intent.action.CLOSE_SYSTEM_DIALOGS"
        const val SHELL = "com.android.shell"
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val SHOW_MS = 3_000L
        const val CLOSE_MS = 1_500L
        const val AUDIBLE_MS = 12_000L
    }
}
