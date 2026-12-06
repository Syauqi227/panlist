package com.metrolist.desktop.recap

import com.metrolist.desktop.model.DesktopSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tracks active playback time for the current song while excluding paused and buffering intervals.
 * Commits at most one [ListeningPlayEvent] per play session once the minimum listening threshold is met.
 */
class ListeningSessionTracker(
    private val store: ListeningHistoryStore,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val minCommitDurationMs: Long = 30_000L,
) {
    private data class SessionState(
        val song: DesktopSong,
        var expectedDurationMs: Long,
        val startedAtEpochMs: Long,
        var accumulatedPlayMs: Long = 0L,
        var activePlaySinceMs: Long? = null,
        var hasCommitted: Boolean = false,
    )

    private val lock = Any()
    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var activeSession: SessionState? = null
    private var pendingWriteJob: Job? = null

    fun onTrackSelected(
        song: DesktopSong,
        expectedDurationMs: Long,
        isCurrentlyActive: Boolean = false,
    ) {
        synchronized(lock) {
            finalizeCurrentSessionLocked(completed = false)?.let { enqueueWriteLocked(it) }
            val now = clockMs()
            activeSession = SessionState(
                song = song,
                expectedDurationMs = expectedDurationMs.coerceAtLeast(0L),
                startedAtEpochMs = now,
                accumulatedPlayMs = 0L,
                activePlaySinceMs = if (isCurrentlyActive) now else null,
                hasCommitted = false,
            )
        }
    }

    fun onPlaybackStateChanged(isPlaying: Boolean, isBuffering: Boolean) {
        val activeNow = isPlaying && !isBuffering
        synchronized(lock) {
            val session = activeSession ?: return
            val since = session.activePlaySinceMs
            if (activeNow && since == null) {
                session.activePlaySinceMs = clockMs()
            } else if (!activeNow && since != null) {
                accumulateSliceLocked(session, clockMs())
                session.activePlaySinceMs = null
            }
        }
    }

    fun onDurationKnown(durationMs: Long) {
        if (durationMs <= 0L) return
        synchronized(lock) {
            val session = activeSession ?: return
            if (session.expectedDurationMs <= 0L) {
                session.expectedDurationMs = durationMs
            }
        }
    }

    fun onTrackFinished() {
        flushCurrentAsync(completed = true)
    }

    fun flushCurrentAsync(completed: Boolean = false) {
        synchronized(lock) {
            finalizeCurrentSessionLocked(completed = completed)?.let { enqueueWriteLocked(it) }
        }
    }

    fun snapshotInProgressEvent(): ListeningPlayEvent? = synchronized(lock) {
        val session = activeSession ?: return@synchronized null
        if (session.hasCommitted) return@synchronized null
        val now = clockMs()
        val capMs = maxSessionDurationMs(session.expectedDurationMs)
        val liveSlice = session.activePlaySinceMs?.let { (now - it).coerceIn(0L, capMs) } ?: 0L
        val effectiveMs = (session.accumulatedPlayMs + liveSlice).coerceAtMost(capMs)
        if (effectiveMs < effectiveThresholdMs(session.expectedDurationMs)) return@synchronized null
        ListeningPlayEvent(
            songId = session.song.id,
            title = session.song.title,
            artist = session.song.artist,
            album = session.song.album,
            thumbnailUrl = session.song.thumbnailUrl,
            listenedMs = effectiveMs,
            durationMs = session.expectedDurationMs,
            playedAtEpochMs = session.startedAtEpochMs,
            completed = false,
        )
    }

    fun flushBlocking(timeoutMs: Long = 200L) {
        val jobToWait: Job? = synchronized(lock) {
            val pendingEvent = finalizeCurrentSessionLocked(completed = false)
            if (pendingEvent != null) {
                enqueueWriteLocked(pendingEvent)
            } else {
                pendingWriteJob
            }
        }
        if (jobToWait == null) return
        try {
            runBlocking {
                withTimeoutOrNull(timeoutMs) {
                    jobToWait.join()
                }
            }
        } catch (_: Throwable) {
            // Never delay app shutdown
        }
    }

    private fun enqueueWriteLocked(event: ListeningPlayEvent): Job {
        val prev = pendingWriteJob
        val next = scope.launch(writeDispatcher) {
            prev?.join()
            store.recordEvent(event)
        }
        pendingWriteJob = next
        return next
    }

    private fun finalizeCurrentSessionLocked(completed: Boolean): ListeningPlayEvent? {
        val session = activeSession ?: return null
        val now = clockMs()
        if (session.activePlaySinceMs != null) {
            accumulateSliceLocked(session, now)
            session.activePlaySinceMs = null
        }

        if (session.hasCommitted) {
            activeSession = null
            return null
        }

        val threshold = effectiveThresholdMs(session.expectedDurationMs)
        val capMs = maxSessionDurationMs(session.expectedDurationMs)
        val finalListenedMs = session.accumulatedPlayMs.coerceAtMost(capMs)
        session.hasCommitted = true
        activeSession = null

        if (finalListenedMs < threshold) {
            return null
        }

        return ListeningPlayEvent(
            songId = session.song.id,
            title = session.song.title,
            artist = session.song.artist,
            album = session.song.album,
            thumbnailUrl = session.song.thumbnailUrl,
            listenedMs = finalListenedMs,
            durationMs = session.expectedDurationMs,
            playedAtEpochMs = session.startedAtEpochMs,
            completed = completed,
        )
    }

    private fun accumulateSliceLocked(session: SessionState, nowMs: Long) {
        val since = session.activePlaySinceMs ?: return
        val maxCap = maxSessionDurationMs(session.expectedDurationMs)
        val delta = (nowMs - since).coerceIn(0L, maxCap)
        session.accumulatedPlayMs = (session.accumulatedPlayMs + delta).coerceAtMost(maxCap)
    }

    private fun effectiveThresholdMs(expectedDurationMs: Long): Long {
        return if (expectedDurationMs in 1L..59_999L) {
            maxOf(10_000L, expectedDurationMs / 2L)
        } else {
            minCommitDurationMs
        }
    }

    private fun maxSessionDurationMs(expectedDurationMs: Long): Long {
        return if (expectedDurationMs > 0L) {
            maxOf(expectedDurationMs * 2L, 600_000L)
        } else {
            3_600_000L
        }
    }
}
