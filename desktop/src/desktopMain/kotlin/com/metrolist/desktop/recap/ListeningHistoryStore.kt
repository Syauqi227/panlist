package com.metrolist.desktop.recap

import com.metrolist.desktop.repository.LocalPlaylistStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.util.Properties

/**
 * Persists listening history events per calendar year under `<storageDir>/history/recap_<year>.json`.
 * Uses atomic temp-file replacement and compact JSON encoding to keep disk & heap overhead low.
 */
class ListeningHistoryStore(
    private val storageDir: File = LocalPlaylistStore.getDefaultStorageDir(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    private val historyDir: File = File(storageDir, "history")
    private val stateFile: File = File(historyDir, "recap_state.properties")
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun fileForYear(year: Int): File = File(historyDir, "recap_$year.json")

    suspend fun recordEvent(event: ListeningPlayEvent) {
        if (event.listenedMs <= 0L) return
        val year = Instant.ofEpochMilli(event.playedAtEpochMs).atZone(zoneId).year
        mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    historyDir.mkdirs()
                    val existing = readEventsInternal(year)
                    val updated = YearlyListeningHistoryFile(
                        version = 1,
                        year = year,
                        events = existing + event,
                    )
                    writeFileAtomically(fileForYear(year), json.encodeToString(updated))
                } catch (_: Exception) {
                    // Never disrupt playback on disk write issues
                }
            }
        }
    }

    suspend fun loadEventsForYear(year: Int): List<ListeningPlayEvent> = mutex.withLock {
        withContext(Dispatchers.IO) {
            readEventsInternal(year)
        }
    }

    suspend fun listAvailableYears(): List<Int> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!historyDir.exists() || !historyDir.isDirectory) return@withContext emptyList()
            val files = historyDir.listFiles() ?: return@withContext emptyList()
            val yearRegex = Regex("""^recap_(\d{4})\.json$""")
            files.mapNotNull { file ->
                yearRegex.matchEntire(file.name)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }.distinct().sortedDescending()
        }
    }

    suspend fun getEventCount(year: Int): Int = loadEventsForYear(year).size

    suspend fun getLastAutoShownYear(): Int? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!stateFile.exists()) return@withContext null
            try {
                val props = Properties()
                StringReader(stateFile.readText()).use { props.load(it) }
                props.getProperty("last_auto_shown_year")?.trim()?.toIntOrNull()
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun markAutoShownYear(year: Int) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    historyDir.mkdirs()
                    val props = Properties()
                    if (stateFile.exists()) {
                        runCatching { StringReader(stateFile.readText()).use { props.load(it) } }
                    }
                    props.setProperty("last_auto_shown_year", year.toString())
                    val sw = StringWriter()
                    props.store(sw, "Echo Recap State")
                    writeFileAtomically(stateFile, sw.toString())
                } catch (_: Exception) {
                    // Ignore disk write failure
                }
            }
        }
    }

    private fun readEventsInternal(year: Int): List<ListeningPlayEvent> {
        val file = fileForYear(year)
        if (!file.exists()) return emptyList()
        return try {
            val content = file.readText()
            if (content.isBlank()) return emptyList()
            json.decodeFromString<YearlyListeningHistoryFile>(content).events
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeFileAtomically(target: File, content: String) {
        val tempFile = File(target.parentFile, "${target.name}.tmp")
        tempFile.writeText(content)
        try {
            Files.move(
                tempFile.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            try {
                Files.move(
                    tempFile.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
        }
    }
}
