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
    fun testPreviewIsolationPreservesMainQueueAndTogglesCleanly() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_isolation_store"))

        val mainSong1 = DesktopSong("main_1", "Main Track 1", "Main Artist", "3:40")
        val mainSong2 = DesktopSong("main_2", "Main Track 2", "Main Artist", "4:00")
        val searchSong = DesktopSong("search_1", "Searched Chorus Song", "Search Artist", "3:30")
        val searchResults = listOf(searchSong, mainSong2)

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
            manager.onBeforePlaybackStart = { pm.stopPreview() }
        }

        // 1. Start full playback on main player
        manager.playSong(mainSong1, listOf(mainSong1, mainSong2))
        waitUntil(label = { "Main player media ready" }) { mainPlayer.hasPlayableMedia.value }
        mainPlayer.handleVlcPlaying()
        assertTrue(mainPlayer.isPlaying.value)

        // 2. Click a song in search -> starts preview, pauses main, preserves queue
        previewManager.togglePreview(searchSong, searchResults)
        assertFalse("Main player should pause when preview starts", mainPlayer.isPlaying.value)
        assertEquals("Main current song must remain untouched", mainSong1.id, manager.currentSong.value?.id)
        assertEquals("Main queue must remain untouched", listOf(mainSong1.id, mainSong2.id), manager.queue.value.map { it.id })

        waitUntil(label = { "Preview player media ready" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview state active" }) { previewManager.state.value.isPlaying }

        assertEquals(searchSong.id, previewManager.state.value.song?.id)
        assertTrue("Preview should seek past 0:00 to chorus", previewPlayer.currentPosition.value > 20_000L)

        // 3. Click the same song again -> toggles preview off
        previewManager.togglePreview(searchSong, searchResults)
        assertNull(previewManager.state.value.song)
        assertFalse(previewManager.state.value.isActive)
        assertFalse(previewPlayer.isPlaying.value)

        // 4. Start preview again, then resume main playback -> preview stops automatically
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
    fun testPreviewAutoStopsAfterClipDurationAndPromotesToFullPlayback() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_autostop_store"))

        val searchSong = DesktopSong("search_clip", "Chorus Snippet", "Artist X", "3:20")
        val otherSearch = DesktopSong("search_other", "Other Result", "Artist Y", "3:10")
        val searchQueue = listOf(searchSong, otherSearch)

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
            fadeOutStepMs = 5L,
        ).also { pm ->
            manager.onBeforePlaybackStart = { pm.stopPreview() }
        }

        // 1. Preview should automatically stop after clip duration
        previewManager.playPreview(searchSong, searchQueue)
        waitUntil(label = { "Preview media ready" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview playing" }) { previewManager.state.value.isPlaying }

        waitUntil(timeoutMs = 2500L, label = { "Preview auto-stopped" }) {
            previewManager.state.value.song == null && !previewPlayer.isPlaying.value
        }

        // 2. Promote active preview to full playback
        previewManager.playPreview(searchSong, searchQueue)
        waitUntil(label = { "Preview media ready for promote" }) { previewPlayer.hasPlayableMedia.value }
        previewPlayer.handleVlcPlaying()
        waitUntil(label = { "Preview playing for promote" }) { previewManager.state.value.isPlaying }

        previewManager.promoteToFullPlayback()
        assertNull("Preview state must clear when promoted", previewManager.state.value.song)
        assertFalse(previewPlayer.isPlaying.value)
        assertEquals(searchSong.id, manager.currentSong.value?.id)
        assertEquals(searchQueue.map { it.id }, manager.queue.value.map { it.id })

        previewManager.release()
        mainPlayer.release()
    }

    @Test
    fun testPreviewHandlesMissingStreamUrlGracefully() = runBlocking {
        val mainPlayer = newTestPlayer()
        val previewPlayer = newTestPlayer()
        val repo = DesktopMusicRepository()
        val store = LastPlaybackStore(tempFolder.newFolder("preview_error_store"))

        val manager = DesktopPlaybackManager(
            player = mainPlayer,
            repository = repo,
            lastPlaybackStore = store,
            streamUrlResolver = { null },
            debounceDelayMs = 0L,
        )

        val previewManager = SongPreviewManager(
            repository = repo,
            playbackManager = manager,
            previewPlayerFactory = { previewPlayer },
            streamUrlResolver = { null },
            downloadedFileResolver = { null },
        )

        val brokenSong = DesktopSong("broken_1", "Broken Track", "Artist Z", "3:00")
        previewManager.playPreview(brokenSong)

        waitUntil(label = { "Error message populated" }) {
            previewManager.state.value.errorMessage != null
        }
        assertFalse(previewManager.state.value.isLoading)
        assertFalse(previewManager.state.value.isPlaying)
        assertNotNull(previewManager.state.value.errorMessage)

        previewManager.release()
        mainPlayer.release()
    }
}
