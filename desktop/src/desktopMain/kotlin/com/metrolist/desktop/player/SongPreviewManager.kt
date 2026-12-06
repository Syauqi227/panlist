package com.metrolist.desktop.player

import com.metrolist.desktop.cast.GoogleCastManager
import com.metrolist.desktop.model.DesktopSong
import com.metrolist.desktop.repository.DesktopMusicRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class PreviewState(
    val song: DesktopSong? = null,
    val sourceQueue: List<DesktopSong> = emptyList(),
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val elapsedMs: Long = 0L,
    val durationMs: Long = SongPreviewManager.DEFAULT_PREVIEW_DURATION_MS,
    val errorMessage: String? = null,
) {
    val isActive: Boolean
        get() = song != null && (isLoading || isPlaying)

    val progress: Float
        get() = if (durationMs > 0L) (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val remainingSeconds: Int
        get() = ((durationMs - elapsedMs).coerceAtLeast(0L) + 999L).toInt() / 1000
}

/**
 * Dedicated isolated audio preview controller for song search and playlist song discovery.
 *
 * Uses a separate [VlcAudioPlayer] starting near the chorus/hook (~44% duration) for a short
 * snippet ([DEFAULT_PREVIEW_DURATION_MS]) so main queue, Discord RPC, Windows SMTC, and Recap
 * listening history are never overwritten.
 *
 * Important Windows WASAPI safeguard: multiple LibVLC instances in the same process share one
 * Windows Audio Session (`ISimpleAudioVolume`). Never zero out preview volume to 0 during seek
 * or stop, and always restore the main player's volume when returning to main playback.
 */
class SongPreviewManager(
    private val repository: DesktopMusicRepository,
    private val playbackManager: DesktopPlaybackManager,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val previewPlayerFactory: (CoroutineScope) -> VlcAudioPlayer = { playerScope -> VlcAudioPlayer(playerScope) },
    private val streamUrlResolver: suspend (String) -> String? = { songId -> repository.resolveStreamUrl(songId) },
    private val downloadedFileResolver: suspend (String) -> File? = { songId ->
        repository.downloadManager.getDownloadedAudioFile(songId)
    },
    private val previewDurationMs: Long = DEFAULT_PREVIEW_DURATION_MS,
    private val tickIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
    private val resolveTimeoutMs: Long = DEFAULT_RESOLVE_TIMEOUT_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val released = AtomicBoolean(false)
    private val targetGeneration = AtomicLong(0L)
    private val shouldResumeMainAfterPreview = AtomicBoolean(false)
    private val vlcInitMutex = Mutex()

    @Volatile
    private var previewPlayer: VlcAudioPlayer? = null

    private val _state = MutableStateFlow(PreviewState())
    val state: StateFlow<PreviewState> = _state.asStateFlow()

    private val streamUrlCache = ConcurrentHashMap<String, String>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<String?>>()

    private var previewJob: Job? = null
    private var errorClearJob: Job? = null

    init {
        scope.launch {
            playbackManager.player.volume.collect { vol ->
                val vlc = previewPlayer ?: return@collect
                if (!released.get() && !vlc.isReleased && _state.value.isActive) {
                    val safeVol = vol.coerceIn(0, 100)
                    vlc.setMute(safeVol == 0)
                    vlc.setVolume(safeVol)
                }
            }
        }
    }

    fun togglePreview(song: DesktopSong, sourceQueue: List<DesktopSong> = listOf(song)) {
        if (released.get()) return
        val current = _state.value
        if (current.song?.id == song.id && current.isActive) {
            stopPreview(resumeMainIfNeeded = true)
        } else {
            playPreview(song, sourceQueue)
        }
    }

    fun playPreview(song: DesktopSong, sourceQueue: List<DesktopSong> = listOf(song)) {
        if (released.get()) return

        val gen = targetGeneration.incrementAndGet()
        previewJob?.cancel()
        errorClearJob?.cancel()

        // Pause active main audio cleanly without modifying queue or history, and remember to auto-resume
        val mainWasActive = playbackManager.player.isPlaying.value ||
            playbackManager.isBuffering.value ||
            GoogleCastManager.isConnected.value
        if (mainWasActive) {
            shouldResumeMainAfterPreview.set(true)
            playbackManager.pause()
        }

        val parsedDurationMs = parseDurationTextToMs(song.durationText)
        var startMs = computePreviewStartMs(parsedDurationMs, previewDurationMs)
        var effectiveClipMs = computeEffectiveClipDurationMs(parsedDurationMs, startMs, previewDurationMs)
        val queueSnapshot = if (sourceQueue.isNotEmpty()) sourceQueue else listOf(song)

        _state.value = PreviewState(
            song = song,
            sourceQueue = queueSnapshot,
            isLoading = true,
            isPlaying = false,
            elapsedMs = 0L,
            durationMs = effectiveClipMs,
            errorMessage = null,
        )

        previewJob = scope.launch {
            val mediaLocation = try {
                resolveMediaLocation(song.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }

            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch

            if (mediaLocation.isNullOrBlank()) {
                showErrorAndReset("Preview tidak tersedia untuk '${song.title}'", gen)
                return@launch
            }

            val vlc = getOrCreatePreviewPlayer()
            if (vlc == null || !vlc.isAvailable || !isActive || released.get() || targetGeneration.get() != gen) {
                val msg = if (vlc != null && !vlc.isAvailable) {
                    "LibVLC belum terinstal pada sistem."
                } else {
                    "Gagal menyiapkan pemutar preview."
                }
                showErrorAndReset(msg, gen)
                return@launch
            }

            // Apply live main volume directly (never set to 0 so Windows WASAPI session never mutes Echo)
            val initialVol = playbackManager.player.volume.value.coerceIn(0, 100)
            vlc.setMute(initialVol == 0)
            vlc.setVolume(initialVol)

            vlc.onPlaybackFinished = {
                if (targetGeneration.get() == gen && !released.get()) {
                    scope.launch {
                        if (targetGeneration.get() == gen && !released.get()) {
                            stopPreview(resumeMainIfNeeded = true)
                        }
                    }
                }
            }
            vlc.onPlaybackError = { _ ->
                if (targetGeneration.get() == gen && !released.get()) {
                    streamUrlCache.remove(song.id)
                    scope.launch {
                        if (targetGeneration.get() == gen && !released.get()) {
                            showErrorAndReset("Koneksi bermasalah saat memutar preview.", gen)
                        }
                    }
                }
            }

            vlc.play(
                url = mediaLocation,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                startPositionMs = startMs,
                expectedDurationMs = parsedDurationMs,
            )

            val playbackStarted = withTimeoutOrNull(resolveTimeoutMs) {
                vlc.isPlaying.first { it }
            } != null

            if (!isActive || released.get() || targetGeneration.get() != gen) {
                vlc.stop()
                return@launch
            }

            if (!playbackStarted) {
                vlc.stop()
                streamUrlCache.remove(song.id)
                showErrorAndReset("Gagal memuat preview '${song.title}'.", gen)
                return@launch
            }

            if (parsedDurationMs <= 0L) {
                val realDur = withTimeoutOrNull(350L) {
                    vlc.duration.first { it > 0L }
                }
                if (realDur != null && realDur > 0L) {
                    val refinedStart = computePreviewStartMs(realDur, previewDurationMs)
                    effectiveClipMs = computeEffectiveClipDurationMs(realDur, refinedStart, previewDurationMs)
                    if (abs(refinedStart - startMs) > 6_000L || refinedStart < startMs) {
                        startMs = refinedStart
                        vlc.seekTo(startMs)
                    }
                }
            }

            if (startMs > 2_000L) {
                if (vlc.currentPosition.value < startMs - 5_000L) {
                    vlc.seekTo(startMs)
                }
                withTimeoutOrNull(750L) {
                    vlc.currentPosition.first { it >= startMs - 5_000L }
                }
            }

            if (!isActive || released.get() || targetGeneration.get() != gen) {
                vlc.stop()
                return@launch
            }

            val activeVol = playbackManager.player.volume.value.coerceIn(0, 100)
            vlc.setMute(activeVol == 0)
            vlc.setVolume(activeVol)

            _state.value = PreviewState(
                song = song,
                sourceQueue = queueSnapshot,
                isLoading = false,
                isPlaying = true,
                elapsedMs = 0L,
                durationMs = effectiveClipMs,
                errorMessage = null,
            )

            var activeElapsedMs = 0L
            var lastTickMs = clockMs()
            var volumeReappliedAt250 = false
            var volumeReappliedAt600 = false
            while (isActive && !released.get() && targetGeneration.get() == gen) {
                delay(tickIntervalMs)
                if (!isActive || released.get() || targetGeneration.get() != gen) break

                val nowMs = clockMs()
                val deltaMs = (nowMs - lastTickMs).coerceIn(0L, 500L)
                lastTickMs = nowMs

                if (vlc.isPlaying.value) {
                    activeElapsedMs += deltaMs

                    // Confirm WASAPI audio session volume shortly after stream starts
                    if (!volumeReappliedAt250 && activeElapsedMs >= 250L) {
                        volumeReappliedAt250 = true
                        val liveVol = playbackManager.player.volume.value.coerceIn(0, 100)
                        vlc.setMute(liveVol == 0)
                        vlc.setVolume(liveVol)
                    } else if (!volumeReappliedAt600 && activeElapsedMs >= 600L) {
                        volumeReappliedAt600 = true
                        val liveVol = playbackManager.player.volume.value.coerceIn(0, 100)
                        vlc.setMute(liveVol == 0)
                        vlc.setVolume(liveVol)
                    }

                    val clampedElapsed = activeElapsedMs.coerceAtMost(effectiveClipMs)
                    val cur = _state.value
                    if (cur.song?.id == song.id && cur.isPlaying) {
                        _state.value = cur.copy(
                            elapsedMs = clampedElapsed,
                            durationMs = effectiveClipMs,
                        )
                    }
                    if (activeElapsedMs >= effectiveClipMs) {
                        stopPreview(resumeMainIfNeeded = true)
                        break
                    }
                }
            }
        }
    }

    fun promoteToFullPlayback(
        song: DesktopSong? = _state.value.song,
        sourceQueue: List<DesktopSong>? = null,
    ) {
        val targetSong = song ?: return
        val current = _state.value
        val queueToUse = when {
            !sourceQueue.isNullOrEmpty() -> sourceQueue
            current.song?.id == targetSong.id && current.sourceQueue.isNotEmpty() -> current.sourceQueue
            else -> listOf(targetSong)
        }
        stopPreview(resumeMainIfNeeded = false)
        playbackManager.playSong(targetSong, queueToUse)
    }

    fun stopPreview(resumeMainIfNeeded: Boolean = true) {
        targetGeneration.incrementAndGet()
        previewJob?.cancel()
        errorClearJob?.cancel()
        previewPlayer?.stop()
        _state.value = PreviewState()

        val shouldResume = if (resumeMainIfNeeded) {
            shouldResumeMainAfterPreview.getAndSet(false)
        } else {
            shouldResumeMainAfterPreview.set(false)
            false
        }

        restoreMainPlayerAudio()
        if (shouldResume && !released.get()) {
            playbackManager.resume()
        }
    }

    fun clearError() {
        val cur = _state.value
        if (cur.errorMessage != null && !cur.isActive) {
            _state.value = PreviewState()
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        targetGeneration.incrementAndGet()
        shouldResumeMainAfterPreview.set(false)
        previewJob?.cancel()
        errorClearJob?.cancel()
        scope.cancel()
        inFlightResolutions.clear()
        streamUrlCache.clear()
        val vlc = previewPlayer
        previewPlayer = null
        vlc?.release()
        _state.value = PreviewState()
    }

    fun releaseBlocking(timeoutMs: Long = 350L) {
        if (!released.compareAndSet(false, true)) return
        targetGeneration.incrementAndGet()
        shouldResumeMainAfterPreview.set(false)
        previewJob?.cancel()
        errorClearJob?.cancel()
        scope.cancel()
        inFlightResolutions.clear()
        streamUrlCache.clear()
        val vlc = previewPlayer
        previewPlayer = null
        vlc?.releaseBlocking(timeoutMs)
        _state.value = PreviewState()
    }

    private fun restoreMainPlayerAudio() {
        if (released.get() || playbackManager.player.isReleased) return
        if (!GoogleCastManager.isConnected.value) {
            val savedVol = playbackManager.player.volume.value.coerceIn(0, 100)
            playbackManager.player.setMute(savedVol == 0)
            playbackManager.player.setVolume(savedVol)
        }
    }

    private fun showErrorAndReset(message: String, gen: Long) {
        if (targetGeneration.get() != gen || released.get()) return
        previewPlayer?.stop()
        _state.value = PreviewState(errorMessage = message)

        val shouldResume = shouldResumeMainAfterPreview.getAndSet(false)
        restoreMainPlayerAudio()
        if (shouldResume && !released.get()) {
            playbackManager.resume()
        }

        errorClearJob?.cancel()
        errorClearJob = scope.launch {
            delay(2500L)
            if (targetGeneration.get() == gen && !released.get()) {
                _state.value = PreviewState()
            }
        }
    }

    private suspend fun resolveMediaLocation(songId: String): String? {
        streamUrlCache[songId]?.let { return it }

        val localFile = withContext(Dispatchers.IO) {
            runCatching { downloadedFileResolver(songId) }.getOrNull()
        }
        if (localFile != null && localFile.exists()) {
            val path = localFile.absolutePath
            streamUrlCache[songId] = path
            return path
        }

        val deferred = inFlightResolutions.computeIfAbsent(songId) {
            scope.async(Dispatchers.IO) {
                runCatching { streamUrlResolver(songId) }.getOrNull()
            }
        }

        return try {
            val resolved = deferred.await()?.takeIf { it.isNotBlank() }
            if (resolved != null) {
                streamUrlCache[songId] = resolved
            }
            resolved
        } finally {
            inFlightResolutions.remove(songId, deferred)
        }
    }

    private suspend fun getOrCreatePreviewPlayer(): VlcAudioPlayer? = vlcInitMutex.withLock {
        previewPlayer?.let { existing ->
            if (!existing.isReleased) return existing
        }
        if (released.get()) return null

        val created = withContext(Dispatchers.IO) {
            previewPlayerFactory(scope)
        }
        if (released.get()) {
            created.release()
            return null
        }

        val currentMainVol = playbackManager.player.volume.value.coerceIn(0, 100)
        created.setMute(currentMainVol == 0)
        created.setVolume(currentMainVol)
        previewPlayer = created
        return created
    }

    companion object {
        const val DEFAULT_PREVIEW_DURATION_MS = 25_000L
        private const val DEFAULT_TICK_INTERVAL_MS = 100L
        private const val DEFAULT_RESOLVE_TIMEOUT_MS = 12_000L

        fun parseDurationTextToMs(text: String?): Long {
            if (text.isNullOrBlank()) return 0L
            val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60L + parts[1]) * 1000L
                3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                else -> 0L
            }
        }

        /**
         * Targets the song's chorus/hook (~44% of total duration) while leaving room
         * for the full preview clip before the track finishes.
         */
        fun computePreviewStartMs(
            durationMs: Long,
            previewDurationMs: Long = DEFAULT_PREVIEW_DURATION_MS,
        ): Long = when {
            durationMs <= 0L -> 35_000L
            durationMs <= previewDurationMs + 4_000L ->
                (durationMs * 0.20).toLong().coerceAtMost((durationMs - 5_000L).coerceAtLeast(0L))
            else -> {
                val rawPeak = (durationMs * 0.44).toLong().coerceIn(28_000L, 105_000L)
                rawPeak.coerceAtMost((durationMs - previewDurationMs - 2_000L).coerceAtLeast(0L))
            }
        }

        fun computeEffectiveClipDurationMs(
            durationMs: Long,
            startMs: Long,
            previewDurationMs: Long = DEFAULT_PREVIEW_DURATION_MS,
        ): Long {
            if (durationMs <= 0L) return previewDurationMs
            val remaining = (durationMs - startMs).coerceAtLeast(5_000L)
            return minOf(previewDurationMs, remaining)
        }
    }
}
