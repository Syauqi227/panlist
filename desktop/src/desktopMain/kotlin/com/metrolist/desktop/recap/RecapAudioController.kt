package com.metrolist.desktop.recap

import com.metrolist.desktop.player.VlcAudioPlayer
import com.metrolist.desktop.repository.DesktopMusicRepository
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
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

    private val _activePreviewSongIdFlow = MutableStateFlow<String?>(null)
    val activePreviewSongIdFlow: StateFlow<String?> = _activePreviewSongIdFlow.asStateFlow()

    private val _isPreviewPlayingFlow = MutableStateFlow(false)
    val isPreviewPlayingFlow: StateFlow<Boolean> = _isPreviewPlayingFlow.asStateFlow()

    private fun updatePreviewObservableState(
        songId: String? = activePreviewSongId,
        playing: Boolean = isPreviewActive,
    ) {
        activePreviewSongId = songId
        isPreviewActive = playing
        _activePreviewSongIdFlow.value = songId
        _isPreviewPlayingFlow.value = playing
    }

    @Volatile
    private var lastSentVlcVolume: Int = -1

    @Volatile
    private var lastSentVlcMute: Boolean? = null

    private val streamUrlCache = ConcurrentHashMap<String, String>()
    private val inFlightResolutions = ConcurrentHashMap<String, Deferred<String?>>()
    private val inFlightDiskCaches = ConcurrentHashMap<String, Deferred<File?>>()
    private val resolveMutex = Mutex()
    private val previewCacheDir: File by lazy {
        File(System.getProperty("user.home", "."), ".echo/cache/recap_previews").apply { mkdirs() }
    }

    private var ambientInitJob: Job? = null
    private var previewJob: Job? = null

    fun start() {
        if (released.get() || !started.compareAndSet(false, true)) return

        // Pre-warm isolated LibVLC immediately on overlay open so the very first hovered song
        // (e.g. #1 Top Song) does not pay cold native player initialization latency.
        controllerScope.launch(Dispatchers.IO) {
            if (!released.get()) {
                getOrCreatePreviewPlayer()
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

        // Pre-warm isolated LibVLC instance and prefetch Top 5 local preview files (#1 first!)
        controllerScope.launch(Dispatchers.IO) {
            if (!released.get()) {
                getOrCreatePreviewPlayer()
            }
        }
        controllerScope.launch(Dispatchers.IO) {
            for (song in previewable) {
                if (released.get()) break
                resolveMediaLocation(song.songId)
            }
        }
    }

    fun updatePlaybackTarget(
        slideIndex: Int,
        topSong: RecapSongStat?,
        hoveredSong: RecapSongStat?,
    ) {
        val desired = when (slideIndex) {
            3 -> topSong
            4 -> hoveredSong ?: topSong
            else -> null
        }
        val debounceMs = if (slideIndex == 4 && hoveredSong != null) 120L else 60L
        switchPreviewTarget(desired = desired, debounceMs = debounceMs)
    }

    /**
     * Scroll-friendly preview control for the Steam-style horizontal Recap:
     * passing a non-null [song] pauses ambient BGM and plays its chorus preview;
     * passing `null` stops any active preview and restores ambient BGM.
     */
    fun previewSong(
        song: RecapSongStat?,
        debounceMs: Long = 150L,
    ) {
        switchPreviewTarget(desired = song, debounceMs = debounceMs)
    }

    private fun switchPreviewTarget(
        desired: RecapSongStat?,
        debounceMs: Long,
    ) {
        if (released.get()) return

        val targetSong = desired?.takeIf { isPreviewableSong(it) }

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
        updatePreviewObservableState(songId = targetSong?.songId, playing = false)

        if (targetSong == null) {
            previewJob = controllerScope.launch {
                if (debounceMs > 0L) {
                    delay(160L)
                }
                if (!isActive || released.get() || targetGeneration.get() != gen) return@launch
                previewPlayer?.stop()
                withContext(Dispatchers.IO) {
                    resumeAmbientImmediate()
                }
            }
            return
        }

        previewJob = controllerScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch

            // Resolve stream URL and pre-warmed LibVLC player concurrently
            val mediaDeferred = async(Dispatchers.IO) { resolveMediaLocation(targetSong.songId) }
            val vlcDeferred = async(Dispatchers.IO) { getOrCreatePreviewPlayer() }

            val mediaLocation = mediaDeferred.await()
            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch

            if (mediaLocation.isNullOrBlank()) {
                updatePreviewObservableState(songId = null, playing = false)
                resumeAmbientImmediate()
                return@launch
            }

            val vlc = vlcDeferred.await()
            if (!isActive || released.get() || targetGeneration.get() != gen) return@launch
            if (vlc == null || !vlc.isAvailable) {
                updatePreviewObservableState(songId = null, playing = false)
                withContext(Dispatchers.IO) { resumeAmbientImmediate() }
                return@launch
            }

            // Hold volume at 0 ONLY while seeking to the chorus so 0:00 intro never leaks;
            // never stage with setMute(true) because Windows WASAPI can stick muted.
            updatePreviewObservableState(songId = targetSong.songId, playing = false)
            lastSentVlcVolume = 0
            lastSentVlcMute = isMuted
            vlc.setMute(isMuted)
            vlc.setVolume(0)

            vlc.onPlaybackFinished = {
                if (targetGeneration.get() == gen && !released.get()) {
                    updatePreviewObservableState(songId = null, playing = false)
                    resumeAmbientImmediate()
                }
            }
            vlc.onPlaybackError = { _ ->
                val cachedLoc = streamUrlCache.remove(targetSong.songId)
                if (cachedLoc != null && !cachedLoc.startsWith("http")) {
                    runCatching { File(cachedLoc).delete() }
                }
                if (targetGeneration.get() == gen && !released.get()) {
                    updatePreviewObservableState(songId = null, playing = false)
                    controllerScope.launch(Dispatchers.IO) { resumeAmbientImmediate() }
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
                if (released.get()) vlc.stop()
                return@launch
            }

            if (!playbackStarted) {
                vlc.stop()
                streamUrlCache.remove(targetSong.songId)
                updatePreviewObservableState(songId = null, playing = false)
                withContext(Dispatchers.IO) { resumeAmbientImmediate() }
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

            // VlcAudioPlayer.play() already passes `:start-time` and pendingSeekOnPlayingMs;
            // avoid issuing a redundant second `seekTo` (which flushes LibVLC's HTTP buffer and adds 2-4s delay).
            if (targetStartMs > 2_000L && vlc.currentPosition.value < targetStartMs - 5_000L) {
                withTimeoutOrNull(220L) {
                    vlc.currentPosition.first { it >= targetStartMs - 5_000L }
                }
            }

            if (!isActive || released.get() || targetGeneration.get() != gen) {
                if (released.get()) vlc.stop()
                return@launch
            }

            // Cut ambient BGM right as the preview audio becomes audible so there is no dead-air gap
            withContext(Dispatchers.IO) { pauseAmbientImmediate() }
            updatePreviewObservableState(songId = targetSong.songId, playing = true)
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
        updatePreviewObservableState(songId = null, playing = false)
        pauseAmbientImmediate()
        previewPlayer?.stop()
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        targetGeneration.incrementAndGet()
        updatePreviewObservableState(songId = null, playing = false)
        ambientShouldPlay = false

        ambientInitJob?.cancel()
        previewJob?.cancel()
        controllerScope.cancel()

        inFlightResolutions.clear()
        inFlightDiskCaches.values.forEach { it.cancel() }
        inFlightDiskCaches.clear()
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
    }

    private fun resumeAmbientImmediate() {
        ambientShouldPlay = false
    }

    private fun applyMixGains() {
        if (released.get()) return
        applyPreviewGain(force = false)
    }

    private fun applyAmbientGain() = Unit

    private fun applyPreviewGain(force: Boolean) {
        if (released.get()) return
        val vlc = previewPlayer ?: return
        if (vlc.isReleased) return

        val vlcVol = if (!isPreviewActive) {
            0
        } else {
            computeVlcPreviewVolume(
                masterVolume = (masterVolume * PREVIEW_SOFT_SCALE).coerceIn(0f, 1f),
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

    private fun getCachedPreviewFile(songId: String): File? {
        val safeName = songId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        if (safeName.isBlank()) return null
        val file = File(previewCacheDir, "$safeName.webm")
        return file.takeIf { it.exists() && it.length() > 32_768L }
    }

    private fun readRangeSlice(streamUrl: String, start: Int, endInclusive: Int, dest: ByteArray): Boolean {
        val conn = (URI.create(streamUrl).toURL().openConnection() as HttpURLConnection).apply {
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            setRequestProperty("Range", "bytes=$start-$endInclusive")
            connectTimeout = 5_000
            readTimeout = 8_000
        }
        return try {
            if (conn.responseCode != 206) return false
            val expected = endInclusive - start + 1
            var offset = start
            var remaining = expected
            conn.inputStream.use { input ->
                while (remaining > 0) {
                    val n = input.read(dest, offset, remaining)
                    if (n <= 0) break
                    offset += n
                    remaining -= n
                }
            }
            remaining == 0
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadParallelToDisk(songId: String, streamUrl: String): File? = coroutineScope {
        getCachedPreviewFile(songId)?.let { existing ->
            streamUrlCache[songId] = existing.absolutePath
            return@coroutineScope existing
        }
        val safeName = songId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        if (safeName.isBlank()) return@coroutineScope null

        val firstEnd = 262_143 // 256 KB initial probe + header chunk
        val probeConn = (URI.create(streamUrl).toURL().openConnection() as HttpURLConnection).apply {
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            setRequestProperty("Range", "bytes=0-$firstEnd")
            connectTimeout = 5_000
            readTimeout = 8_000
        }
        val bytes: ByteArray
        val firstReadCount: Int
        try {
            if (probeConn.responseCode != 206) return@coroutineScope null
            val totalLong = probeConn.getHeaderField("Content-Range")
                ?.substringAfterLast('/')
                ?.toLongOrNull() ?: return@coroutineScope null
            // Skip disk cache for oversized tracks (> 14 MB, e.g. long podcasts/mixes)
            if (totalLong !in 32_769L..14_000_000L) return@coroutineScope null
            val total = totalLong.toInt()
            bytes = ByteArray(total)
            val cap = minOf(firstEnd + 1, total)
            var pos = 0
            probeConn.inputStream.use { input ->
                while (pos < cap) {
                    val n = input.read(bytes, pos, cap - pos)
                    if (n <= 0) break
                    pos += n
                }
            }
            if (pos < cap) return@coroutineScope null
            firstReadCount = pos
        } finally {
            probeConn.disconnect()
        }

        val total = bytes.size
        if (firstReadCount < total) {
            val rem = total - firstReadCount
            val workers = 2
            val sliceSize = (rem + workers - 1) / workers
            val jobs = (0 until workers).mapNotNull { w ->
                val s = firstReadCount + w * sliceSize
                if (s >= total) null
                else {
                    val e = minOf(s + sliceSize - 1, total - 1)
                    async(Dispatchers.IO) {
                        readRangeSlice(streamUrl, s, e, bytes) || readRangeSlice(streamUrl, s, e, bytes)
                    }
                }
            }
            if (!jobs.awaitAll().all { it }) return@coroutineScope null
        }

        previewCacheDir.mkdirs()
        val partFile = File(previewCacheDir, "$safeName.${System.nanoTime()}.part")
        val finalFile = File(previewCacheDir, "$safeName.webm")
        try {
            Files.write(partFile.toPath(), bytes)
            Files.move(partFile.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            streamUrlCache[songId] = finalFile.absolutePath
            val cachedFiles = previewCacheDir.listFiles { f -> f.isFile && f.name.endsWith(".webm") }
            if (cachedFiles != null && cachedFiles.size > 24) {
                cachedFiles.sortedBy { it.lastModified() }
                    .take(cachedFiles.size - 24)
                    .forEach { runCatching { it.delete() } }
            }
            finalFile
        } catch (_: Throwable) {
            runCatching { partFile.delete() }
            null
        }
    }

    private suspend fun ensureStreamUrlResolved(songId: String): String? {
        getCachedPreviewFile(songId)?.let { cached ->
            val path = cached.absolutePath
            streamUrlCache[songId] = path
            return path
        }
        val localFile = withContext(Dispatchers.IO) {
            runCatching { repository.downloadManager.getDownloadedAudioFile(songId) }.getOrNull()
        }
        if (localFile != null && localFile.exists()) {
            val path = localFile.absolutePath
            streamUrlCache[songId] = path
            return path
        }
        streamUrlCache[songId]?.takeIf { it.isNotBlank() }?.let { return it }

        val deferred = inFlightResolutions.computeIfAbsent(songId) {
            controllerScope.async(Dispatchers.IO) {
                resolveMutex.withLock {
                    getCachedPreviewFile(songId)?.absolutePath
                        ?: streamUrlCache[songId]
                        ?: run {
                            val first = runCatching { repository.resolveStreamUrl(songId) }.getOrNull()
                                ?.takeIf { it.isNotBlank() }
                            if (first != null) {
                                first
                            } else {
                                delay(250L)
                                runCatching { repository.resolveStreamUrl(songId) }.getOrNull()
                                    ?.takeIf { it.isNotBlank() }
                            }
                        }
                }
            }
        }
        return try {
            deferred.await()?.takeIf { it.isNotBlank() }?.also { resolved ->
                streamUrlCache[songId] = resolved
            }
        } finally {
            inFlightResolutions.remove(songId, deferred)
        }
    }

    private suspend fun resolveMediaLocation(songId: String): String? {
        getCachedPreviewFile(songId)?.let { cached ->
            val path = cached.absolutePath
            streamUrlCache[songId] = path
            return path
        }
        val urlOrPath = ensureStreamUrlResolved(songId) ?: return null
        if (!urlOrPath.startsWith("http")) return urlOrPath

        val diskDeferred = inFlightDiskCaches.computeIfAbsent(songId) {
            controllerScope.async(Dispatchers.IO) {
                try {
                    runCatching { downloadParallelToDisk(songId, urlOrPath) }.getOrNull()
                } finally {
                    inFlightDiskCaches.remove(songId)
                }
            }
        }
        return diskDeferred.await()?.absolutePath ?: urlOrPath
    }

    private suspend fun getOrCreatePreviewPlayer(): VlcAudioPlayer? = vlcInitMutex.withLock {
        previewPlayer?.let { existing ->
            if (!existing.isReleased) return existing
        }
        if (released.get()) return null

        val created = withContext(Dispatchers.IO) {
            VlcAudioPlayer(scope = controllerScope, networkCachingMs = 450)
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
        const val PREVIEW_SOFT_SCALE = 0.55f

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
                !song.songId.contains('|')
    }
}
