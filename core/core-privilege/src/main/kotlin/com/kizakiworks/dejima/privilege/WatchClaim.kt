// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import java.io.File

/**
 * Says which background process is the current one. The newest wins. The old one may run as root and the new one as the
 * shell, which cannot end it, so the old one has to look for itself.
 */
internal class WatchClaim(private val file: File, private val me: String) {
    fun take() {
        // The folder allows a new file even where the old one belongs to somebody else.
        val fresh = File("${file.path}.$me")
        runCatching {
            fresh.writeText(me)
            fresh.setReadable(true, false)
            fresh.setWritable(false, false)
            fresh.setWritable(true, true)
            check(fresh.renameTo(file))
        }.onFailure { fresh.delete() }
    }

    /** Without a readable answer everything stays as it is: two answers are better than none. */
    fun isLost(): Boolean = runCatching { file.readText() }.getOrNull()?.let { it.isNotEmpty() && it != me } ?: false
}
