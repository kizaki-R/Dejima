// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.safety

import com.kizakiworks.dejima.api.Cell
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class SnapshotEntry(
    val owner: String,
    val cell: Cell,
    val before: String?,
    val target: String?,
    val takenAt: Long,
    /** Must be undone on the next boot even if the user did nothing, e.g. a half finished wizard. */
    val transient: Boolean = false,
    /** The start of the phone it was taken in. */
    val boot: Int = 0,
)

/** Entries stay raw here, so one that this version cannot read is kept for the version that can. */
@Serializable
private data class SnapshotFile(val version: Int = 1, val entries: List<JsonElement> = emptyList())

/**
 * Where the original values live. Every write reaches the disk before the system is touched. The directory must be
 * in device-protected storage so it can be read before the first unlock.
 */
open class SnapshotStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    /** A second copy with the same content. */
    private val backup = File(file.parentFile, file.name + ".bak")

    private class Loaded(val entries: List<SnapshotEntry>, val foreign: List<JsonElement>)

    @get:Synchronized
    val entries: List<SnapshotEntry> get() = load().entries

    /** How many entries another version of Dejima has written. */
    @get:Synchronized
    val unreadable: Int get() = load().foreign.size

    fun entriesOf(owner: String): List<SnapshotEntry> = entries.filter { it.owner == owner }

    @Synchronized
    fun update(block: (List<SnapshotEntry>) -> List<SnapshotEntry>) {
        val current = load()
        val next = block(current.entries)
        if (next != current.entries) save(next.map { json.encodeToJsonElement(SnapshotEntry.serializer(), it) } + current.foreign)
    }

    private fun load(): Loaded {
        if (!file.exists() && !backup.exists()) return Loaded(emptyList(), emptyList())
        val raw = try {
            parse(file)
        } catch (e: Exception) {
            // Losing the originals silently would make rollback impossible, so keep the damaged copy for support.
            if (file.exists()) file.copyTo(File(file.parentFile, file.name + ".corrupt"), overwrite = true)
            val saved = runCatching { parse(backup) }.getOrElse { throw SnapshotCorruptedException(e) }
            runCatching { replace(file, backup.readBytes()) }
            saved
        }
        val foreign = mutableListOf<JsonElement>()
        val known = raw.mapNotNull { element ->
            try {
                json.decodeFromJsonElement(SnapshotEntry.serializer(), element)
            } catch (_: IllegalArgumentException) {
                foreign += element
                null
            }
        }
        return Loaded(known, foreign)
    }

    private fun parse(from: File) = json.decodeFromString(SnapshotFile.serializer(), from.readText()).entries

    private fun save(entries: List<JsonElement>) {
        file.parentFile?.mkdirs()
        val bytes = json.encodeToString(SnapshotFile.serializer(), SnapshotFile(entries = entries)).toByteArray()
        replace(file, bytes)
        replace(backup, bytes)
    }

    private fun replace(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use {
            it.write(bytes)
            it.fd.sync()
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

class SnapshotCorruptedException(cause: Throwable) : IOException("snapshot file is damaged", cause)
