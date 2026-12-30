// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.prefs

/** Settings that hold a comma separated list shared with the system. Entries of others are always kept. */
object ListSetting {
    /** HyperOS: packages the freezer must leave alone. */
    const val HYPEROS_NO_FREEZE = "MILLET_NO_RESTRICT_APP"

    fun parse(text: String?): List<String> =
        text.orEmpty().takeUnless { it == "null" }.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Null when nothing has to be written. */
    fun add(text: String?, items: Collection<String>): String? {
        val current = parse(text)
        return if (current.containsAll(items)) null else (current + items).distinct().joinToString(", ")
    }

    fun remove(text: String?, item: String): String? {
        val current = parse(text)
        return if (item !in current) null else (current - item).joinToString(", ")
    }
}
