package com.metrolist.desktop

import com.metrolist.desktop.model.DesktopSong
import com.metrolist.desktop.player.DesktopPlaybackManager
import com.metrolist.desktop.player.SongPreviewManager
import com.metrolist.desktop.player.VlcAudioPlayer
import com.metrolist.desktop.repository.DesktopMusicRepository
import com.metrolist.desktop.repository.LastPlaybackStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SongPreviewManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newTestPlayer(): VlcAudioPlayer {
        return VlcAudioPlayer().apply {
            suppressNativeCallsForTest = true
            testIsAvailableOverride = true
        }
    }

    private suspend fun waitUntil(timeoutMs: Long = 3000L, label: () -> String = { "Condition" }, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(15)
        }
        fail("${label()} was not met within ${timeoutMs}ms")
    }

    @Test
    fun testPreviewTimestampAndDurationMath() {
        assertEquals(210_000L, SongPreviewManager.parseDurationTextToMs("3:30"))
        assertEquals(3_725_000L, SongPreviewManager.parseDurationTextToMs("1:02:05"))
        assertEquals(0L, SongPreviewManager.parseDurationTextToMs(""))
        assertEquals(0L, SongPreviewManager.parseDurationTextToMs(null))

        val normalStart = SongPreviewManager.computePreviewStartMs(210_000L)
        assertTrue("Chorus start should be ~44% (around 92.4s), was $normalStart", normalStart in 85_000L..100_000L)
        assertTrue("Must leave full 25s preview room before track end", normalStart + 25_000L <= 210_000L)

        val shortTrackStart = SongPreviewManager.computePreviewStartMs(20_000L)
        assertEquals(4_000L, shortTrackStart)
        assertEquals(16_000L, SongPreviewManager.computeEffectiveClipDurationMs(20_000L, shortTrackStart))

        assertEquals(35_000L, SongPreviewManager.computePreviewStartMs(0L))
        assertEquals(25_000L, SongPreviewManager.computeEffectiveClipDurationMs(0L, 35_000L))
    }

    @Test
    fun testPreviewPreservesVolumeAndAutoResumesMainOnStop() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_isolation_store"))

        val mainSong1 = DesktopSong("main_1", "Main Track 1", "Main Artist", "3:40")
        val mainSong2 = DesktopSong("main_2", "Main Track 2", "Main Artist", "4:00")
        val searchSong = DesktopSong("search_1", "Searched Chorus Song", "Search Artist", "3:30")
        val searchResults = listOf(searchSong, mainSong2)

        mainPlayer.setVolume(78)

        val manager = DesktopPlaybackManager(
            player = mainPlayer,
            repository = repo,
            lastPlaybackStore = store,
            streamUrlResolver = { id -> "https://example.test/main/$id" },
            debounceDelayMs = 0L,
        )

        val previewManager = SongPreviewManager(
            repository = repo,
            playbackManager = manager,
            previewPlayerFactory = { previewPlayer },
            streamUrlResolver = { id -> "https://example.test/preview/$id" },
            downloadedFileResolver = { null },
            previewDurationMs = 5_000L,
            tickIntervalMs = 20L,
        ).also { pm ->
            manager.onBeforePlaybackStart = { pm.stopPreview(resumeMainIfNeeded = false) }
        }

        // 1. Start full playback on main player
        manager.playSong(mainSong1, listOf(mainSong1, mainSong2))
        waitUntil(label = { "Main player media ready" }) { mainPlayer.hasPlayableMedia.value }
        mainPlayer.handleVlcPlaying()
        assertTrue(mainPlayer.isPlaying.value)

        // 2. Click a song in search -> starts preview with non-zero volume, pauses main, preserves queue
        previewManager.togglePreview(searchSong, searchResults)
        assertFalse("Main player should pause when preview starts", mainPlayer.isPlaying.value)
        assertEquals("Main current song must remain untouched", mainSong1.id, manager.currentSong.value?.id)
        assertEquals("Main queue must remain untouched", listOf(mainSong1.id, mainSong2.id), manager.queue.value.map { it.id })

        waitUntil(label = { "Preview player media ready" }) { previewPlayer.hasPlayableMedia.value }
        assertEquals("Preview player must inherit main volume (never 0)", 78, previewPlayer.volume.value)
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview state active" }) { previewManager.state.value.isPlaying }

        assertEquals(searchSong.id, previewManager.state.value.song?.id)
        assertEquals("Preview volume must remain 78 while playing", 78, previewPlayer.volume.value)
        assertTrue("Preview should seek past 0:00 to chorus", previewPlayer.currentPosition.value > 20_000L)

        // 3. Click the same song again -> stops preview AND resumes main song with volume intact
        previewManager.togglePreview(searchSong, searchResults)
        assertNull(previewManager.state.value.song)
        assertFalse(previewManager.state.value.isActive)
        assertFalse(previewPlayer.isPlaying.value)
        assertEquals("Main player volume must remain 78 after preview stops", 78, mainPlayer.volume.value)

        // Simulate LibVLC confirming resumed main playback (if userPaused were still true, handleVlcPlaying would ignore it)
        mainPlayer.handleVlcPlaying()
        assertTrue("Main player must auto-resume after stopping preview", mainPlayer.isPlaying.value)

        // 4. Start preview again, then explicitly resume main playback -> preview stops cleanly
        previewManager.togglePreview(searchSong, searchResults)
        waitUntil(label = { "Preview player restarted" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview state active again" }) { previewManager.state.value.isPlaying }

        manager.resume()
        assertNull("Resuming main playback must stop active preview", previewManager.state.value.song)
        assertFalse(previewPlayer.isPlaying.value)

        previewManager.release()
        mainPlayer.release()
    }

    @Test
    fun testPreviewAutoStopsAndResumesMainAfterSwitchingPreviews() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_autostop_store"))

        val mainSong = DesktopSong("main_track", "Active Playlist Song", "Main Artist", "4:00")
        val searchSong1 = DesktopSong("search_clip_1", "Chorus Snippet 1", "Artist X", "3:20")
        val searchSong2 = DesktopSong("search_clip_2", "Chorus Snippet 2", "Artist Y", "3:10")
        val searchQueue = listOf(searchSong1, searchSong2)

        mainPlayer.setVolume(85)

        val manager = DesktopPlaybackManager(
            player = mainPlayer,
            repository = repo,
            lastPlaybackStore = store,
            streamUrlResolver = { id -> "https://example.test/main/$id" },
            debounceDelayMs = 0L,
        )

        val previewManager = SongPreviewManager(
            repository = repo,
            playbackManager = manager,
            previewPlayerFactory = { previewPlayer },
            streamUrlResolver = { id -> "https://example.test/preview/$id" },
            downloadedFileResolver = { null },
            previewDurationMs = 160L,
            tickIntervalMs = 20L,
        ).also { pm ->
            manager.onBeforePlaybackStart = { pm.stopPreview(resumeMainIfNeeded = false) }
        }

        // 1. Main song is playing
        manager.playSong(mainSong, listOf(mainSong))
        waitUntil(label = { "Main ready" }) { mainPlayer.hasPlayableMedia.value }
        mainPlayer.handleVlcPlaying()
        assertTrue(mainPlayer.isPlaying.value)

        // 2. Preview song 1 -> switch immediately to preview song 2 -> let song 2 finish
        previewManager.playPreview(searchSong1, searchQueue)
        assertFalse("Main should pause on preview 1", mainPlayer.isPlaying.value)

        previewManager.playPreview(searchSong2, searchQueue)
        waitUntil(label = { "Preview 2 media ready" }) {
            previewPlayer.hasPlayableMedia.value && previewPlayer.currentTitle.value == searchSong2.title
        }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview 2 playing" }) {
            previewManager.state.value.isPlaying && previewManager.state.value.song?.id == searchSong2.id
        }

        // Wait for preview 2 to auto-stop after 160ms
        waitUntil(timeoutMs = 2500L, label = { "Preview 2 auto-stopped" }) {
            previewManager.state.value.song == null && !previewPlayer.isPlaying.value
        }

        // Volume must NEVER have been zeroed by preview finish
        assertEquals(85, mainPlayer.volume.value)
        assertEquals(85, previewPlayer.volume.value)

        // Main player must have been resumed (handleVlcPlaying accepts playback instead of re-pausing)
        mainPlayer.handleVlcPlaying()
        assertTrue("Main track must auto-resume after preview ends", mainPlayer.isPlaying.value)
        assertEquals(mainSong.id, manager.currentSong.value?.id)

        // 3. Promote active preview to full playback -> must NOT resume old main song
        previewManager.playPreview(searchSong1, searchQueue)
        waitUntil(label = { "Preview 1 ready for promote" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview 1 playing for promote" }) { previewManager.state.value.isPlaying }

        previewManager.promoteToFullPlayback()
        assertNull("Preview state must clear when promoted", previewManager.state.value.song)
        assertFalse(previewPlayer.isPlaying.value)
        assertEquals(searchSong1.id, manager.currentSong.value?.id)
        assertEquals(searchQueue.map { it.id }, manager.queue.value.map { it.id })

        previewManager.release()
        mainPlayer.release()
    }

    @Test
    fun testPreviewDoesNotResumeMainIfMainWasPausedBeforePreview() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_paused_main_store"))

        val mainSong = DesktopSong("main_paused", "Paused Song", "Artist", "3:30")
        val searchSong = DesktopSong("search_only", "Search Song", "Artist", "3:20")

        val manager = DesktopPlaybackManager(
            player = mainPlayer,
            repository = repo,
            lastPlaybackStore = store,
            streamUrlResolver = { id -> "https://example.test/main/$id" },
            debounceDelayMs = 0L,
        )

        val previewManager = SongPreviewManager(
            repository = repo,
            playbackManager = manager,
            previewPlayerFactory = { previewPlayer },
            streamUrlResolver = { id -> "https://example.test/preview/$id" },
            downloadedFileResolver = { null },
            previewDurationMs = 140L,
            tickIntervalMs = 20L,
        ).also { pm ->
            manager.onBeforePlaybackStart = { pm.stopPreview(resumeMainIfNeeded = false) }
        }

        // Load main song and explicitly pause it before preview
        manager.playSong(mainSong, listOf(mainSong))
        waitUntil(label = { "Main loaded" }) { mainPlayer.hasPlayableMedia.value }
        mainPlayer.handleVlcPlaying()
        manager.pause()
        assertFalse(mainPlayer.isPlaying.value)

        // Play preview and let it finish
        previewManager.playPreview(searchSong)
        waitUntil(label = { "Preview ready" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(timeoutMs = 2500L, label = { "Preview finished" }) {
            previewManager.state.value.song == null && !previewPlayer.isPlaying.value
        }

        // Main player must remain paused (handleVlcPlaying ignored because isUserPaused is still true)
        mainPlayer.handleVlcPlaying()
        assertFalse("Main song must stay paused if it was paused before preview", mainPlayer.isPlaying.value)

        previewManager.release()
        mainPlayer.release()
    }

    @Test
    fun testPreviewHandlesMissingStreamUrlGracefullyAndResumesMain() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_error_store"))

        val mainSong = DesktopSong("main_ok", "Main Track", "Artist M", "3:30")
        val manager = DesktopPlaybackManager(
            player = mainPlayer,
            repository = repo,
            lastPlaybackStore = store,
            streamUrlResolver = { "https://example.test/main/ok" },
            debounceDelayMs = 0L,
        )

        val previewManager = SongPreviewManager(
            repository = repo,
            playbackManager = manager,
            previewPlayerFactory = { previewPlayer },
            streamUrlResolver = { null },
            downloadedFileResolver = { null },
        )

        manager.playSong(mainSong, listOf(mainSong))
        waitUntil(label = { "Main loaded" }) { mainPlayer.hasPlayableMedia.value }
        mainPlayer.handleVlcPlaying()

        val brokenSong = DesktopSong("broken_1", "Broken Track", "Artist Z", "3:00")
        previewManager.playPreview(brokenSong)

        waitUntil(label = { "Error message populated" }) {
            previewManager.state.value.errorMessage != null
        }
        assertFalse(previewManager.state.value.isLoading)
        assertFalse(previewManager.state.value.isPlaying)
        assertNotNull(previewManager.state.value.errorMessage)

        mainPlayer.handleVlcPlaying()
        assertTrue("Main track should resume when preview fails to resolve", mainPlayer.isPlaying.value)

        previewManager.release()
        mainPlayer.release()
    }
}
