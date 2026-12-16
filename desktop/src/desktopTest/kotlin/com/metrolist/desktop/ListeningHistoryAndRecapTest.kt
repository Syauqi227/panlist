package com.metrolist.desktop

import com.metrolist.desktop.model.DesktopSong
import com.metrolist.desktop.recap.ListeningHistoryStore
import com.metrolist.desktop.recap.ListeningPlayEvent
import com.metrolist.desktop.recap.ListeningSessionTracker
import com.metrolist.desktop.recap.RecapAudioController
import com.metrolist.desktop.recap.RecapPosterExporter
import com.metrolist.desktop.recap.RecapPosterFormat
import com.metrolist.desktop.recap.RecapSchedule
import com.metrolist.desktop.recap.YearlyRecapAggregator
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicLong
import javax.imageio.ImageIO

class ListeningHistoryAndRecapTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testListeningHistoryStorePersistenceAndYearlyPartitioning() = runBlocking {
        val dir = tempFolder.newFolder("history_store_test")
        val utc = ZoneId.of("UTC")
        val store = ListeningHistoryStore(storageDir = dir, zoneId = utc)

        val ts2025 = ZonedDateTime.of(2025, 11, 20, 22, 0, 0, 0, utc).toInstant().toEpochMilli()
        val ts2026a = ZonedDateTime.of(2026, 3, 10, 21, 30, 0, 0, utc).toInstant().toEpochMilli()
        val ts2026b = ZonedDateTime.of(2026, 3, 11, 9, 15, 0, 0, utc).toInstant().toEpochMilli()

        store.recordEvent(
            ListeningPlayEvent(
                songId = "s25",
                title = "Old Song",
                artist = "Artist 25",
                listenedMs = 180_000L,
                durationMs = 200_000L,
                playedAtEpochMs = ts2025,
                completed = true,
            ),
        )
        store.recordEvent(
            ListeningPlayEvent(
                songId = "s26_1",
                title = "Cincin",
                artist = "Hindia",
                listenedMs = 210_000L,
                durationMs = 215_000L,
                playedAtEpochMs = ts2026a,
                completed = true,
            ),
        )
        store.recordEvent(
            ListeningPlayEvent(
                songId = "s26_2",
                title = "Backburner",
                artist = "NIKI",
                listenedMs = 150_000L,
                durationMs = 230_000L,
                playedAtEpochMs = ts2026b,
                completed = false,
            ),
        )

        val years = store.listAvailableYears()
        assertEquals(listOf(2026, 2025), years)

        val events2025 = store.loadEventsForYear(2025)
        assertEquals(1, events2025.size)
        assertEquals("s25", events2025.first().songId)

        val events2026 = store.loadEventsForYear(2026)
        assertEquals(2, events2026.size)
        assertEquals(listOf("s26_1", "s26_2"), events2026.map { it.songId })

        assertTrue(store.loadEventsForYear(2024).isEmpty())
    }

    @Test
    fun testSessionTrackerThresholdPauseAndNoDuplicateCommit() = runBlocking {
        val dir = tempFolder.newFolder("tracker_test")
        val utc = ZoneId.of("UTC")
        val store = ListeningHistoryStore(storageDir = dir, zoneId = utc)
        val trackerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val fakeNowMs = AtomicLong(
            ZonedDateTime.of(2026, 6, 15, 22, 0, 0, 0, utc).toInstant().toEpochMilli(),
        )
        val tracker = ListeningSessionTracker(
            store = store,
            scope = trackerScope,
            clockMs = { fakeNowMs.get() },
            minCommitDurationMs = 30_000L,
        )

        val songShortSkip = DesktopSong("skip_1", "Skip Song", "Artist A", "3:00")
        val songPauseResume = DesktopSong("valid_1", "Cincin", "Hindia", "3:35")
        val songShortTrack = DesktopSong("short_1", "Interlude", "Hindia", "0:40")

        // 1. Play 20s only then switch -> ignored (< 30s)
        tracker.onTrackSelected(songShortSkip, expectedDurationMs = 180_000L)
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)
        fakeNowMs.addAndGet(20_000L)
        tracker.onTrackSelected(songPauseResume, expectedDurationMs = 215_000L)

        // 2. Play 20s, pause 120s (excluded!), resume 15s (total 35s) -> recorded once on finish
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)
        fakeNowMs.addAndGet(20_000L)
        tracker.onPlaybackStateChanged(isPlaying = false, isBuffering = false)
        fakeNowMs.addAndGet(120_000L)
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)
        fakeNowMs.addAndGet(15_000L)
        tracker.onTrackFinished()

        // Calling flush again after finish must NOT duplicate the same session
        tracker.flushCurrentAsync(completed = true)

        // 3. RepeatMode.ONE on same song -> new session counts as 2nd play
        tracker.onTrackSelected(songPauseResume, expectedDurationMs = 215_000L)
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)
        fakeNowMs.addAndGet(45_000L)
        tracker.onTrackFinished()

        // 4. Short 40s track -> commits at 20s (>= 50% = 20s)
        tracker.onTrackSelected(songShortTrack, expectedDurationMs = 40_000L)
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)
        fakeNowMs.addAndGet(22_000L)
        tracker.flushBlocking(timeoutMs = 1000L)

        // Wait briefly for async IO writes from steps 2 & 3
        val deadline = System.currentTimeMillis() + 2000L
        while (store.loadEventsForYear(2026).size < 3 && System.currentTimeMillis() < deadline) {
            delay(25)
        }

        val recorded = store.loadEventsForYear(2026)
        assertEquals(3, recorded.size)
        assertFalse(recorded.any { it.songId == "skip_1" })

        val validPlays = recorded.filter { it.songId == "valid_1" }
        assertEquals(2, validPlays.size)
        assertEquals(35_000L, validPlays[0].listenedMs)
        assertTrue(validPlays[0].completed)
        assertEquals(45_000L, validPlays[1].listenedMs)

        val shortPlay = recorded.first { it.songId == "short_1" }
        assertEquals(22_000L, shortPlay.listenedMs)

        trackerScope.cancel()
    }

    @Test
    fun testYearlyRecapAggregatorMetricsMonthsPersonaAndRankings() {
        val wib = ZoneId.of("Asia/Jakarta")
        fun epoch(month: Int, day: Int, hour: Int): Long =
            ZonedDateTime.of(2026, month, day, hour, 15, 0, 0, wib).toInstant().toEpochMilli()

        val events = listOf(
            // Streak of 3 consecutive days in Nov (days 14, 15, 16) with Nov 14 as longest day (70m)
            ListeningPlayEvent("s1", "Cincin", "Hindia - Topic", listenedMs = 30 * 60_000L, playedAtEpochMs = epoch(11, 14, 22)),
            ListeningPlayEvent("s1", "Cincin", "Hindia feat. NIKI", listenedMs = 20 * 60_000L, playedAtEpochMs = epoch(11, 14, 23)),
            ListeningPlayEvent("s2", "Backburner", "NIKI", listenedMs = 20 * 60_000L, playedAtEpochMs = epoch(11, 14, 21)),
            ListeningPlayEvent("s1", "Cincin", "Hindia", listenedMs = 15 * 60_000L, playedAtEpochMs = epoch(11, 15, 22)),
            ListeningPlayEvent("s3", "Nina", ".Feast", listenedMs = 25 * 60_000L, playedAtEpochMs = epoch(11, 16, 23)),
            // Additional month (Feb) play
            ListeningPlayEvent("s2", "Backburner", "NIKI", listenedMs = 35 * 60_000L, playedAtEpochMs = epoch(2, 5, 19)),
        )

        val recap = YearlyRecapAggregator.aggregate(2026, events, zoneId = wib)

        assertEquals(6, recap.totalPlays)
        assertEquals(145, recap.totalMinutes)
        assertEquals(4, recap.activeDays)
        assertEquals(3, recap.longestStreakDays)
        assertEquals("14 Nov · 1j 10m", recap.longestDayLabel)

        // Months & peak check
        assertEquals(12, recap.monthlyStats.size)
        assertEquals("Jan", recap.monthlyStats[0].shortLabel)
        assertEquals("Des", recap.monthlyStats[11].shortLabel)
        assertEquals(10, recap.peakMonthIndex) // November (0-indexed = 10)
        assertTrue(recap.monthlyStats[10].isPeak)
        assertEquals("2j", recap.monthlyStats[10].displayValue) // 110 mins rounds to 2h

        // Late-night persona (5 out of 6 plays at 21..23 -> 83%)
        assertEquals("Penjaga Larut Malam.", recap.persona.headline)
        assertEquals(83, recap.persona.dominantPercentage)

        // Rankings (< 5 items safely handled, normalized primary artists)
        assertEquals(3, recap.topSongs.size)
        assertEquals("Cincin", recap.topSongs[0].title)
        assertEquals(3, recap.topSongs[0].playCount)
        assertEquals("Backburner", recap.topSongs[1].title)
        assertEquals(2, recap.topSongs[1].playCount)

        assertEquals(3, recap.topArtists.size)
        assertEquals("Hindia", recap.topArtists[0].name)
        assertEquals(3, recap.topArtists[0].playCount)
        assertEquals(1, recap.topArtists[0].uniqueTrackCount)
    }

    @Test
    fun testRecapPosterExporterGeneratesValid1080x1920Png() = runBlocking {
        val outDir = tempFolder.newFolder("poster_export")
        val wib = ZoneId.of("Asia/Jakarta")
        val ts = ZonedDateTime.of(2026, 11, 14, 22, 0, 0, 0, wib).toInstant().toEpochMilli()
        val recap = YearlyRecapAggregator.aggregate(
            year = 2026,
            events = listOf(
                ListeningPlayEvent("s1", "Cincin", "Hindia", listenedMs = 30 * 60_000L, playedAtEpochMs = ts),
                ListeningPlayEvent("s2", "Backburner", "NIKI", listenedMs = 20 * 60_000L, playedAtEpochMs = ts + 60_000L),
            ),
            zoneId = wib,
        )

        val result = RecapPosterExporter.exportPosterPng(
            recap = recap,
            outputDir = outDir,
            resolvedTopSongThumbUrl = null,
        )

        assertTrue("Export should succeed", result.isSuccess)
        val file = result.getOrThrow()
        assertTrue("PNG file must exist", file.exists())
        assertTrue("PNG file must not be empty", file.length() > 10_000L)

        val image = ImageIO.read(file)
        assertNotNull("Decoded PNG must be non-null", image)
        assertEquals(1080, image.width)
        assertEquals(1920, image.height)
    }

    @Test
    fun testPreviewStartPositionComputation() {
        assertEquals(55_000L, RecapAudioController.computePreviewStartMs(0L))
        assertEquals(55_000L, RecapAudioController.computePreviewStartMs(-10L))
        assertEquals(13_500L, RecapAudioController.computePreviewStartMs(30_000L))
        assertEquals(55_660L, RecapAudioController.computePreviewStartMs(121_000L))
        assertEquals(96_600L, RecapAudioController.computePreviewStartMs(210_000L))
        assertEquals(110_000L, RecapAudioController.computePreviewStartMs(600_000L))
    }

    @Test
    fun testEffectiveGainAndDecibelConversion() {
        assertEquals(0.7f, RecapAudioController.computeEffectiveLinearGain(0.7f, muted = false, ducked = false), 0.0001f)
        assertEquals(0.245f, RecapAudioController.computeEffectiveLinearGain(0.7f, muted = false, ducked = true), 0.0001f)
        assertEquals(0f, RecapAudioController.computeEffectiveLinearGain(0.7f, muted = true, ducked = false), 0.0001f)

        val minDb = -80f
        val maxDb = 6f
        assertEquals(minDb, RecapAudioController.linearToDecibels(0f, minDb, maxDb), 0.0001f)
        assertEquals(0f, RecapAudioController.linearToDecibels(1f, minDb, maxDb), 0.0001f)
        assertEquals(maxDb, RecapAudioController.linearToDecibels(10f, minDb, maxDb), 0.0001f)
        assertEquals(minDb, RecapAudioController.linearToDecibels(0.00001f, minDb, maxDb), 0.0001f)

        assertEquals(0, RecapAudioController.computeVlcPreviewVolume(0.7f, muted = true, ducked = false))
        assertEquals(100, RecapAudioController.computeVlcPreviewVolume(1.0f, muted = false, ducked = false))
        assertTrue(RecapAudioController.computeVlcPreviewVolume(0.7f, muted = false, ducked = false) in 85..92)
        assertTrue(RecapAudioController.computeVlcPreviewVolume(0.7f, muted = false, ducked = true) in 55..70)
    }

    @Test
    fun testAggregatorPreservesSongDurationForPreview() {
        val wib = ZoneId.of("Asia/Jakarta")
        val ts1 = ZonedDateTime.of(2026, 5, 1, 20, 0, 0, 0, wib).toInstant().toEpochMilli()
        val ts2 = ZonedDateTime.of(2026, 5, 2, 20, 0, 0, 0, wib).toInstant().toEpochMilli()

        val events = listOf(
            ListeningPlayEvent("song_abc", "Cincin", "Hindia", listenedMs = 60_000L, durationMs = 215_000L, playedAtEpochMs = ts1),
            ListeningPlayEvent("song_abc", "Cincin", "Hindia", listenedMs = 90_000L, durationMs = 0L, playedAtEpochMs = ts2),
        )
        val recap = YearlyRecapAggregator.aggregate(2026, events, zoneId = wib)
        assertEquals(1, recap.topSongs.size)
        assertEquals(215_000L, recap.topSongs.first().durationMs)
    }

    @Test
    fun testBundledAmbientWavResourceExistsAndIsValidPcm() {
        val stream = RecapAudioController::class.java.classLoader
            ?.getResourceAsStream(RecapAudioController.AMBIENT_RESOURCE_PATH)
        assertNotNull("Bundled ambient WAV resource must exist on classpath", stream)
        val bytes = stream!!.use { it.readBytes() }
        assertTrue("Ambient WAV should not be empty", bytes.size > 100_000)

        AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { ais ->
            val fmt = ais.format
            assertEquals(AudioFormat.Encoding.PCM_SIGNED, fmt.encoding)
            assertEquals(44100f, fmt.sampleRate, 0.1f)
            assertEquals(2, fmt.channels)
            assertEquals(16, fmt.sampleSizeInBits)
            assertTrue("Ambient loop should be longer than 10s", ais.frameLength > 44100L * 10L)
        }
    }

    @Test
    fun testPerceptualFadeAndSmoothstepCurves() {
        assertEquals(0f, RecapAudioController.smoothstep(0f), 0.0001f)
        assertEquals(0.5f, RecapAudioController.smoothstep(0.5f), 0.0001f)
        assertEquals(1f, RecapAudioController.smoothstep(1f), 0.0001f)

        assertEquals(0f, RecapAudioController.perceptualFade(0f), 0.0001f)
        assertEquals(1f, RecapAudioController.perceptualFade(1f), 0.0001f)
        assertTrue("Early perceptual fade should rise gently (< 0.05)", RecapAudioController.perceptualFade(0.1f) < 0.05f)

        val samples = listOf(0.0f, 0.25f, 0.5f, 0.75f, 1.0f).map { RecapAudioController.perceptualFade(it) }
        for (i in 1 until samples.size) {
            assertTrue("Perceptual fade must be strictly increasing", samples[i] > samples[i - 1])
        }
    }

    @Test
    fun testSessionTrackerSnapshotInProgressWithoutDoubleCommit() = runBlocking {
        val dir = tempFolder.newFolder("tracker_snapshot_test")
        val utc = ZoneId.of("UTC")
        val store = ListeningHistoryStore(storageDir = dir, zoneId = utc)
        val trackerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val fakeNowMs = AtomicLong(
            ZonedDateTime.of(2026, 7, 1, 20, 0, 0, 0, utc).toInstant().toEpochMilli(),
        )
        val tracker = ListeningSessionTracker(
            store = store,
            scope = trackerScope,
            clockMs = { fakeNowMs.get() },
            minCommitDurationMs = 30_000L,
        )

        val song = DesktopSong("live_1", "Cincin", "Hindia", "3:35")
        tracker.onTrackSelected(song, expectedDurationMs = 0L)
        tracker.onDurationKnown(215_000L)
        tracker.onPlaybackStateChanged(isPlaying = true, isBuffering = false)

        fakeNowMs.addAndGet(20_000L)
        assertNull("Snapshot must be null below 30s threshold", tracker.snapshotInProgressEvent())

        fakeNowMs.addAndGet(15_000L)
        val snapshot = tracker.snapshotInProgressEvent()
        assertNotNull("Snapshot must exist once active listening reaches 35s", snapshot)
        assertEquals(35_000L, snapshot!!.listenedMs)
        assertEquals(215_000L, snapshot.durationMs)
        assertTrue("Snapshot must not persist to disk prematurely", store.loadEventsForYear(2026).isEmpty())

        fakeNowMs.addAndGet(15_000L)
        tracker.onTrackFinished()

        val deadline = System.currentTimeMillis() + 2000L
        while (store.loadEventsForYear(2026).isEmpty() && System.currentTimeMillis() < deadline) {
            delay(25)
        }

        val recorded = store.loadEventsForYear(2026)
        assertEquals("Exactly 1 event must be committed without double-counting", 1, recorded.size)
        assertEquals(50_000L, recorded.first().listenedMs)

        trackerScope.cancel()
    }

    @Test
    fun testRecapScheduleVisibilityAndYearlyAutoShow() = runBlocking {
        assertFalse(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 1, 1)))
        assertFalse(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 12, 6)))
        assertFalse(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 12, 17)))
        assertFalse(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 12, 19)))
        assertTrue(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 12, 20)))
        assertTrue(RecapSchedule.isRecapAvailable(LocalDate.of(2026, 12, 31)))

        assertFalse(RecapSchedule.shouldAutoShowRecap(LocalDate.of(2026, 12, 19), lastAutoShownYear = null))
        assertTrue(RecapSchedule.shouldAutoShowRecap(LocalDate.of(2026, 12, 20), lastAutoShownYear = null))
        assertFalse(RecapSchedule.shouldAutoShowRecap(LocalDate.of(2026, 12, 21), lastAutoShownYear = 2026))
        assertTrue(RecapSchedule.shouldAutoShowRecap(LocalDate.of(2027, 12, 20), lastAutoShownYear = 2026))

        val dir = tempFolder.newFolder("recap_schedule_state_test")
        val store = ListeningHistoryStore(storageDir = dir, zoneId = ZoneId.of("UTC"))
        assertNull(store.getLastAutoShownYear())
        store.markAutoShownYear(2026)
        assertEquals(2026, store.getLastAutoShownYear())
    }

    @Test
    fun testSteamReplayExtendedMetricsStackedMonthsAndAllPosterFormats() = runBlocking {
        val wib = ZoneId.of("Asia/Jakarta")
        fun epoch(month: Int, day: Int, hour: Int): Long =
            ZonedDateTime.of(2026, month, day, hour, 15, 0, 0, wib).toInstant().toEpochMilli()

        val events = listOf(
            ListeningPlayEvent("s1", "Cincin", "Hindia", listenedMs = 30 * 60_000L, playedAtEpochMs = epoch(11, 14, 22)),
            ListeningPlayEvent("s1", "Cincin", "Hindia", listenedMs = 20 * 60_000L, playedAtEpochMs = epoch(11, 14, 23)),
            ListeningPlayEvent("s2", "Backburner", "NIKI", listenedMs = 20 * 60_000L, playedAtEpochMs = epoch(11, 14, 21)),
            ListeningPlayEvent("s1", "Cincin", "Hindia", listenedMs = 15 * 60_000L, playedAtEpochMs = epoch(11, 15, 22)),
            ListeningPlayEvent("s3", "Nina", ".Feast", listenedMs = 25 * 60_000L, playedAtEpochMs = epoch(11, 16, 23)),
            ListeningPlayEvent("s2", "Backburner", "NIKI", listenedMs = 35 * 60_000L, playedAtEpochMs = epoch(2, 5, 19)),
        )

        val recap = YearlyRecapAggregator.aggregate(2026, events, zoneId = wib)

        // Per-song 12-month breakdowns & first played month
        val cincin = recap.topSongs[0]
        assertEquals(10, cincin.firstPlayedMonthIndex) // November (0-indexed)
        assertEquals(65 * 60_000L, cincin.monthlyMs[10])
        assertEquals(0L, cincin.monthlyMs[1])
        assertTrue(cincin.sharePct > 44f)

        val backburner = recap.topSongs[1]
        assertEquals(1, backburner.firstPlayedMonthIndex) // February
        assertEquals(35 * 60_000L, backburner.monthlyMs[1])
        assertEquals(20 * 60_000L, backburner.monthlyMs[10])

        // Stacked monthly slices for November
        val novStat = recap.monthlyStats[10]
        assertEquals(3, novStat.songSlices.size)
        assertEquals("Cincin", novStat.songSlices[0].title)

        // Play pattern donut slices (core >=3x, regular ==2x, explore ==1x)
        assertEquals(3, recap.playPatternSlices.size)
        assertEquals("core", recap.playPatternSlices[0].key)
        assertEquals(1, recap.playPatternSlices[0].songCount)
        assertEquals(1, recap.playPatternSlices[1].songCount)
        assertEquals(1, recap.playPatternSlices[2].songCount)

        // 4-axis time of day radar distribution
        assertEquals(83, recap.timeOfDay.nightPct)
        assertEquals(17, recap.timeOfDay.eveningPct)
        assertEquals(0, recap.timeOfDay.morningPct)

        // Streak spotlight
        assertEquals(3, recap.streakSpotlight.days)
        assertEquals("14 Nov", recap.streakSpotlight.startDateLabel)
        assertEquals("16 Nov", recap.streakSpotlight.endDateLabel)
        assertEquals("Cincin", recap.streakSpotlight.dominantSong?.title)

        // Timeline groups (Feb + Nov)
        assertEquals(2, recap.timelineMonths.size)
        assertEquals("Februari", recap.timelineMonths[0].fullLabel)
        assertEquals("November", recap.timelineMonths[1].fullLabel)

        // All 3 Steam Share Poster Formats (Square, Wide, Tall)
        val outDir = tempFolder.newFolder("poster_formats_test")
        for (format in RecapPosterFormat.entries) {
            val res = RecapPosterExporter.exportPosterPng(
                recap = recap,
                format = format,
                outputDir = outDir,
            )
            assertTrue("Format ${format.label} export must succeed", res.isSuccess)
            val file = res.getOrThrow()
            val img = ImageIO.read(file)
            assertNotNull(img)
            assertEquals(format.width, img.width)
            assertEquals(format.height, img.height)
        }
    }
}
