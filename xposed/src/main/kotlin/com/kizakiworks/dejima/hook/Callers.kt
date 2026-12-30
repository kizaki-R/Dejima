// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Binder
import android.os.SystemClock
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Answers questions about callers by UID. Short-lived cache, because a UID can change hands after an uninstall. */
class Callers(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private class Entry(val packages: Set<String>, val at: Long)

    private val packages = ConcurrentHashMap<Int, Entry>()
    private val gms = ConcurrentHashMap<Int, Pair<Boolean, Long>>()

    private val verified: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Null while the package manager is not available yet. Do not call this while holding a system lock. */
    fun packagesOf(uid: Int): Set<String>? {
        packages[uid]?.let { if (now() - it.at < TTL_MS) return it.packages }
        val found = asSystem { it.getPackagesForUid(uid)?.toSet().orEmpty() } ?: return null
        if (packages.size > MAX) packages.clear()
        packages[uid] = Entry(found, now())
        return found
    }

    /** Cache only, so it is safe while a system lock is held. [isGms] must have seen the UID before. */
    fun isKnownGms(uid: Int): Boolean = uid in verified

    /** The real Google Play services, not merely an app that uses the name. */
    fun isGms(uid: Int): Boolean {
        if (uid % PER_USER < FIRST_APP) return false
        gms[uid]?.let { (value, at) -> if (now() - at < TTL_MS) return value }
        val owns = PushTrust.GMS in (packagesOf(uid) ?: return false)
        val genuine = owns && (asSystem(::gmsIsGenuine) ?: return false)
        if (gms.size > MAX) gms.clear()
        gms[uid] = genuine to now()
        if (genuine) verified.add(uid) else verified.remove(uid)
        return genuine
    }

    /** SHA-256 of the certificate an installed app is signed with. */
    fun signerOf(pkg: String): ByteArray? = asSystem { pm ->
        val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
        info?.apkContentsSigners?.firstOrNull()?.toByteArray()?.let(MessageDigest.getInstance("SHA-256")::digest) ?: ByteArray(0)
    }?.takeIf { it.isNotEmpty() }

    fun isSignedBy(pkg: String, signer: ByteArray?): Boolean =
        signer != null && asSystem { it.hasSigningCertificate(pkg, signer, PackageManager.CERT_INPUT_SHA256) } == true

    private fun gmsIsGenuine(pm: PackageManager): Boolean {
        // Missing for the first user counts as "no", which can be cached like any other answer.
        val flags = try { pm.getApplicationInfo(PushTrust.GMS, 0).flags } catch (_: PackageManager.NameNotFoundException) { return false }
        return flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ||
            pm.hasSigningCertificate(PushTrust.GMS, GOOGLE_CERT, PackageManager.CERT_INPUT_SHA256)
    }

    /** Package lookups are filtered by caller, so they have to run with the system's own identity. */
    private fun <T : Any> asSystem(block: (PackageManager) -> T): T? {
        val pm = processContext()?.packageManager ?: return null
        val token = Binder.clearCallingIdentity()
        return try {
            block(pm)
        } catch (_: Exception) {
            null
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private companion object {
        const val PER_USER = 100_000
        const val FIRST_APP = 10_000
        const val TTL_MS = 60_000L
        const val MAX = 512

        /** SHA-256 of the certificate Google signs Play services with. */
        val GOOGLE_CERT = "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83"
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
