// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import com.kizakiworks.dejima.api.Identifiers
import com.kizakiworks.dejima.rom.PreinstalledApps
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class DisableLevel { OPTIONAL, CAREFUL }

@Singleton
class PackageGuard @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val devices: DeviceRepository,
    private val originals: Originals,
) {
    private val pm = context.packageManager
    private val list by lazy {
        PreinstalledApps.parse(context.assets.open("preinstalled_apps.json").bufferedReader().use { it.readText() })
    }

    fun hasService(component: String): Boolean {
        val name = ComponentName.unflattenFromString(component) ?: return false
        // Android does not return a service that is off. What it returns still says how the app was built: Google Play
        // services ships its autofill service switched off and turns it on later, and isEnabled would stay false.
        return runCatching { pm.getServiceInfo(name, 0) != null && pm.getApplicationInfo(name.packageName, 0).enabled }
            .getOrDefault(false)
    }

    /** As Android itself lists them, which leaves out what a system uses on its own, such as a password keyboard. */
    fun keyboards(pkg: String? = null): List<String> =
        context.getSystemService(InputMethodManager::class.java).inputMethodList.filter { pkg == null || it.packageName == pkg }.map { it.id }

    /** Every installed app that may be switched off. */
    fun candidates(): Map<String, DisableLevel> {
        val used = inUse()
        return pm.getInstalledApplications(0).map { it.packageName }.filter { mayDisable(it, used) }
            .associateWith { if (it in list.optional) DisableLevel.OPTIONAL else DisableLevel.CAREFUL }
    }

    fun mayDisable(pkg: String): Boolean = mayDisable(pkg, inUse())

    private fun mayDisable(pkg: String, used: Set<String>): Boolean {
        if (pkg !in list.optional && pkg !in list.careful) return false
        // Without a profile nobody has checked which parts this system depends on.
        if (pkg !in list.optional && devices.info.romId == "generic") return false
        if (pkg in PreinstalledApps.ALWAYS_LOCKED || pkg in devices.protectedPackages || pkg == context.packageName) return false
        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return false
        // Apps that share the identity of the system or the phone take those parts down with them.
        if (info.uid % 100_000 < android.os.Process.FIRST_APPLICATION_UID) return false
        // Undoing would turn this special state into a plain "enabled".
        if (pm.getApplicationEnabledSetting(pkg) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED) return false
        if (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) return false
        return pkg !in used
    }

    /** What the phone currently relies on, which no fixed list can know. */
    private fun inUse(): Set<String> = buildSet {
        fun attempt(block: () -> String?) = runCatching(block).getOrNull()?.let(::add)
        fun setting(key: String) = Settings.Secure.getString(context.contentResolver, key).orEmpty()
        fun handler(intent: Intent) = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        attempt { handler(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) }
        attempt { handler(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))) }
        attempt { context.getSystemService(TelecomManager::class.java).defaultDialerPackage }
        attempt { Telephony.Sms.getDefaultSmsPackage(context) }
        attempt { WebView.getCurrentWebViewPackage()?.packageName }
        listOf("voice_interaction_service", "assistant", "autofill_service", "nfc_payment_default_component", "tts_default_synth")
            .forEach { key -> attempt { setting(key).substringBefore('/') } }
        // Any keyboard may be the last one, any home app may run the gestures, and calls need the carrier parts.
        SERVICES.forEach { action ->
            runCatching { pm.queryIntentServices(Intent(action), PackageManager.MATCH_DISABLED_COMPONENTS) }.getOrNull()
                ?.forEach { add(it.serviceInfo.packageName) }
        }
        runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0) }.getOrNull()
            ?.forEach { add(it.activityInfo.packageName) }
        // What an undo will need again, such as the assistant that was replaced.
        runCatching { originals.entries }.getOrNull()?.forEach { entry ->
            entry.before?.substringBefore('/')?.takeIf { '.' in it && Identifiers.isPackage(it) }?.let(::add)
        }
        listOf("enabled_accessibility_services", "enabled_notification_listeners").forEach { key ->
            setting(key).split(':').forEach { add(it.substringBefore('/')) }
        }
        runCatching {
            context.getSystemService(android.app.admin.DevicePolicyManager::class.java).activeAdmins.orEmpty().forEach { add(it.packageName) }
        }
    }

    private companion object {
        val SERVICES = listOf(
            "android.view.InputMethod", "android.telephony.ims.ImsService", "android.telephony.data.DataService",
            "android.telephony.data.QualifiedNetworksService", "android.telephony.NetworkService",
            "android.service.euicc.EuiccService", "android.service.carrier.CarrierMessagingService",
            "android.service.carrier.CarrierService",
        )
    }
}
