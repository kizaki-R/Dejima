// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.kizakiworks.dejima.prefs.Choices
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserChoices @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("choices", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        Choices.decode(prefs.getString(KEY, null)) ?: Choices(),
    )
    val state: StateFlow<Choices> = _state.asStateFlow()

    fun selection(featureId: String): Set<String> = _state.value.selections[featureId].orEmpty()
    fun option(featureId: String, key: String): String? = _state.value.options["$featureId/$key"]

    fun setSelection(featureId: String, packages: Set<String>) =
        replace(_state.value.copy(selections = _state.value.selections + (featureId to packages)))

    fun setOption(featureId: String, key: String, value: String?) {
        val name = "$featureId/$key"
        replace(_state.value.copy(options = if (value == null) _state.value.options - name else _state.value.options + (name to value)))
    }

    @Synchronized
    fun replace(next: Choices) {
        prefs.edit(commit = true) { putString(KEY, Choices.encode(next)) }
        _state.value = next
    }

    private companion object { const val KEY = "json" }
}
