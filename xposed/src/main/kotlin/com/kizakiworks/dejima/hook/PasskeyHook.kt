// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.os.Binder
import com.kizakiworks.dejima.prefs.HookFlags

/**
 * Android lets a phone maker name the window in which a passkey is picked. International HyperOS names the one of
 * Google Play services. The mainland version leaves this empty and falls back to a window of its own, which knows only
 * some of the possible screens: with a single passkey it closes at once, and the app is told that the user cancelled.
 *
 * Both answers below are the ones the international version gives. A window that the system names itself is kept.
 */
class PasskeyHook : SystemHook(HookFlags.GOOGLE_PASSKEY) {
    override fun install(runtime: HookRuntime, loader: ClassLoader): Int {
        val factory = loader.find("android.credentials.selection.IntentFactory") ?: return 0
        val named = factory.methods("getOemOverrideComponentName") { it.returnType == ComponentName::class.java }
        named.forEach { method ->
            runtime.before(method, "google_passkey") { call ->
                if (!runtime.isOn(flag)) return@before Decision.Continue
                // Older versions do not say which user it is for.
                val user = call.args.lastOrNull() as? Int ?: 0
                Decision.Around { own -> own ?: googleWindow(runtime, user)?.also { runtime.hit(flag) } }
            }
        }
        if (named.isEmpty()) return 0
        listOf("setCredentialSelectorUiComponentName", "createCredentialSelectorIntentInternal").forEach { runtime.callersOf(factory, it) }
        runCatching { useOtherDevices(runtime, loader) }.onFailure { runtime.note("google_passkey/remote", it) }
        return named.size
    }

    /** Only the service named here may offer "use another device". It is read from this field for every provider. */
    private fun useOtherDevices(runtime: HookRuntime, loader: ClassLoader) {
        val sessions = SESSIONS.mapNotNull { loader.find("com.android.server.credentials.$it") }
        val starts = sessions.flatMap { it.methods("initiateProviderSession") }
        if (starts.isEmpty()) return runtime.note("google_passkey/remote", "not found")
        val field = loader.find("com.android.server.credentials.RequestSession")!!.getDeclaredField("mHybridService").apply { isAccessible = true }
        starts.forEach { method ->
            runtime.before(method, "google_passkey/${method.declaringClass.simpleName}") { call ->
                val session = call.self
                if (session != null && runtime.isOn(flag) && field.get(session) != REMOTE && googleWindow(runtime, session.field("mUserId") as Int) != null) {
                    field.set(session, REMOTE)
                }
                Decision.Continue
            }
        }
    }

    /** Null while Play services is missing or switched off, so that the phone keeps a window that works. */
    private fun googleWindow(runtime: HookRuntime, user: Int): ComponentName? {
        // An app that asks for a passkey may not be allowed to see Play services.
        val identity = Binder.clearCallingIdentity()
        return try {
            val packages = Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null)!!
            val find = Class.forName("android.content.pm.IPackageManager").getMethod(
                "getActivityInfo", ComponentName::class.java, Long::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            )
            val window = ComponentName.unflattenFromString(WINDOW)!!
            window.takeIf { (find.invoke(packages, it, 0L, user) as? ActivityInfo)?.exported == true }
        } catch (t: Throwable) {
            runtime.note("google_passkey/window", t)
            null
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    private companion object {
        const val WINDOW = "com.google.android.gms/.identitycredentials.ui.CredentialChooserActivity"
        const val REMOTE = "com.google.android.gms/.auth.api.credentials.credman.service.RemoteService"
        val SESSIONS = listOf("CreateRequestSession", "GetRequestSession", "GetCandidateRequestSession")
    }
}
