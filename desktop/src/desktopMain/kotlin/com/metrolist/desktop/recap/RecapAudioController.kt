package com.metrolist.desktop.recap

import com.metrolist.desktop.player.VlcAudioPlayer
import com.metrolist.desktop.repository.DesktopMusicRepository
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Isolated hybrid audio mixer for Echo Recap.
 *
 * Plays the bundled offline ambient loop (`recap_bg_upbeat_synth.wav`) on Slides 1–3 and 6–8
 * (plus fallback on Slides 4–5 when no real song preview is available) via Java Sound `Clip`,
 * and switches cleanly to an isolated `VlcAudioPlayer` preview starting at the song's chorus/peak
 * (~46% duration) on Slides 4–5 and Slide 5 `#2–#5` hover without touching main queue, Discord RPC,
 * Windows SMTC, or history tracking.
 */
class RecapAudioController(
    private val repository: DesktopMusicRepository,
) {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val released = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val targetGeneration = AtomicLong(0L)

    @Volatile
    private var masterVolume: Float = DEFAULT_MASTER_VOLUME

    @Volatile
    private var isMuted: Boolean = false

    @Volatile
    private var isDucked: Boolean = false

    @Volatile
    private var currentDuckFactor: Float = 1.0f

    @Volatile
    private var ambientShouldPlay: Boolean = true

    @Volatile
    private var ambientClip: Clip? = null

    @Volatile
    private var ambientGainControl: FloatControl? = null

    @Volatile
    private var previewPlayer: VlcAudioPlayer? = null
    private val vlcInitMutex = Mutex()

    @Volatile
    private var activePreviewSongId: String? = null

    @Volatile
    private var isPreviewActive: Boolean = false

    @Volatile
    private var lastSentVlcVolume: Int = -1

    @Volatile
    private var lastSentVlcMute: Boolean? = null

    private val streamUrlCache = ConcurrentHashMap<String, String>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<String?>>()

    private var ambientInitJob: Job? = null
    private var previewJob: Job? = null

    fun start() {
        if (released.get() || !started.compareAndSet(false, true)) return

        ambientInitJob = controllerScope.launch(Dispatchers.IO) {
            val stream = RecapAudioController::class.java.classLoader
                ?.getResourceAsStream(AMBIENT_RESOURCE_PATH)
                ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(AMBIENT_RESOURCE_PATH)
                ?: return@launch

            var openedClip: Clip? = null
            try {
                val bytes = stream.use { it.readBytes() }
                if (released.get() || bytes.isEmpty()) return@launch

                val bais = ByteArrayInputStream(bytes)
                val audioInput = AudioSystem.getAudioInputStream(bais)
                val clip = AudioSystem.getClip()
                openedClip = clip
                audioInput.use { ais ->
                    clip.open(ais)
                }

                if (released.get()) {
                    runCatching { clip.close() }
                    return@launch
                }

                val gainCtrl = if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    clip.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl
                } else {
                    null
                }

                ambientGainControl = gainCtrl
                ambientClip = clip
                applyAmbientGain()

                if (ambientShouldPlay && !released.get()) {
                    clip.loop(Clip.LOOP_CONTINUOUSLY)
                }
            } catch (_: Throwable) {
                // Headless or audio-less system fallback: remain clean no-op
                runCatching { openedClip?.close() }
            }
        }
    }

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        applyMixGains()
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        applyMixGains()
    }

    fun setDucked(ducked: Boolean) {
        if (isDucked == ducked) return
        isDucked = ducked
        currentDuckFactor = if (ducked) PAUSE_DUCK_MULTIPLIER else 1.0f
        applyMixGains()
    }

    fun prefetchTopSong(song: RecapSongStat?) {
        prefetchTopSongs(listOfNotNull(song))
    }

    fun prefetchTopSongs(songs: List<RecapSongStat>) {
        if (released.get()) return
        val previewable = songs.take(5).filter { isPreviewableSong(it) }
        if (previewable.isEmpty()) return

        // Pre-warm isolated LibVLC instance while user is still on Slides 1–3
        controllerScope.launch(Dispatchers.IO) {
            if (!released.get()) {
                getOrCreatePreviewPlayer()
            }
        }

        // Prefetch local/remote media locations for all Top 5 tracks in parallel
        previewable.forEach { song ->
            controllerScope.launch(Dispatchers.IO) {
                if (!released.get()) {
                    resolveMediaLocation(song.songId)
                }
            }
        }
    }

    fun updatePlaybackTarget(
        slideIndex: Int,
        topSong: RecapSongStat?,
        hoveredSong: RecapSongStat?,
    ) {
        if (released.get()) return

        val desired = when (slideIndex) {
            3 -> topSong
            4 -> hoveredSong ?: topSong
            else -> null
        }
        val targetSong = desired?.takeIf { isPreviewableSong(it) }

        // Keep Slide 4 <-> Slide 5 transition completely seamless when target song matches
        if (targetSong != null &&
            targetSong.songId == activePreviewSongId &&
            (isPreviewActive || previewJob?.isActive == true)
        ) {
            return
        }
        if (targetSong == null &&
            activePreviewSongId == null &&
            !isPreviewActive &&
            ambientShouldPlay
        ) {
            return
        }

        val gen = targetGeneration.incrementAndGet()
        previewJob?.cancel()
        activePreviewSongId = targetSong?.songId

        if (targetSong == null) {
            previewPlayer?.stop()
            isPreviewActive = false
            resumeAmbientImmediate()
            return
        }

        // Stop BG ambient immediately (< 10ms) upon entering Slide 4 or Slide 5
        pauseAmbientImmediate()

        val debounceMs = if (slideIndex == 4 && hoveredSong != null) 120L else 60L

        previewJob = controllerScope.launch {
            delay(debounceMs)
            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch

            val mediaLocation = resolveMediaLocation(targetSong.songId)
            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch

            if (mediaLocation.isNullOrBlank()) {
                isPreviewActive = false
                resumeAmbientImmediate()
                return@launch
            }

            val vlc = getOrCreatePreviewPlayer()
            if (vlc == null || !vlc.isAvailable || released.get() || targetGeneration.get() != gen) {
                isPreviewActive = false
                resumeAmbientImmediate()
                return@launch
            }

            // Hold volume at 0 ONLY while seeking to the chorus so 0:00 intro never leaks;
            // never stage with setMute(true) because Windows WASAPI can stick muted.
            isPreviewActive = false
            lastSentVlcVolume = 0
            lastSentVlcMute = isMuted
            vlc.setMute(isMuted)
            vlc.setVolume(0)

            vlc.onPlaybackFinished = {
                if (targetGeneration.get() == gen && !released.get()) {
                    isPreviewActive = false
                    resumeAmbientImmediate()
                }
            }
            vlc.onPlaybackError = { _ ->
                if (targetGeneration.get() == gen && !released.get()) {
                    isPreviewActive = false
                    resumeAmbientImmediate()
                }
            }

            var targetStartMs = computePreviewStartMs(targetSong.durationMs)
            vlc.play(
                url = mediaLocation,
                title = targetSong.title,
                artist = targetSong.artist,
                thumbnailUrl = targetSong.thumbnailUrl,
                startPositionMs = targetStartMs,
                expectedDurationMs = targetSong.durationMs,
            )

            val playbackStarted = withTimeoutOrNull(10_000L) {
                vlc.isPlaying.first { it }
            } != null

            if (!isActive || released.get() || targetGeneration.get() != gen) {
                vlc.stop()
                return@launch
            }

            if (!playbackStarted) {
                vlc.stop()
                isPreviewActive = false
                resumeAmbientImmediate()
                return@launch
            }

            // If recorded duration was unknown (0), refine chorus timestamp using VLC's real track length
            if (targetSong.durationMs <= 0L) {
                val realDur = withTimeoutOrNull(350L) {
                    vlc.duration.first { it > 0L }
                }
                if (realDur != null && realDur > 0L) {
                    val refined = computePreviewStartMs(realDur)
                    if (abs(refined - targetStartMs) > 8_000L) {
                        targetStartMs = refined
                        vlc.seekTo(targetStartMs)
                    }
                }
            }

            // Ensure playback position actually jumped to the peak/chorus before raising volume
            if (targetStartMs > 2_000L) {
                if (vlc.currentPosition.value < targetStartMs - 5_000L) {
                    vlc.seekTo(targetStartMs)
                }
                withTimeoutOrNull(750L) {
                    vlc.currentPosition.first { it >= targetStartMs - 5_000L }
                }
            }

            if (!isActive || released.get() || targetGeneration.get() != gen) {
                vlc.stop()
                return@launch
            }

            isPreviewActive = true
            applyPreviewGain(force = true)

            // Re-apply once more after 250ms in case Windows WASAPI finishes audio session init slightly late
            delay(250L)
            if (isActive && !released.get() && targetGeneration.get() == gen && isPreviewActive) {
                applyPreviewGain(force = true)
            }
        }
    }

    fun stopAllImmediate() {
        targetGeneration.incrementAndGet()
        previewJob?.cancel()
        isPreviewActive = false
        activePreviewSongId = null
        pauseAmbientImmediate()
        previewPlayer?.stop()
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        targetGeneration.incrementAndGet()
        isPreviewActive = false
        activePreviewSongId = null
        ambientShouldPlay = false

        ambientInitJob?.cancel()
        previewJob?.cancel()
        controllerScope.cancel()

        inFlightResolutions.clear()
        streamUrlCache.clear()

        val clipToClose = ambientClip
        ambientClip = null
        ambientGainControl = null

        val vlcToRelease = previewPlayer
        previewPlayer = null

        if (clipToClose != null) {
            Thread(
                {
                    runCatching { clipToClose.stop() }
                    runCatching { clipToClose.flush() }
                    runCatching { clipToClose.close() }
                },
                "RecapAudio-Release",
            ).apply {
                isDaemon = true
                start()
            }
        }
        vlcToRelease?.release()
    }

    private fun pauseAmbientImmediate() {
        ambientShouldPlay = false
        ambientClip?.let { clip ->
            runCatching {
                clip.stop()
                clip.flush()
            }
        }
    }

    private fun resumeAmbientImmediate() {
        if (released.get()) return
        ambientShouldPlay = true
        ambientClip?.let { clip ->
            runCatching {
                applyAmbientGain()
                if (!clip.isRunning) {
                    clip.loop(Clip.LOOP_CONTINUOUSLY)
                }
            }
        }
    }

    private fun applyMixGains() {
        if (released.get()) return
        applyAmbientGain()
        applyPreviewGain(force = false)
    }

    private fun applyAmbientGain() {
        if (released.get()) return
        val shapedMaster = if (isMuted) 0f else shapeSliderVolume(masterVolume) * currentDuckFactor
        val ambientLinear = if (ambientShouldPlay) {
            (shapedMaster * AMBIENT_HEADROOM_SCALE).coerceIn(0f, 1f)
        } else {
            0f
        }
        ambientGainControl?.let { ctrl ->
            runCatching {
                ctrl.value = linearToDecibels(ambientLinear, ctrl.minimum, ctrl.maximum)
            }
        }
    }

    private fun applyPreviewGain(force: Boolean) {
        if (released.get()) return
        val vlc = previewPlayer ?: return
        if (vlc.isReleased) return

        val vlcVol = if (!isPreviewActive) {
            0
        } else {
            computeVlcPreviewVolume(
                masterVolume = masterVolume,
                muted = isMuted,
                ducked = isDucked,
            )
        }
        val vlcMute = isMuted

        if (force || vlcMute != lastSentVlcMute) {
            lastSentVlcMute = vlcMute
            vlc.setMute(vlcMute)
        }
        if (force || vlcVol != lastSentVlcVolume) {
            lastSentVlcVolume = vlcVol
            vlc.setVolume(vlcVol)
        }
    }

    private suspend fun resolveMediaLocation(songId: String): String? {
        streamUrlCache[songId]?.let { return it }

        val localFile = withContext(Dispatchers.IO) {
            runCatching { repository.downloadManager.getDownloadedAudioFile(songId) }.getOrNull()
        }
        if (localFile != null && localFile.exists()) {
            val path = localFile.absolutePath
            streamUrlCache[songId] = path
            return path
        }

        val deferred = inFlightResolutions.computeIfAbsent(songId) {
            controllerScope.async(Dispatchers.IO) {
                runCatching { repository.resolveStreamUrl(songId) }.getOrNull()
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
            VlcAudioPlayer(scope = controllerScope)
        }

        if (released.get()) {
            created.release()
            return null
        }

        lastSentVlcVolume = 0
        lastSentVlcMute = isMuted
        created.setMute(isMuted)
        created.setVolume(0)
        previewPlayer = created
        return created
    }

    companion object {
        const val AMBIENT_RESOURCE_PATH = "audio/recap_bg_upbeat_synth.wav"
        const val DEFAULT_MASTER_VOLUME = 0.70f
        const val PAUSE_DUCK_MULTIPLIER = 0.35f
        const val AMBIENT_HEADROOM_SCALE = 0.72f
        const val PREVIEW_HEADROOM_SCALE = 0.72f

        fun smoothstep(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }

        fun perceptualFade(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            if (x <= 0f) return 0f
            if (x >= 1f) return 1f
            val s = smoothstep(x)
            val minLin = 0.007943f // 10^(-42 / 20)
            val expGain = minLin * (1f / minLin).pow(s)
            val antiClickToe = (x / 0.12f).coerceIn(0f, 1f)
            return (expGain * antiClickToe).coerceIn(0f, 1f)
        }

        fun shapeSliderVolume(linear: Float): Float = linear.coerceIn(0f, 1f).pow(1.5f)

        /**
         * Maps Recap's 0..1 master volume to LibVLC's 0..100 integer volume, compensating for
         * LibVLC's steep internal cubic attenuation curve so 70% default plays loud and clear (~88).
         */
        fun computeVlcPreviewVolume(
            masterVolume: Float,
            muted: Boolean,
            ducked: Boolean,
        ): Int {
            if (muted) return 0
            val clamped = masterVolume.coerceIn(0f, 1f)
            if (clamped <= 0.001f) return 0
            val effective = if (ducked) clamped * PAUSE_DUCK_MULTIPLIER else clamped
            return (effective.pow(0.35f) * 100f).roundToInt().coerceIn(0, 100)
        }

        /**
         * Targets the song's main chorus/peak (~46% of total duration) so previews
         * never start from the intro (`0:00`).
         */
        fun computePreviewStartMs(durationMs: Long): Long = when {
            durationMs <= 0L -> 55_000L
            durationMs < 45_000L -> (durationMs * 0.45).toLong().coerceAtLeast(5_000L)
            else -> {
                val rawPeak = (durationMs * 0.46).toLong().coerceIn(38_000L, 110_000L)
                rawPeak.coerceAtMost((durationMs - 18_000L).coerceAtLeast(0L))
            }
        }

        fun computeEffectiveLinearGain(
            masterVolume: Float,
            muted: Boolean,
            ducked: Boolean,
        ): Float {
            if (muted) return 0f
            val clamped = masterVolume.coerceIn(0f, 1f)
            return if (ducked) clamped * PAUSE_DUCK_MULTIPLIER else clamped
        }

        fun linearToDecibels(
            linear: Float,
            minDb: Float,
            maxDb: Float,
        ): Float {
            if (linear <= 0.001f) return minDb
            val db = (20.0 * log10(linear.toDouble())).toFloat()
            return db.coerceIn(minDb, maxDb)
        }

        fun isPreviewableSong(song: RecapSongStat?): Boolean =
            song != null &&
                song.songId.isNotBlank() &&
                !song.songId.contains('|') &&
                !song.songId.startsWith("sample_")
    }
}
