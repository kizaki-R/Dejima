// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.prefs

/** Settings that hold services separated by colons. The system rewrites them with long names and in another order. */
object ComponentList {
    private fun parse(text: String?) = text.orEmpty().takeUnless { it == "null" }.orEmpty().split(':').filter { it.isNotBlank() }

    /** "a.b/.C" and "a.b/a.b.C" are the same service. */
    private fun full(name: String): String {
        val pkg = name.substringBefore('/')
        val cls = name.substringAfter('/')
        return if (cls.startsWith('.')) "$pkg/$pkg$cls" else name
    }

    fun contains(text: String?, name: String) = parse(text).any { full(it) == full(name) }

    fun add(text: String?, name: String): String? = if (contains(text, name)) text else (parse(text) + name).joinToString(":")

    /** Null when nothing is left. */
    fun remove(text: String?, name: String): String? =
        if (!contains(text, name)) text else parse(text).filterNot { full(it) == full(name) }.joinToString(":").ifEmpty { null }
}
