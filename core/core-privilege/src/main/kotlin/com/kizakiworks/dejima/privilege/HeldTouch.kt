package com.kizakiworks.dejima.privilege

import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.abs

/** Something that runs in the background until it is stopped. */
internal interface Watcher {
    val isAlive: Boolean
    fun stop()
}

/** A touchscreen and the largest numbers it reports. */
internal data class TouchScreen(val path: String, val maxX: Int, val maxY: Int) {
    companion object {
        private val AXIS = Regex("""ABS_MT_POSITION_([XY])\s.*\bmax (\d+)""")

        /** @param text what "getevent -lp" prints. A touchpad is no screen: it lacks the "direct" mark. */
        fun parse(text: String): List<TouchScreen> = text.split("add device ").drop(1).mapNotNull { device ->
            val path = device.lineSequence().first().substringAfter(": ", "").trim()
            val max = AXIS.findAll(device).associate { it.groupValues[1] to it.groupValues[2].toInt() }
            if (!path.startsWith("/dev/input/") || "INPUT_PROP_DIRECT" !in device) return@mapNotNull null
            TouchScreen(path, max["X"]?.takeIf { it > 0 } ?: return@mapNotNull null, max["Y"]?.takeIf { it > 0 } ?: return@mapNotNull null)
        }
    }
}

/** Follows the fingers on one touchscreen and tells when a single one rests at the edge. Positions run from 0 to 1. */
internal class RestingFinger(private val screen: TouchScreen) {
    // A screen does not repeat a number that stayed the same, not even for the next finger.
    private val xs = arrayOfNulls<Int>(SLOTS)
    private val ys = arrayOfNulls<Int>(SLOTS)
    private val down = BooleanArray(SLOTS)
    private var slot = 0
    private var start: Pair<Float, Float>? = null
    private var since = 0L
    private var spoiled = false

    fun onEvent(type: Int, code: Int, value: Int, nowMs: Long) {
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
            from == null -> if (isAtEdge(at)) { start = at; since = nowMs } else spoil()
            abs(at.first - from.first) > SLACK_X || abs(at.second - from.second) > SLACK_Y -> spoil()
        }
    }

    /** Nothing counts until every finger has left the screen. */
    private fun spoil() {
        start = null
        spoiled = true
    }

    /** How long to wait before asking again, or null when no finger is resting. */
    fun remaining(nowMs: Long): Long? = start?.let { (since + HOLD_MS - nowMs).coerceAtLeast(0) }

    /** Where the finger rests. Told once for each touch. */
    fun held(nowMs: Long): Pair<Float, Float>? = start?.takeIf { nowMs - since >= HOLD_MS }?.also { spoil() }

    companion object {
        const val EV_SYN = 0
        const val EV_ABS = 3
        const val SYN_REPORT = 0
        const val SYN_DROPPED = 3
        const val SLOT = 0x2f
        const val X = 0x35
        const val Y = 0x36
        const val TRACKING_ID = 0x39
        const val HOLD_MS = 450L
        private const val SLOTS = 16
        private const val EDGE = .06f
        private const val SLACK_X = .025f
        private const val SLACK_Y = .0125f

        private fun isAtEdge(at: Pair<Float, Float>) = minOf(at.first, at.second, 1 - at.first, 1 - at.second) < EDGE
    }
}

/**
 * Reads the touchscreen, which the shell may do, and only looks for a finger that rests at the edge. Nothing is kept.
 * This is for systems whose navigation bar calls nobody but the brand's assistant and leaves no trace when held.
 */
internal class HeldTouch(
    private val findScreens: () -> List<TouchScreen>,
    private val note: (String) -> Unit = {},
    private val onHeld: (Float, Float) -> Unit,
) : Watcher {
    @Volatile private var running = true
    private val pipe = Os.pipe()
    private val worker = thread(name = "dejima-touch", isDaemon = true) { run() }

    override val isAlive get() = running && worker.isAlive

    override fun stop() {
        running = false
        runCatching { Os.write(pipe[1], byteArrayOf(0), 0, 1) }
    }

    private fun run() {
        var pause = 0L
        while (running) {
            val started = SystemClock.elapsedRealtime()
            runCatching(::follow).onFailure {
                if (!running) return@onFailure
                Log.w(LogFollower.LOG_TAG, "touch", it)
                note("cannot read the touchscreen: ${it.message}")
            }
            pause = LogFollower.nextPause(pause, SystemClock.elapsedRealtime() - started)
            if (running) waitFor(emptyList(), pause.toInt())
        }
        pipe.forEach { runCatching { Os.close(it) } }
    }

    private fun waitFor(files: List<FileDescriptor>, timeoutMs: Int): List<StructPollfd> {
        // The pipe comes last. It only ever says that this has to end.
        val polled = (files + pipe[0]).map { file ->
            StructPollfd().apply {
                fd = file
                events = OsConstants.POLLIN.toShort()
            }
        }
        Os.poll(polled.toTypedArray(), timeoutMs)
        return polled.dropLast(1)
    }

    private fun follow() {
        val screens = findScreens()
        check(screens.isNotEmpty()) { "no touchscreen" }
        note("reading ${screens.joinToString { "${it.path} ${it.maxX} x ${it.maxY}" }}")
        var answered = false
        val files = mutableListOf<FileDescriptor>()
        try {
            screens.forEach { files += Os.open(it.path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0) }
            val fingers = screens.map(::RestingFinger)
            val size = if (Process.is64Bit()) 24 else 16
            val buffer = ByteBuffer.allocate(size * 64).order(ByteOrder.nativeOrder())
            while (running) {
                val now = SystemClock.elapsedRealtime()
                val timeout = fingers.mapNotNull { it.remaining(now) }.minOrNull()?.toInt() ?: -1
                waitFor(files, timeout).forEachIndexed { i, polled ->
                    if (polled.revents.toInt() == 0) return@forEachIndexed
                    val read = Os.read(files[i], buffer.array(), 0, buffer.capacity())
                    check(read > 0) { "the touchscreen is gone" }
                    if (!answered) note("${screens[i].path} answers")
                    answered = true
                    for (at in 0..read - size step size) {
                        val fields = at + size - 8
                        fingers[i].onEvent(
                            buffer.getShort(fields).toInt(), buffer.getShort(fields + 2).toInt(), buffer.getInt(fields + 4), SystemClock.elapsedRealtime(),
                        )
                    }
                }
                fingers.forEach { finger ->
                    val (x, y) = finger.held(SystemClock.elapsedRealtime()) ?: return@forEach
                    runCatching { onHeld(x, y) }.onFailure { Log.w(LogFollower.LOG_TAG, "touch", it) }
                }
            }
        } finally {
            files.forEach { runCatching { Os.close(it) } }
        }
    }
}

/** Where the navigation bar is right now. */
internal data class NavigationBar(
    val width: Int, val height: Int, val rotation: Int,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
) {
    /** @param x and [y] from 0 to 1, as the touchscreen reports them, whichever way the phone is held */
    fun isHeldAt(x: Float, y: Float): Boolean {
        val (across, along) = when (rotation) {
            90 -> y to 1 - x
            180 -> 1 - x to 1 - y
            270 -> 1 - y to x
            else -> x to y
        }
        val side = (right - left) * SIDE
        return across * width in left + side..right - side && along * height >= top && along * height <= bottom
    }

    companion object {
        /** The bar itself is short and in the middle. */
        private const val SIDE = .3f
        private val SIZE = Regex("""\bcur=(\d+)x(\d+)""")
        private val ROTATION = Regex("""mCurrentRotation=ROTATION_(\d+)""")
        private val BAR = Regex("""type=navigationBars frame=\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)] visible=(\w+)""")

        /** @param text what "dumpsys window displays" prints. @return null while the bar is hidden or the phone is locked */
        fun parse(text: String): NavigationBar? {
            if ("isKeyguardShowing=true" in text || "mAwake=false" in text) return null
            val size = SIZE.find(text) ?: return null
            val bar = BAR.find(text)?.takeIf { it.groupValues[5] == "true" } ?: return null
            val (left, top, right, bottom) = bar.groupValues.drop(1).take(4).map(String::toInt)
            if (bottom <= top) return null
            return NavigationBar(
                size.groupValues[1].toInt(), size.groupValues[2].toInt(), ROTATION.find(text)?.groupValues?.get(1)?.toInt() ?: 0,
                left, top, right, bottom,
            )
        }
    }
}
