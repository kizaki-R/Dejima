// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.privilege.AppFlags
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** @param download where the files of this version are */
data class Release(val version: String, val download: String) {
    val apk get() = "$download/Dejima-$version.apk"
    val checksum get() = "$apk.sha256"
}

enum class UpdateProblem { CHECKSUM, OTHER_APP, OTHER_SIGNER, NOT_NEWER }

/** What an APK file says about itself. */
data class ApkIdentity(val pkg: String, val versionCode: Long, val signers: Set<String>)

/** The decisions of the updater, apart from the network and the phone. */
object UpdateRules {
    private val TAG = Regex("/releases/tag/v(\\d+)\\.(\\d+)\\.(\\d+)$")
    private val SHA256 = Regex("[0-9a-f]{64}")
    private const val EVERY_MS = 20 * 60 * 60_000L

    /** GitHub sends the page of the latest release on to its tag. Without a release there is none in the address. */
    fun release(latestLeadsTo: String?, project: String): Release? {
        val address = latestLeadsTo?.takeIf { it.startsWith("$project/") } ?: return null
        val version = TAG.find(address)?.groupValues?.drop(1)?.joinToString(".") ?: return null
        return named(version, project)
    }

    fun named(version: String, project: String) = Release(version, "$project/releases/download/v$version")

    /** Less than a day, because the daily look does not come at the same minute. A clock that was set back counts as due. */
    fun isDue(last: Long, now: Long) = now - last !in 0 until EVERY_MS

    /** @return the version found last, unless it is installed by now or the user passed it over */
    fun offer(found: String?, skipped: String?, own: String): String? = found?.takeIf { it != skipped && isNewer(it, own) }

    fun isNewer(version: String, than: String): Boolean {
        fun parts(text: String) = text.split('.').map { it.toIntOrNull() ?: 0 }
        return parts(version).zip(parts(than)).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
    }

    /** The first word of a file made by sha256sum. */
    fun checksum(text: String): String? = text.trim().substringBefore(' ').lowercase().takeIf(SHA256::matches)

    fun problem(file: ApkIdentity?, own: ApkIdentity): UpdateProblem? = when {
        file == null || file.pkg != own.pkg -> UpdateProblem.OTHER_APP
        file.signers.isEmpty() || file.signers != own.signers -> UpdateProblem.OTHER_SIGNER
        file.versionCode <= own.versionCode -> UpdateProblem.NOT_NEWER
        else -> null
    }
}

sealed interface UpdateResult {
    /** With Shizuku or root the app is replaced while this is on its way, so nobody may be left to see it. */
    data object Installed : UpdateResult

    /** Android asks the user and does the rest. */
    data object Asking : UpdateResult
    data class Refused(val problem: UpdateProblem) : UpdateResult
    data class Failed(val reason: String) : UpdateResult
}

/** Looks for a new version on GitHub and installs it when the user says so. Nothing is sent besides the request itself. */
class AppUpdate @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val environment: EnvironmentRepository,
    private val installer: ApkInstaller,
    private val flags: AppFlags,
) {
    /** The newest release, or null when there is none yet. Fails without a connection. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) {
        val connection = URL("$PROJECT/releases/latest").openConnection() as HttpURLConnection
        connection.limited().instanceFollowRedirects = false
        try {
            // The address alone is enough, and unlike the interface for programs it has no hourly limit.
            when (val code = connection.responseCode) {
                in 300..399 -> UpdateRules.release(connection.getHeaderField("Location"), PROJECT)
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun install(release: Release): UpdateResult = withContext(Dispatchers.IO) {
        val file = flags.updateFile
        try {
            val expected = UpdateRules.checksum(fetch(URL(release.checksum), MAX_TEXT).decodeToString())
            val actual = download(URL(release.apk), file)
            if (expected == null || expected != actual) return@withContext UpdateResult.Refused(UpdateProblem.CHECKSUM)
            UpdateRules.problem(identityOf(file), own())?.let { return@withContext UpdateResult.Refused(it) }
            hand(file)
        } catch (e: IOException) {
            UpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            file.delete()
        }
    }

    private suspend fun hand(file: File): UpdateResult {
        if (Capability.SHELL !in environment.status.value.capabilities) {
            installer.askAndroid(file)
            return UpdateResult.Asking
        }
        flags.set(AppFlags.REOPEN, true)
        val error = installer.install(Uri.fromFile(file), allowDowngrade = false, asPlayStore = false) ?: return UpdateResult.Installed
        flags.set(AppFlags.REOPEN, false)
        if (!ApkInstaller.mustAsk(error)) return UpdateResult.Failed(error)
        installer.askAndroid(file)
        return UpdateResult.Asking
    }

    /** @return the SHA-256 of what arrived */
    internal fun download(from: URL, to: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        to.outputStream().use { out -> read(from, MAX_APK) { chunk, n -> out.write(chunk, 0, n); digest.update(chunk, 0, n) } }
        return digest.digest().hex()
    }

    private fun fetch(from: URL, limit: Long): ByteArray =
        java.io.ByteArrayOutputStream().also { out -> read(from, limit) { chunk, n -> out.write(chunk, 0, n) } }.toByteArray()

    private fun read(from: URL, limit: Long, take: (ByteArray, Int) -> Unit) {
        val connection = from.openConnection().limited()
        if (connection is HttpURLConnection && connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("HTTP ${connection.responseCode}")
        }
        connection.getInputStream().use { input ->
            val chunk = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > limit) throw IOException("the file is too large")
                take(chunk, n)
            }
        }
    }

    private fun <T : URLConnection> T.limited(): T = apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("User-Agent", "Dejima")
    }

    internal fun own(): ApkIdentity {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        return checkNotNull(info.identity())
    }

    internal fun identityOf(file: File): ApkIdentity? =
        context.packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)?.identity()

    private fun android.content.pm.PackageInfo.identity() = ApkIdentity(
        packageName, longVersionCode,
        signingInfo?.apkContentsSigners.orEmpty().mapTo(mutableSetOf()) { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() },
    )

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    companion object {
        const val PROJECT = "https://github.com/kizaki-R/Dejima"
        private const val TIMEOUT_MS = 20_000
        private const val MAX_TEXT = 4_096L
        private const val MAX_APK = 100L * 1024 * 1024
    }
}
