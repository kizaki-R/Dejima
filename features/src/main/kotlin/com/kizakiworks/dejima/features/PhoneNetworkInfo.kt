// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.content.Context
import android.telephony.TelephonyManager
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.privilege.DeviceRepository
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class PhoneFact(val titleRes: Int, val value: String)

/** One entry per SIM slot. An empty slot says "Unknown", which reads like a fault. */
internal fun networkTypes(prop: String): String =
    prop.split(',').map { it.trim() }.filter { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }.distinct().joinToString()

/** Read only. Carrier settings are deliberately never changed. */
class PhoneNetworkInfo @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val devices: DeviceRepository,
    private val environment: EnvironmentRepository,
    private val executor: ModeAwareExecutor,
) {
    suspend fun collect(): List<PhoneFact> = buildList {
        fun put(title: Int, value: String?) {
            if (!value.isNullOrBlank()) add(PhoneFact(title, value))
        }
        val tm = context.getSystemService(TelephonyManager::class.java)
        put(R.string.phone_sim, tm.simOperatorName.ifBlank { null }?.let { "$it (${tm.simOperator}, ${tm.simCountryIso.uppercase()})" })
        put(R.string.phone_network, tm.networkOperatorName.ifBlank { null }?.let { "$it (${tm.networkOperator})" })
        put(R.string.phone_technology, devices.prop("gsm.network.type")?.let(::networkTypes))
        put(R.string.phone_baseband, devices.prop("gsm.version.baseband")?.substringBefore(','))
        if (Capability.SHELL in environment.status.value.capabilities) {
            val ims = executor.exec(Command(listOf("dumpsys", "telephony.registry"), 15_000))
            // Only looks for a word, so a shortened answer is good enough.
            if (ims.exitCode == 0) {
                val nr = Regex("nrState=(\\w+)").findAll(ims.stdout).map { it.groupValues[1] }.distinct().joinToString()
                put(R.string.phone_5g_state, nr)
            }
            val calls = executor.exec(Command("settings", "get", "global", "volte_vt_enabled"))
            put(R.string.phone_volte_switch, calls.stdout.trim().takeUnless { it == "null" })
        }
    }
}
