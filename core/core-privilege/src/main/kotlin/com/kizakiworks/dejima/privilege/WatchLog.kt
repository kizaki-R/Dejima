// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the background part noticed and decided, for problem reports from phones nobody can connect to a computer.
 * Lives in memory only. Never write the name of an app the user picked, or where a finger was in the middle of the screen.
 */
internal class WatchLog(private val now: () -> Long = System::currentTimeMillis) {
    private data class Entry(val at: Long, val topic: String, val text: String, val times: Int = 1)

    private val entries = mutableListOf<Entry>()

    @Synchronized
    fun add(topic: String, text: String) = keep(Entry(now(), topic, text))

    /** For what may come again and again: the same text only counts up. */
    @Synchronized
    fun repeat(topic: String, text: String) {
        val last = entries.lastOrNull { it.topic == topic }?.takeIf { it.text == text } ?: return add(topic, text)
        entries.remove(last)
        keep(last.copy(at = now(), times = last.times + 1))
    }

    /** Each topic has its own share, so that a busy one does not push out the others. */
    private fun keep(entry: Entry) {
        entries += entry
        if (entries.count { it.topic == entry.topic } > PER_TOPIC) entries.remove(entries.first { it.topic == entry.topic })
    }

    @Synchronized
    fun lines(): List<String> {
        val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT)
        return entries.map { "${time.format(Date(it.at))} ${it.topic}: ${it.text}${if (it.times > 1) " (${it.times} times)" else ""}" }
    }

    companion object {
        /** Enough for a night of connection checks. */
        const val PER_TOPIC = 80
    }
}
