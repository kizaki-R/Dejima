// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/** The language of Dejima, which can differ from that of the phone. Each one is named in itself. */
enum class AppLanguage(val tag: String?, val label: String?) {
    PHONE(null, null),
    TRADITIONAL("zh-TW", "繁體中文"),
    SIMPLIFIED("zh-CN", "简体中文"),
    ENGLISH("en", "English"),
    ;

    companion object {
        private const val KEY = "tag"

        /** Android 13 keeps the choice itself and shows the same one in its settings. */
        private val bySystem = Build.VERSION.SDK_INT >= 33

        /** Also readable before the phone is unlocked for the first time. */
        private fun store(context: Context) = context.createDeviceProtectedStorageContext().getSharedPreferences("language", Context.MODE_PRIVATE)

        fun of(locale: Locale?): AppLanguage = when (locale?.language) {
            "en" -> ENGLISH
            "zh" -> if (locale.script == "Hant" || locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO")) TRADITIONAL else SIMPLIFIED
            else -> PHONE
        }

        fun current(context: Context): AppLanguage =
            if (bySystem) of(context.getSystemService(LocaleManager::class.java).applicationLocales[0])
            else store(context).getString(KEY, null).let { tag -> entries.find { it.tag == tag } ?: PHONE }

        /** @return whether the screen has to be drawn again by the caller */
        fun set(context: Context, language: AppLanguage): Boolean {
            if (language == current(context)) return false
            if (bySystem) {
                context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.tag.orEmpty())
                return false
            }
            store(context).edit(commit = true) { if (language.tag == null) remove(KEY) else putString(KEY, language.tag) }
            (context.applicationContext as DejimaApp).speak()
            return true
        }

        /** What to lay over a context before Android 13. Null where nothing differs from the phone. */
        fun override(context: Context): Configuration? {
            if (bySystem) return null
            val tag = current(context).tag ?: return null
            // Without a font scale of its own, the size of the text stays that of the phone.
            return Configuration().apply { fontScale = 0f; setLocales(LocaleList.forLanguageTags(tag)) }
        }
    }
}
