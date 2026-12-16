package com.metrolist.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.withFrameNanos
import coil3.compose.AsyncImage
import com.metrolist.desktop.player.DesktopPlaybackManager
import com.metrolist.desktop.recap.PlayPatternSlice
import com.metrolist.desktop.recap.RecapAudioController
import com.metrolist.desktop.recap.RecapSongStat
import com.metrolist.desktop.recap.TimelineMonthGroup
import com.metrolist.desktop.recap.YearlyRecapAggregator
import com.metrolist.desktop.recap.YearlyRecapData
import com.metrolist.desktop.repository.DesktopMusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

private enum class ExplorerMode(val label: String) {
    TIMELINE("TIMELINE VIEW"),
    GRID("GRID VIEW"),
}

@Composable
fun YearlyRecapOverlay(
    repository: DesktopMusicRepository,
    onClose: () -> Unit,
    onRegisterKeyHandler: ((KeyEvent) -> Boolean) -> Unit,
    playbackManager: DesktopPlaybackManager? = null,
) {
    val currentYear = remember { LocalDate.now().year }
    var activeRecap by remember {
        mutableStateOf(YearlyRecapAggregator.aggregate(currentYear, emptyList()))
    }

    val resolvedSongThumbs = remember { mutableStateMapOf<String, String>() }
    val resolvedArtistPhotos = remember { mutableStateMapOf<String, String>() }

    var selectedDonutIdx by remember { mutableIntStateOf(0) }
    var explorerMode by remember { mutableStateOf(ExplorerMode.TIMELINE) }
    var selectedDetailSong by remember { mutableStateOf<RecapSongStat?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }

    val audioController = remember(repository) { RecapAudioController(repository) }
    var audioVolume by remember { mutableFloatStateOf(RecapAudioController.DEFAULT_MASTER_VOLUME) }
    var audioMuted by remember { mutableStateOf(false) }
    var hoveredPreviewSong by remember { mutableStateOf<RecapSongStat?>(null) }
    var pinnedPreviewSong by remember { mutableStateOf<RecapSongStat?>(null) }

    val activePreviewSongId by audioController.activePreviewSongIdFlow.collectAsState()
    val isPreviewPlaying by audioController.isPreviewPlayingFlow.collectAsState()

    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Pause main playback when entering Recap, start ambient audio, and restore on exit
    DisposableEffect(audioController, playbackManager) {
        val wasMainPlaying = playbackManager?.player?.isPlaying?.value == true
        if (wasMainPlaying) {
            playbackManager.pause()
        }
        audioController.start()
        onDispose {
            audioController.release()
            if (wasMainPlaying) {
                playbackManager.resume()
            }
        }
    }

    // Load recorded listening history for active year + live track (>= 30s)
    LaunchedEffect(Unit) {
        val years = repository.listeningHistoryStore.listAvailableYears()
        val targetYear = if (years.isNotEmpty() && !years.contains(currentYear)) years.first() else currentYear
        val events = repository.listeningHistoryStore.loadEventsForYear(targetYear)
        val liveEvent = playbackManager?.getInProgressListeningEvent()?.takeIf { ev ->
            Instant.ofEpochMilli(ev.playedAtEpochMs).atZone(ZoneId.systemDefault()).year == targetYear
        }
        val combined = if (liveEvent != null) events + liveEvent else events
        activeRecap = YearlyRecapAggregator.aggregate(targetYear, combined)
    }

    // Hydrate artwork URLs asynchronously for songs & artists
    LaunchedEffect(activeRecap.year, activeRecap.totalPlays) {
        val recap = activeRecap
        coroutineScope {
            recap.allSongs.forEach { song ->
                val sKey = "${song.title.lowercase()}|${song.artist.lowercase()}"
                if (!song.thumbnailUrl.isNullOrBlank()) {
                    resolvedSongThumbs.putIfAbsent(sKey, song.thumbnailUrl)
                } else if (!resolvedSongThumbs.containsKey(sKey)) {
                    async {
                        repository.getSongThumbnailUrl(song.title, song.artist)?.let { url ->
                            resolvedSongThumbs[sKey] = url
                        }
                    }
                }
            }
            recap.topArtists.forEach { artist ->
                val aKey = artist.name.lowercase()
                if (!artist.photoUrl.isNullOrBlank()) {
                    resolvedArtistPhotos.putIfAbsent(aKey, artist.photoUrl)
                } else if (!resolvedArtistPhotos.containsKey(aKey)) {
                    async {
                        repository.getArtistPhotoUrl(artist.name)?.let { url ->
                            resolvedArtistPhotos[aKey] = url
                        }
                    }
                }
            }
        }
    }

    // Audio controller sync (prefetch + hover/pinned chorus preview + volume/mute)
    LaunchedEffect(activeRecap.topSongs) {
        audioController.prefetchTopSongs(activeRecap.topSongs)
        if (pinnedPreviewSong != null && activeRecap.allSongs.none { it.songId == pinnedPreviewSong?.songId }) {
            pinnedPreviewSong = null
        }
        if (hoveredPreviewSong != null && activeRecap.allSongs.none { it.songId == hoveredPreviewSong?.songId }) {
            hoveredPreviewSong = null
        }
    }

    LaunchedEffect(pinnedPreviewSong, hoveredPreviewSong, selectedDetailSong, showShareDialog) {
        val desired = when {
            showShareDialog -> null
            pinnedPreviewSong != null -> pinnedPreviewSong
            selectedDetailSong != null -> selectedDetailSong
            else -> hoveredPreviewSong
        }
        audioController.previewSong(desired)
    }

    LaunchedEffect(audioVolume) {
        audioController.setMasterVolume(audioVolume)
    }

    LaunchedEffect(audioMuted) {
        audioController.setMuted(audioMuted)
    }

    val latestOnClose by rememberUpdatedState(onClose)

    fun toggleMute() {
        if (audioMuted) {
            audioMuted = false
            if (audioVolume <= 0.01f) audioVolume = 0.5f
        } else {
            audioMuted = true
        }
    }

    fun handleCloseOverlay() {
        audioController.stopAllImmediate()
        latestOnClose()
    }

    fun togglePinnedPreview(song: RecapSongStat) {
        pinnedPreviewSong = if (pinnedPreviewSong?.songId == song.songId) null else song
    }

    fun updateHoveredSong(song: RecapSongStat, hovered: Boolean) {
        if (pinnedPreviewSong != null) return
        if (hovered) {
            hoveredPreviewSong = song
        } else if (hoveredPreviewSong?.songId == song.songId) {
            hoveredPreviewSong = null
        }
    }

    val keyHandler: (KeyEvent) -> Boolean = remember {
        { event ->
            val key = event.key
            val handled = key == Key.Escape || key == Key.M
            if (!handled) {
                false
            } else if (event.type == KeyEventType.KeyUp) {
                true
            } else if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed) {
                true
            } else {
                when (key) {
                    Key.Escape -> when {
                        selectedDetailSong != null -> selectedDetailSong = null
                        showShareDialog -> showShareDialog = false
                        else -> handleCloseOverlay()
                    }
                    Key.M -> toggleMute()
                }
                true
            }
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }

    DisposableEffect(keyHandler) {
        onRegisterKeyHandler(keyHandler)
        onDispose { onRegisterKeyHandler { false } }
    }

    // Viewport animation triggers (key-based so item splits never shift indices)
    val visibleItemKeys by remember {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.map { it.key }.toSet()
        }
    }

    var milestonesTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(visibleItemKeys) {
        if ("milestones" in visibleItemKeys) milestonesTriggered = true
    }

    var radarTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(visibleItemKeys) {
        if ("radar_numbers" in visibleItemKeys) radarTriggered = true
    }

    var stackedTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(visibleItemKeys) {
        if ("monthly_stacked" in visibleItemKeys) stackedTriggered = true
    }

    val deepDiveReadyKeys by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
            val triggerThreshold = layoutInfo.viewportStartOffset + (viewportHeight * 0.58f)
            layoutInfo.visibleItemsInfo
                .filter { it.offset <= triggerThreshold }
                .map { it.key }
                .toSet()
        }
    }

    val triggeredDeepDiveIds = remember(activeRecap.year) {
        mutableStateMapOf<String, Boolean>()
    }
    LaunchedEffect(deepDiveReadyKeys, activeRecap.topSongs) {
        activeRecap.topSongs.take(5).forEach { song ->
            if ("song_deep_dive_${song.songId}" in deepDiveReadyKeys) {
                triggeredDeepDiveIds[song.songId] = true
            }
        }
    }

    var streakTriggered by remember(activeRecap.year) {
        mutableStateOf(false)
    }
    val streakReady by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
            val triggerThreshold = layoutInfo.viewportStartOffset + (viewportHeight * 0.78f)
            layoutInfo.visibleItemsInfo.any {
                it.key == "streak_explorer" && it.offset <= triggerThreshold
            }
        }
    }
    LaunchedEffect(streakReady) {
        if (streakReady) streakTriggered = true
    }

    var heroIntroTriggered by remember(activeRecap.year) {
        mutableStateOf(false)
    }
    LaunchedEffect(activeRecap.year) {
        withFrameNanos { }
        heroIntroTriggered = true
    }

    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = EchoReplayFontFamily),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(EchoReplayPalette.CanvasVoid)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent(keyHandler),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sticky Horizontal Steam Replay Header Bar
                ReplayStickyTopBar(
                    year = activeRecap.year,
                    onClose = ::handleCloseOverlay,
                )

                // Scrollable Widescreen Report Stage
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(top = 0.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(34.dp),
                    ) {
                        // 0. Seamless Steam-style Hero Stage merged directly into the 3x2 Highlights Bento Grid
                        item(key = "hero_highlights") {
                            ReplayHeroAndHighlightsStage(
                                recap = activeRecap,
                                resolvedThumbs = resolvedSongThumbs,
                                activePreviewSongId = activePreviewSongId,
                                isPreviewPlaying = isPreviewPlaying,
                                heroIntroTriggered = heroIntroTriggered,
                                onOpenShare = { showShareDialog = true },
                                onHoverSong = ::updateHoveredSong,
                                onClickSong = { song -> selectedDetailSong = song },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // 1. Animated Milestone Progress Bars
                        item(key = "milestones") {
                            MilestonesSection(
                                recap = activeRecap,
                                animateTrigger = milestonesTriggered,
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }

                        // 2. Interactive Donut Chart + Side Highlight Cards
                        item(key = "donut") {
                            PlayPatternDonutSection(
                                slices = activeRecap.playPatternSlices,
                                selectedIndex = selectedDonutIdx,
                                onSelectIndex = { selectedDonutIdx = it },
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }

                        // 3. Split Row: 4-Axis Radar + By The Numbers
                        item(key = "radar_numbers") {
                            RadarAndNumbersSplitSection(
                                recap = activeRecap,
                                animateTrigger = radarTriggered,
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }

                        // 4. Intro Strip + Full-Bleed Steam-Sized Top 5 Songs Deep-Dive Spotlights
                        item(key = "top_songs_intro") {
                            TopSongsIntroDivider(
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }

                        itemsIndexed(
                            items = activeRecap.topSongs.take(5),
                            key = { _, song -> "song_deep_dive_${song.songId}" },
                        ) { index, song ->
                            SongDeepDiveBanner(
                                song = song,
                                rank = index + 1,
                                isVisible = triggeredDeepDiveIds[song.songId] == true,
                                resolvedThumbs = resolvedSongThumbs,
                                isPreviewPlaying = isPreviewPlaying && activePreviewSongId == song.songId,
                                isPinned = pinnedPreviewSong?.songId == song.songId,
                                onHoverChanged = { hovered -> updateHoveredSong(song, hovered) },
                                onTogglePlay = { togglePinnedPreview(song) },
                                onOpenDetail = { selectedDetailSong = song },
                            )
                        }

                        // 5. Stacked Monthly Playtime Chart
                        item(key = "monthly_stacked") {
                            MonthlyStackedSection(
                                recap = activeRecap,
                                resolvedThumbs = resolvedSongThumbs,
                                animateTrigger = stackedTriggered,
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }

                        // 6. Peak Streak Spotlight + Timeline/Grid Explorer
                        item(key = "streak_explorer") {
                            StreakAndExplorerSection(
                                recap = activeRecap,
                                resolvedThumbs = resolvedSongThumbs,
                                streakTriggered = streakTriggered,
                                mode = explorerMode,
                                onModeChange = { explorerMode = it },
                                onHoverSong = ::updateHoveredSong,
                                onClickSong = { song -> selectedDetailSong = song },
                                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 24.dp),
                            )
                        }
                    }

                    VerticalScrollbar(
                        adapter = rememberScrollbarAdapter(listState),
                        style = ScrollbarStyle(
                            minimalHeight = 40.dp,
                            thickness = 8.dp,
                            shape = RoundedCornerShape(4.dp),
                            hoverDurationMillis = 250,
                            unhoverColor = EchoReplayPalette.SurfaceSlate,
                            hoverColor = EchoReplayPalette.AccentLime.copy(alpha = 0.72f),
                        ),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    )
                }
            }

            // Expanded Song Detail Modal (triggered by clicking Top 3 Bento cards or Explorer tiles)
            SongDetailModal(
                song = selectedDetailSong,
                resolvedThumbs = resolvedSongThumbs,
                isPreviewPlaying = selectedDetailSong != null &&
                    selectedDetailSong?.songId == activePreviewSongId &&
                    isPreviewPlaying,
                onTogglePreview = ::togglePinnedPreview,
                onDismiss = { selectedDetailSong = null },
            )

            // Steam-Style 3-Format Share Dialog
            ShareRecapDialog(
                visible = showShareDialog,
                recap = activeRecap,
                resolvedSongThumbs = resolvedSongThumbs,
                onDismiss = { showShareDialog = false },
            )
        }
    }
}

@Composable
private fun ReplayStickyTopBar(
    year: Int,
    onClose: () -> Unit,
) {
    Surface(
        color = EchoReplayPalette.SurfaceCarbon,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                // Left back button + Brand cluster
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(36.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali (ESC)",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    PlayingEqualizerBars(
                        isPlaying = true,
                        barColor = EchoReplayPalette.AccentLime,
                        barWidth = 3.dp,
                        maxHeight = 18.dp,
                    )
                    Text(
                        text = "ECHO REPLAY $year",
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(EchoReplayPalette.BorderHairline),
            )
        }
    }
}

@Composable
private fun rememberFadeInFromTopProgress(
    visible: Boolean,
    delayMillis: Int,
    durationMillis: Int = 560,
): Float {
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = durationMillis,
            delayMillis = delayMillis,
            easing = SteamReplayEasing,
        ),
    )
    return progress
}

private fun Modifier.fadeInFromTop(
    progress: Float,
    offsetY: Dp = 24.dp,
): Modifier = graphicsLayer {
    val clamped = progress.coerceIn(0f, 1f)
    alpha = clamped
    translationY = -offsetY.toPx() * (1f - clamped)
}

@Composable
private fun ReplayHeroAndHighlightsStage(
    recap: YearlyRecapData,
    resolvedThumbs: Map<String, String>,
    activePreviewSongId: String?,
    isPreviewPlaying: Boolean,
    heroIntroTriggered: Boolean,
    onOpenShare: () -> Unit,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mosaicSongs = recap.topSongs.ifEmpty { recap.allSongs }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        // Full-bleed Steam-style angled mosaic backdrop seamlessly merging behind Hero + Bento Grid (no card/border)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(660.dp)
                .clipToBounds(),
        ) {
            if (mosaicSongs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = -10f
                            scaleX = 1.24f
                            scaleY = 1.24f
                            alpha = 0.24f
                        },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    for (col in 0 until 6) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            for (row in 0 until 2) {
                                val song = mosaicSongs[(col * 2 + row) % mosaicSongs.size]
                                SongArtworkThumbnail(
                                    song = song,
                                    resolvedThumbs = resolvedThumbs,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(DesktopRadii.Button),
                                )
                            }
                        }
                    }
                }
            }

            // Directional Steam olive-lime atmospheric wash fading seamlessly into CanvasVoid behind the Bento Grid
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.88f),
                                Color(0xCC161E08),
                                Color(0xB824330B),
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(1800f, 360f),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.52f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.50f),
                                0.86f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.94f),
                                1.0f to EchoReplayPalette.CanvasVoid,
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Borderless Hero Typography sitting directly on the seamless stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 54.dp, bottom = 44.dp, start = 28.dp, end = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Echo Desktop",
                    color = EchoReplayPalette.AccentLime,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "ECHO REPLAY ${recap.year}",
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 82.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-2.2).sp,
                )
                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onOpenShare,
                    shape = DesktopRadii.Button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EchoReplayPalette.AccentLime,
                        contentColor = EchoReplayPalette.CanvasVoid,
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan Replay", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(26.dp))

                val headlineProgress = rememberFadeInFromTopProgress(
                    visible = heroIntroTriggered,
                    delayMillis = 160,
                    durationMillis = 720,
                )
                val subtitleProgress = rememberFadeInFromTopProgress(
                    visible = heroIntroTriggered,
                    delayMillis = 400,
                    durationMillis = 700,
                )

                Text(
                    text = "Tahun ini, kamu menghabiskan ${YearlyRecapAggregator.formatHoursMinutes(recap.totalListenedMs)} mendengarkan musik di Echo...",
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fadeInFromTop(headlineProgress, offsetY = 28.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Berikut beberapa sorotan musikmu sepanjang ${recap.year}...",
                    color = EchoReplayPalette.TextSecondary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fadeInFromTop(subtitleProgress, offsetY = 24.dp),
                )
            }

            // 3x2 Highlights Bento Grid seamlessly emerging from the hero backdrop
            HighlightsBentoSection(
                recap = recap,
                resolvedThumbs = resolvedThumbs,
                activePreviewSongId = activePreviewSongId,
                isPreviewPlaying = isPreviewPlaying,
                heroIntroTriggered = heroIntroTriggered,
                onHoverSong = onHoverSong,
                onClickSong = onClickSong,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 24.dp),
            )
        }
    }
}

/**
 * 3x2 Steam Replay Highlights Bento Grid:
 * Row 1: 3 stat cards (2 with signature -13 deg tilted numerals + faint grid lines).
 * Row 2: 3 clickable Top Song capsules with hover preview & click-to-expand detail modal.
 */
@Composable
private fun HighlightsBentoSection(
    recap: YearlyRecapData,
    resolvedThumbs: Map<String, String>,
    activePreviewSongId: String?,
    isPreviewPlaying: Boolean,
    heroIntroTriggered: Boolean,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val row1CardProgress = List(3) { index ->
        rememberFadeInFromTopProgress(
            visible = heroIntroTriggered,
            delayMillis = 680 + index * 190,
            durationMillis = 740,
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Row 1: 3 Big Metric Bento Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Card 1: Upright Songs Played + Steam-style top-left replay badge
            TiltedBentoMetricCard(
                heroValue = YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueSongs),
                heroLabel = "Lagu Diputar",
                heroSubtitle = null,
                tiltDeg = 0f,
                bottomLeftVal = YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueArtists),
                bottomLeftLbl = "Artis Unik",
                bottomRightVal = YearlyRecapAggregator.formatIndonesianNumber(recap.activeDays),
                bottomRightLbl = "Hari Aktif",
                cornerBrandTop = "Echo Desktop",
                cornerBrandMain = "ECHO REPLAY ${recap.year}",
                modifier = Modifier
                    .weight(1f)
                    .fadeInFromTop(row1CardProgress[0], offsetY = 36.dp),
            )

            // Card 2: Tilted Total Listening Hours
            val durationVal = if (recap.totalHours >= 1) {
                "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalHours)} Jam"
            } else {
                "${recap.totalMinutes} Mnt"
            }
            TiltedBentoMetricCard(
                heroValue = durationVal,
                heroLabel = "Waktu Dengar",
                heroSubtitle = null,
                tiltDeg = -13f,
                bottomLeftVal = YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays),
                bottomLeftLbl = "Kali Diputar",
                bottomRightVal = YearlyRecapAggregator.formatIndonesianNumber(recap.totalMinutes),
                bottomRightLbl = "Total Menit",
                modifier = Modifier
                    .weight(1f)
                    .fadeInFromTop(row1CardProgress[1], offsetY = 36.dp),
            )

            // Card 3: Tilted Longest Streak + Date Span
            val streakRange = if (recap.streakSpotlight.days > 0) {
                "${recap.streakSpotlight.startDateLabel} – ${recap.streakSpotlight.endDateLabel}"
            } else {
                "Belum ada streak"
            }
            TiltedBentoMetricCard(
                heroValue = "${recap.longestStreakDays} Hari",
                heroLabel = "Streak Terpanjang",
                heroSubtitle = streakRange,
                tiltDeg = -13f,
                bottomLeftVal = "${recap.streakSpotlight.uniqueSongsInStreak}",
                bottomLeftLbl = "Lagu di Streak",
                bottomRightVal = recap.peakMonthIndex.let { idx ->
                    if (idx in 0..11) YearlyRecapAggregator.MONTH_LABELS_ID[idx] else "—"
                },
                bottomRightLbl = "Bulan Puncak",
                modifier = Modifier
                    .weight(1f)
                    .fadeInFromTop(row1CardProgress[2], offsetY = 36.dp),
            )
        }

        // Row 2: Top 3 Song Capsules (hover preview + click to open Detail Modal)
        val top3 = recap.topSongs.take(3)
        if (top3.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                top3.forEachIndexed { index, song ->
                    val songCardProgress = rememberFadeInFromTopProgress(
                        visible = heroIntroTriggered,
                        delayMillis = 1280 + index * 190,
                        durationMillis = 740,
                    )
                    BentoTopSongCard(
                        song = song,
                        resolvedThumbs = resolvedThumbs,
                        isPlayingPreview = isPreviewPlaying && activePreviewSongId == song.songId,
                        onHoverChanged = { hovered -> onHoverSong(song, hovered) },
                        onClick = { onClickSong(song) },
                        modifier = Modifier
                            .weight(1f)
                            .fadeInFromTop(songCardProgress, offsetY = 36.dp),
                    )
                }
                repeat((3 - top3.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TiltedBentoMetricCard(
    heroValue: String,
    heroLabel: String,
    heroSubtitle: String?,
    tiltDeg: Float,
    bottomLeftVal: String,
    bottomLeftLbl: String,
    bottomRightVal: String,
    bottomRightLbl: String,
    cornerBrandTop: String? = null,
    cornerBrandMain: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = DesktopRadii.Card,
        color = Color(0xFF0C1006),
        border = BorderStroke(1.dp, EchoReplayPalette.OliveCardBorder),
        modifier = modifier.height(380.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF2B3A10),
                            Color(0xFF151E09),
                            Color(0xFF0A0C06),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(980f, 980f),
                    ),
                )
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                EchoReplayPalette.AccentLime.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.16f),
                            radius = size.width * 0.78f,
                        ),
                    )
                    if (tiltDeg == 0f) {
                        val center = Offset(size.width * 0.5f, size.height * 0.44f)
                        listOf(0.20f, 0.34f, 0.48f).forEach { factor ->
                            drawCircle(
                                color = EchoReplayPalette.AccentLime.copy(alpha = 0.07f),
                                radius = size.minDimension * factor,
                                center = center,
                                style = Stroke(width = 1.8.dp.toPx()),
                            )
                        }
                    }
                    // Subtle tilted square grid matching Steam Replay's bento card backdrop
                    rotate(degrees = if (tiltDeg != 0f) tiltDeg else -8f) {
                        val step = 64.dp.toPx()
                        var x = -size.width
                        while (x < size.width * 2f) {
                            drawLine(
                                color = Color(0x13FFFFFF),
                                start = Offset(x, -size.height),
                                end = Offset(x, size.height * 2f),
                                strokeWidth = 1.dp.toPx(),
                            )
                            x += step
                        }
                        var y = -size.height
                        while (y < size.height * 2f) {
                            drawLine(
                                color = Color(0x13FFFFFF),
                                start = Offset(-size.width, y),
                                end = Offset(size.width * 2f, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                            y += step
                        }
                    }
                }
                .padding(26.dp),
        ) {
            if (!cornerBrandTop.isNullOrBlank() && !cornerBrandMain.isNullOrBlank()) {
                Column(modifier = Modifier.align(Alignment.TopStart)) {
                    Text(
                        text = cornerBrandTop,
                        color = EchoReplayPalette.AccentLime,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = cornerBrandMain,
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.4).sp,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 44.dp)
                    .graphicsLayer { rotationZ = tiltDeg },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = heroValue,
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = if (tiltDeg != 0f) 68.sp else 86.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.5).sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = heroLabel,
                    color = EchoReplayPalette.AccentLime,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                if (!heroSubtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = heroSubtitle,
                        color = EchoReplayPalette.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bottomLeftVal,
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = bottomLeftLbl,
                        color = EchoReplayPalette.TextMuted,
                        fontSize = 14.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bottomRightVal,
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = bottomRightLbl,
                        color = EchoReplayPalette.TextMuted,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BentoTopSongCard(
    song: RecapSongStat,
    resolvedThumbs: Map<String, String>,
    isPlayingPreview: Boolean,
    onHoverChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered, song.songId) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(song.songId) {
        onDispose { onHoverChanged(false) }
    }
    val imageScale by animateFloatAsState(
        targetValue = if (isHovered) 1.09f else 1f,
        animationSpec = tween(durationMillis = 520, easing = SteamReplayEasing),
    )
    val scrimTopAlpha by animateFloatAsState(if (isHovered) 0.10f else 0.34f, tween(480, easing = SteamReplayEasing))
    val scrimMidAlpha by animateFloatAsState(if (isHovered) 0.34f else 0.68f, tween(480, easing = SteamReplayEasing))
    val scrimBotAlpha by animateFloatAsState(if (isHovered) 0.78f else 0.94f, tween(480, easing = SteamReplayEasing))
    val fogAlpha by animateFloatAsState(if (isHovered) 0.15f else 0.38f, tween(480, easing = SteamReplayEasing))
    val yellowFog = EchoReplayPalette.AccentLime

    Surface(
        shape = DesktopRadii.Card,
        color = EchoReplayPalette.SurfaceObsidian,
        border = BorderStroke(
            width = 1.dp,
            color = EchoReplayPalette.BorderHairline,
        ),
        modifier = modifier
            .height(380.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            SongArtworkThumbnail(
                song = song,
                resolvedThumbs = resolvedThumbs,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = imageScale
                        scaleY = imageScale
                    },
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                EchoReplayPalette.CanvasVoid.copy(alpha = scrimTopAlpha),
                                EchoReplayPalette.CanvasVoid.copy(alpha = scrimMidAlpha),
                                EchoReplayPalette.CanvasVoid.copy(alpha = scrimBotAlpha),
                            ),
                        ),
                    ),
            )

            // Yellow fog mist (stronger at idle, fades smoothly on hover)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    yellowFog.copy(alpha = fogAlpha * 0.45f),
                                    yellowFog.copy(alpha = fogAlpha),
                                ),
                            ),
                        )
                    },
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = song.title,
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = song.artist,
                    color = EchoReplayPalette.TextSecondary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = formatPctLabel(song.sharePct),
                            color = yellowFog,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            text = "Waktu Dengar",
                            color = EchoReplayPalette.TextBone,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = YearlyRecapAggregator.formatIndonesianNumber(song.playCount),
                            color = EchoReplayPalette.TextPrimary,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            text = "Kali Diputar",
                            color = EchoReplayPalette.TextBone,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestonesSection(
    recap: YearlyRecapData,
    animateTrigger: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = DesktopRadii.Card,
        color = EchoReplayPalette.OliveBackdrop,
        border = BorderStroke(1.dp, EchoReplayPalette.OliveCardBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 44.dp, vertical = 38.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 10.dp),
            ) {
                Text(
                    text = "Perjalanan Dengar ${recap.year}",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    text = "Lihat bagaimana riwayat dengarmu sepanjang tahun ini",
                    color = EchoReplayPalette.TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            MilestoneProgressBarRow(
                icon = Icons.Default.MusicNote,
                prefixText = "Kamu memutar",
                targetValue = recap.uniqueSongs,
                unitSuffix = "lagu berbeda",
                fillFraction = (recap.uniqueSongs.toFloat() / 360f).coerceIn(0.06f, 1f),
                markerFraction = 0.50f,
                markerLabel = "Target eksplorasi: 150 lagu",
                animateTrigger = animateTrigger,
                accentColor = EchoReplayPalette.AccentLime,
                animationDelayMs = 0,
            )

            val hoursDisplay = recap.totalHours.coerceAtLeast(1)
            MilestoneProgressBarRow(
                icon = Icons.Default.Headphones,
                prefixText = "Total mendengarkan sekitar",
                targetValue = hoursDisplay,
                unitSuffix = "jam (${YearlyRecapAggregator.formatIndonesianNumber(recap.totalMinutes)} mnt)",
                fillFraction = (recap.totalHours.toFloat() / 180f).coerceIn(0.06f, 1f),
                markerFraction = 0.50f,
                markerLabel = "Rata-rata ${recap.avgMinutesPerActiveDay} mnt / hari aktif",
                animateTrigger = animateTrigger,
                accentColor = EchoReplayPalette.AccentLime,
                animationDelayMs = 180,
            )

            MilestoneProgressBarRow(
                icon = Icons.Default.CalendarMonth,
                prefixText = "Streak terpanjangmu adalah",
                targetValue = recap.longestStreakDays,
                unitSuffix = "hari beruntun",
                fillFraction = (recap.longestStreakDays.toFloat() / 30f).coerceIn(0.06f, 1f),
                markerFraction = 0.50f,
                markerLabel = "Hari terlama: ${recap.longestDayLabel}",
                animateTrigger = animateTrigger,
                accentColor = EchoReplayPalette.AccentLime,
                animationDelayMs = 360,
            )
        }
    }
}

@Composable
private fun PlayPatternDonutSection(
    slices: List<PlayPatternSlice>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (slices.isEmpty()) return
    val activeIdx = selectedIndex.coerceIn(0, slices.lastIndex)
    val activeSlice = slices[activeIdx]
    val activeColor = donutSliceColor(activeIdx)
    val isDarkInkOnFill = activeColor == EchoReplayPalette.AccentLime || activeColor == EchoReplayPalette.AccentTeal

    Surface(
        shape = DesktopRadii.Card,
        color = EchoReplayPalette.SurfaceCarbon,
        border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 40.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Column {
                Text(
                    text = "Pola Putar Lagumu",
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    text = "Arahkan kursor ke segmen grafik untuk melihat perbandingan lagu andalan vs eksplorasi baru",
                    color = EchoReplayPalette.TextSecondary,
                    fontSize = 15.sp,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InteractivePlayPatternDonut(
                    slices = slices,
                    selectedIndex = activeIdx,
                    onSelectIndex = onSelectIndex,
                )

                // Linked 2-Box Steam Comparison Callout (Filled Solid Box + Dashed Outline Box)
                AnimatedContent(
                    targetState = activeIdx to activeSlice,
                    transitionSpec = { fadeIn(tween(340, easing = SteamReplayEasing)) togetherWith fadeOut(tween(240)) },
                    modifier = Modifier.weight(1f),
                ) { (idx, slice) ->
                    val sliceColor = donutSliceColor(idx)
                    val darkText = sliceColor == EchoReplayPalette.AccentLime || sliceColor == EchoReplayPalette.AccentTeal
                    val primaryInk = if (darkText) EchoReplayPalette.CanvasVoid else EchoReplayPalette.TextPrimary
                    val secondaryInk = if (darkText) EchoReplayPalette.CanvasVoid.copy(alpha = 0.82f) else EchoReplayPalette.TextSecondary

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Left Filled Highlight Box
                        Surface(
                            shape = DesktopRadii.Button,
                            color = sliceColor,
                            modifier = Modifier
                                .weight(1f)
                                .height(220.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = formatPctLabel(slice.sharePct),
                                    color = primaryInk,
                                    fontSize = 52.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Column {
                                    Text(
                                        text = slice.label,
                                        color = primaryInk,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = slice.description,
                                        color = secondaryInk,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // Right Dashed-Outline Context Box (matching Steam's dotted comparison box)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(220.dp)
                                .clip(DesktopRadii.Button)
                                .background(EchoReplayPalette.SurfaceObsidian)
                                .drawBehind {
                                    drawRoundRect(
                                        color = sliceColor.copy(alpha = 0.78f),
                                        style = Stroke(
                                            width = 2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                        ),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                    )
                                }
                                .padding(24.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = YearlyRecapAggregator.formatHoursMinutes(
                                        slice.totalListenedMs,
                                        shortMinuteSuffix = true,
                                    ),
                                    color = sliceColor,
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Column {
                                    Text(
                                        text = slice.secondaryTitle,
                                        color = EchoReplayPalette.TextPrimary,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = slice.secondaryDetail,
                                        color = EchoReplayPalette.TextSecondary,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarAndNumbersSplitSection(
    recap: YearlyRecapData,
    animateTrigger: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Left: 4-Axis Radar ("You are what you Play" -> "Ritme Waktu Dengar")
        Surface(
            shape = DesktopRadii.Card,
            color = EchoReplayPalette.SurfaceCarbon,
            border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
            modifier = Modifier.weight(1f),
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column {
                    Text(
                        text = "Ritme Waktu Dengar",
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                    )
                    Text(
                        text = "Distribusi waktu paling sering kamu memutar musik di Echo",
                        color = EchoReplayPalette.TextSecondary,
                        fontSize = 14.5.sp,
                    )
                }

                ListeningRhythmRadarChart(
                    distribution = recap.timeOfDay,
                    animateTrigger = animateTrigger,
                )

                Surface(
                    shape = DesktopRadii.Button,
                    color = EchoReplayPalette.SurfaceObsidian,
                    border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = recap.persona.headline,
                            color = EchoReplayPalette.AccentLime,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = recap.persona.description,
                            color = EchoReplayPalette.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
        }

        // Right: "Dalam Angka" Dotted-Leader Telemetry Table (Steam's "By the Numbers")
        Surface(
            shape = DesktopRadii.Card,
            color = EchoReplayPalette.SurfaceCarbon,
            border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
            modifier = Modifier.weight(1f),
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Column {
                    Text(
                        text = "Dalam Angka",
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                    )
                    Text(
                        text = "Ringkasan metrik pendengaranmu tahun ${recap.year}",
                        color = EchoReplayPalette.TextSecondary,
                        fontSize = 14.5.sp,
                    )
                }

                val rows = listOf(
                    "Total Lagu Unik" to YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueSongs),
                    "Total Artis Unik" to YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueArtists),
                    "Total Pemutaran" to YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays),
                    "Hari Aktif Mendengar" to "${YearlyRecapAggregator.formatIndonesianNumber(recap.activeDays)} hari",
                    "Mulai Aktif di Bulan" to recap.firstActiveMonthLabel,
                    "Hari Paling Lama" to recap.longestDayLabel,
                    "Rata-rata / Hari Aktif" to "${recap.avgMinutesPerActiveDay} mnt",
                    "Artis #1 Tahun Ini" to (recap.topArtists.firstOrNull()?.name ?: "—"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    rows.forEachIndexed { idx, (label, value) ->
                        DottedLeaderStatRow(
                            label = label,
                            value = value,
                            accent = idx == 0 || idx == 7,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DottedLeaderStatRow(
    label: String,
    value: String,
    accent: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = EchoReplayPalette.TextSecondary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .height(2.dp)
                .drawBehind {
                    drawLine(
                        color = EchoReplayPalette.BorderActive,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f),
                    )
                },
        )
        Text(
            text = value,
            color = if (accent) EchoReplayPalette.AccentLime else EchoReplayPalette.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun TopSongsIntroDivider(
    modifier: Modifier = Modifier,
) {
    // Section Intro Divider matching Steam Replay 00:32
    Surface(
        shape = DesktopRadii.Card,
        color = EchoReplayPalette.SurfaceObsidian,
        border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp, horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Mari lihat lebih dekat lagu-lagu teratasmu...",
                color = EchoReplayPalette.TextPrimary,
                fontSize = 31.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.6).sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SongDeepDiveBanner(
    song: RecapSongStat,
    rank: Int,
    isVisible: Boolean,
    resolvedThumbs: Map<String, String>,
    isPreviewPlaying: Boolean,
    isPinned: Boolean,
    onHoverChanged: (Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val accent = songAccentColor(song.colorSlotIndex)
    val artUrl = resolveSongArtworkUrl(song, resolvedThumbs)
    val firstMonthName = if (song.firstPlayedMonthIndex in 0..11) {
        YearlyRecapAggregator.MONTH_FULL_LABELS_ID[song.firstPlayedMonthIndex]
    } else {
        "Tahun Ini"
    }
    val isOddRank = rank % 2 == 1
    val contentAlignment = if (isOddRank) Alignment.Start else Alignment.End
    val textAlign = if (isOddRank) TextAlign.Start else TextAlign.End
    val titleShadow = Shadow(
        color = Color(0xD9000000),
        offset = Offset(0f, 4f),
        blurRadius = 18f,
    )
    val bodyShadow = Shadow(
        color = Color(0xC0000000),
        offset = Offset(0f, 2f),
        blurRadius = 10f,
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered, song.songId) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(song.songId) {
        onDispose { onHoverChanged(false) }
    }

    val entranceProgress by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 1450, easing = SteamReplayEasing),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 660.dp)
            .graphicsLayer {
                val p = entranceProgress.coerceIn(0f, 1f)
                val s = 0.86f + 0.14f * p
                scaleX = s
                scaleY = s
                alpha = p
            }
            .clipToBounds()
            .background(EchoReplayPalette.CanvasVoid)
            .hoverable(interactionSource),
    ) {
        // Full-bleed atmospheric artwork backdrop matching Steam Replay per-game spotlights
        if (artUrl != null) {
            AsyncImage(
                model = artUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                alpha = if (isHovered || isPreviewPlaying) 0.56f else 0.48f,
            )
        }

        // Directional scrim: darker behind the text side so Steam-scale typography stays crisp
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = if (isOddRank) {
                            listOf(
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.88f),
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.54f),
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.28f),
                            )
                        } else {
                            listOf(
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.28f),
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.54f),
                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.88f),
                            )
                        },
                    ),
                ),
        )

        // Seamless vertical vignette blending top & bottom into CanvasVoid
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.86f),
                            0.18f to Color.Transparent,
                            0.64f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.58f),
                            0.90f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.92f),
                            1.0f to EchoReplayPalette.CanvasVoid,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 56.dp, vertical = 44.dp),
        ) {
            // Top-left cover art preserved + Steam-sized alternating title & stats block
            Box(modifier = Modifier.fillMaxWidth()) {
                // Album cover ALWAYS pinned at top-left corner (no border)
                SongArtworkThumbnail(
                    song = song,
                    resolvedThumbs = resolvedThumbs,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(108.dp)
                        .clip(DesktopRadii.Button)
                        .clickable(onClick = onOpenDetail)
                        .pointerHoverIcon(PointerIcon.Hand),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = if (isOddRank) 128.dp else 36.dp,
                            start = if (isOddRank) 0.dp else 140.dp,
                        ),
                    horizontalAlignment = contentAlignment,
                ) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 58.sp,
                        lineHeight = 62.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.4).sp,
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(shadow = titleShadow),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = song.artist,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(shadow = bodyShadow),
                    )

                    Spacer(modifier = Modifier.height(34.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(44.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DeepDiveStatCol(
                            value = formatPctLabel(song.sharePct),
                            label = "dari Total Waktu",
                            horizontalAlignment = contentAlignment,
                            shadow = bodyShadow,
                        )
                        DeepDiveStatCol(
                            value = YearlyRecapAggregator.formatIndonesianNumber(song.playCount),
                            label = "Kali Diputar",
                            horizontalAlignment = contentAlignment,
                            shadow = bodyShadow,
                        )
                        DeepDiveStatCol(
                            value = "${song.longestStreakDays}",
                            label = "Hari Streak",
                            horizontalAlignment = contentAlignment,
                            shadow = bodyShadow,
                        )
                        DeepDiveStatCol(
                            value = YearlyRecapAggregator.formatHoursMinutes(song.totalListenedMs, shortMinuteSuffix = true),
                            label = "Total Durasi",
                            horizontalAlignment = contentAlignment,
                            shadow = bodyShadow,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(44.dp))

            Text(
                text = "Pertama kali diputar di bulan $firstMonthName.",
                color = Color.White.copy(alpha = 0.86f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                style = LocalTextStyle.current.copy(shadow = bodyShadow),
                modifier = Modifier.padding(start = 52.dp, bottom = 12.dp),
            )

            // Tall Steam-style 12-Month Playtime Bar Chart
            SongMonthlyBarChart(
                song = song,
                barColor = accent,
                chartHeight = 260.dp,
                steamStyle = true,
                animateTrigger = isVisible,
            )
        }
    }
}

@Composable
private fun DeepDiveStatCol(
    value: String,
    label: String,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    shadow: Shadow? = null,
) {
    Column(horizontalAlignment = horizontalAlignment) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 38.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.6).sp,
            style = LocalTextStyle.current.copy(shadow = shadow),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            style = LocalTextStyle.current.copy(shadow = shadow),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyStackedSection(
    recap: YearlyRecapData,
    resolvedThumbs: Map<String, String>,
    animateTrigger: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = DesktopRadii.Card,
        color = EchoReplayPalette.SurfaceCarbon,
        border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(36.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                text = "Waktu Dengar per Bulan",
                color = EchoReplayPalette.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            StackedMonthlyPlaytimeChart(
                monthlyStats = recap.monthlyStats,
                resolvedThumbs = resolvedThumbs,
                animateTrigger = animateTrigger,
            )
        }
    }
}

@Composable
private fun StreakAndExplorerSection(
    recap: YearlyRecapData,
    resolvedThumbs: Map<String, String>,
    streakTriggered: Boolean,
    mode: ExplorerMode,
    onModeChange: (ExplorerMode) -> Unit,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Peak Streak Spotlight Banner matching Steam Replay's calendar-grid + center-expanding ruler
        val spotlight = recap.streakSpotlight
        if (spotlight.days > 0 && spotlight.dominantSong != null) {
            val dom = spotlight.dominantSong
            val rulerProgress = remember(spotlight.days, spotlight.startDateLabel) {
                Animatable(0f)
            }
            LaunchedEffect(streakTriggered, spotlight.days, spotlight.startDateLabel) {
                if (streakTriggered) {
                    rulerProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 1250, easing = SteamReplayEasing),
                    )
                }
            }

            Surface(
                shape = DesktopRadii.Card,
                color = Color(0xFF141106),
                border = BorderStroke(1.dp, Color(0xFF4A3F0B)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .drawBehind {
                            // Top-left yellow radial wash matching Echo Replay yellow theme
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFFB89B0C).copy(alpha = 0.68f),
                                        Color(0xFF665606).copy(alpha = 0.45f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.14f, size.height * 0.18f),
                                    radius = size.width * 0.62f,
                                ),
                            )
                            // Tilted calendar grid with subtle day numbers in cell corners
                            rotate(degrees = -14f) {
                                val cellW = 132.dp.toPx()
                                val cellH = 98.dp.toPx()
                                val cols = ((size.width * 2.4f) / cellW).toInt().coerceAtLeast(1)
                                val rows = ((size.height * 2.4f) / cellH).toInt().coerceAtLeast(1)
                                val startX = -size.width * 0.4f
                                val startY = -size.height * 0.4f

                                for (c in 0..cols) {
                                    val x = startX + c * cellW
                                    drawLine(
                                        color = Color(0x14FFFFFF),
                                        start = Offset(x, startY),
                                        end = Offset(x, startY + rows * cellH),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                }
                                for (r in 0..rows) {
                                    val y = startY + r * cellH
                                    drawLine(
                                        color = Color(0x14FFFFFF),
                                        start = Offset(startX, y),
                                        end = Offset(startX + cols * cellW, y),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                }
                                for (r in 0 until rows) {
                                    for (c in 0 until cols) {
                                        val dayNum = ((r * 7 + c) % 31) + 1
                                        val measured = textMeasurer.measure(
                                            text = dayNum.toString(),
                                            style = TextStyle(
                                                color = Color(0x18FFFFFF),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                        val tx = startX + (c + 1) * cellW - measured.size.width - 10.dp.toPx()
                                        val ty = startY + r * cellH + 8.dp.toPx()
                                        drawText(
                                            textLayoutResult = measured,
                                            topLeft = Offset(tx, ty),
                                        )
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 48.dp, vertical = 44.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Streak Harian Terpanjangmu: ${spotlight.days}",
                            color = Color.White,
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.6).sp,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(26.dp))

                        // Ruler / penggaris expanding from center outward to left & right
                        val p = rulerProgress.value.coerceIn(0f, 1f)
                        val segments = spotlight.days.coerceIn(1, 31)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(22.dp),
                        ) {
                            if (p > 0.005f) {
                                val midY = size.height * 0.5f
                                val centerX = size.width * 0.5f
                                val halfSpan = (size.width * 0.5f) * p
                                val leftX = centerX - halfSpan
                                val rightX = centerX + halfSpan
                                val strokeMain = 2.5.dp.toPx()
                                val strokeTick = 1.5.dp.toPx()
                                val endCapHalfH = 9.dp.toPx()
                                val tickHalfH = 5.dp.toPx()

                                // Main horizontal ruler line
                                drawLine(
                                    color = Color.White,
                                    start = Offset(leftX, midY),
                                    end = Offset(rightX, midY),
                                    strokeWidth = strokeMain,
                                )

                                // Moving outer end-caps expanding outward from center
                                drawLine(
                                    color = Color.White,
                                    start = Offset(leftX, midY - endCapHalfH),
                                    end = Offset(leftX, midY + endCapHalfH),
                                    strokeWidth = strokeMain,
                                )
                                drawLine(
                                    color = Color.White,
                                    start = Offset(rightX, midY - endCapHalfH),
                                    end = Offset(rightX, midY + endCapHalfH),
                                    strokeWidth = strokeMain,
                                )

                                // Intermediate day tick marks revealed as ruler reaches them
                                for (i in 1 until segments) {
                                    val tickX = (i.toFloat() / segments.toFloat()) * size.width
                                    if (tickX in (leftX + 4f)..(rightX - 4f)) {
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.92f),
                                            start = Offset(tickX, midY - tickHalfH),
                                            end = Offset(tickX, midY + tickHalfH),
                                            strokeWidth = strokeTick,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val labelAlpha = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .graphicsLayer { alpha = labelAlpha },
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = spotlight.startDateLabel,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = spotlight.endDateLabel,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Spacer(modifier = Modifier.height(34.dp))

                        Text(
                            text = "Selama waktu ini, kamu paling sering memutar ${dom.title}",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        SongArtworkThumbnail(
                            song = dom,
                            resolvedThumbs = resolvedThumbs,
                            modifier = Modifier
                                .size(156.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onClickSong(dom) }
                                .pointerHoverIcon(PointerIcon.Hand),
                        )
                    }
                }
            }
        }

        // Explorer: TIMELINE VIEW | GRID VIEW (Steam Replay 01:08 - 01:11)
        Surface(
            shape = DesktopRadii.Card,
            color = EchoReplayPalette.SurfaceCarbon,
            border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Text(
                    text = "Jelajahi lagu yang kamu putar tahun ini",
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                )

                // Segmented Toggle: TIMELINE VIEW | GRID VIEW
                Row(
                    modifier = Modifier
                        .clip(DesktopRadii.Button)
                        .background(EchoReplayPalette.SurfaceObsidian)
                        .border(1.dp, EchoReplayPalette.BorderHairline, DesktopRadii.Button)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ExplorerMode.entries.forEach { tab ->
                        val selected = tab == mode
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (selected) EchoReplayPalette.AccentLime else Color.Transparent)
                                .clickable { onModeChange(tab) }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (tab == ExplorerMode.TIMELINE) Icons.Default.Timeline else Icons.Default.GridView,
                                contentDescription = null,
                                tint = if (selected) EchoReplayPalette.CanvasVoid else EchoReplayPalette.TextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = tab.label,
                                color = if (selected) EchoReplayPalette.CanvasVoid else EchoReplayPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn(tween(340, easing = SteamReplayEasing)) togetherWith fadeOut(tween(240)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { activeMode ->
                    when (activeMode) {
                        ExplorerMode.TIMELINE -> ExplorerTimelineView(
                            year = recap.year,
                            timelineMonths = recap.timelineMonths,
                            resolvedThumbs = resolvedThumbs,
                            onHoverSong = onHoverSong,
                            onClickSong = onClickSong,
                        )
                        ExplorerMode.GRID -> ExplorerGridView(
                            songs = recap.allSongs,
                            resolvedThumbs = resolvedThumbs,
                            onHoverSong = onHoverSong,
                            onClickSong = onClickSong,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExplorerTimelineView(
    year: Int,
    timelineMonths: List<TimelineMonthGroup>,
    resolvedThumbs: Map<String, String>,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
) {
    if (timelineMonths.isEmpty()) {
        Text(
            text = "Belum ada histori bulanan untuk ditampilkan.",
            color = EchoReplayPalette.TextMuted,
            fontSize = 13.5.sp,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        timelineMonths.forEachIndexed { index, group ->
            val isRightSide = index % 2 == 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                // Left half
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 0.dp, bottom = 26.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    if (!isRightSide) {
                        TimelineMonthBranch(
                            year = year,
                            group = group,
                            alignEnd = true,
                            resolvedThumbs = resolvedThumbs,
                            onHoverSong = onHoverSong,
                            onClickSong = onClickSong,
                        )
                    }
                }

                // Center dotted vertical timeline spine
                Canvas(
                    modifier = Modifier
                        .width(20.dp)
                        .fillMaxHeight(),
                ) {
                    val cx = size.width * 0.5f
                    val dotRadius = 2.dp.toPx()
                    val step = 10.dp.toPx()
                    var y = 6.dp.toPx()
                    while (y < size.height) {
                        drawCircle(
                            color = EchoReplayPalette.AccentLime.copy(alpha = 0.72f),
                            radius = dotRadius,
                            center = Offset(cx, y),
                        )
                        y += step
                    }
                }

                // Right half
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 0.dp, bottom = 26.dp),
                    contentAlignment = Alignment.TopStart,
                ) {
                    if (isRightSide) {
                        TimelineMonthBranch(
                            year = year,
                            group = group,
                            alignEnd = false,
                            resolvedThumbs = resolvedThumbs,
                            onHoverSong = onHoverSong,
                            onClickSong = onClickSong,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineMonthBranch(
    year: Int,
    group: TimelineMonthGroup,
    alignEnd: Boolean,
    resolvedThumbs: Map<String, String>,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        // Month header + horizontal connector line touching the center spine
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        ) {
            Text(
                text = group.fullLabel.uppercase(),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(
                    start = if (alignEnd) 0.dp else 14.dp,
                    end = if (alignEnd) 14.dp else 0.dp,
                    bottom = 4.dp,
                ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.32f)
                    .height(2.dp)
                    .background(EchoReplayPalette.AccentLime.copy(alpha = 0.85f)),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (alignEnd) 0.dp else 14.dp,
                    end = if (alignEnd) 14.dp else 0.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(
                space = 10.dp,
                alignment = if (alignEnd) Alignment.End else Alignment.Start,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            group.entries.forEach { entry ->
                TimelinePosterCard(
                    song = entry.song,
                    badgeText = if (entry.isFirstPlayedThisYear) "PERTAMA DI $year" else null,
                    pctText = formatPctLabel(entry.shareOfMonthPct),
                    resolvedThumbs = resolvedThumbs,
                    onHoverSong = onHoverSong,
                    onClick = { onClickSong(entry.song) },
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TimelinePosterCard(
    song: RecapSongStat,
    badgeText: String?,
    pctText: String,
    resolvedThumbs: Map<String, String>,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered, song.songId) {
        onHoverSong(song, isHovered)
    }
    DisposableEffect(song.songId) {
        onDispose { onHoverSong(song, false) }
    }

    Box(
        modifier = Modifier
            .width(154.dp)
            .height(222.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(EchoReplayPalette.SurfaceObsidian)
            .then(
                if (isHovered) {
                    Modifier.border(1.5.dp, EchoReplayPalette.BorderActive, RoundedCornerShape(3.dp))
                } else {
                    Modifier
                },
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        SongArtworkThumbnail(
            song = song,
            resolvedThumbs = resolvedThumbs,
            modifier = Modifier.fillMaxSize(),
        )

        // Top yellow/lime "PERTAMA DI <YEAR>" strip matching Steam's "FIRST PLAYED IN <YEAR>"
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(EchoReplayPalette.AccentLime)
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    color = EchoReplayPalette.CanvasVoid,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                )
            }
        }

        // Bottom-center crisp white percentage pill matching Steam Timeline
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color.White,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
        ) {
            Text(
                text = pctText,
                color = Color(0xFF101318),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExplorerGridView(
    songs: List<RecapSongStat>,
    resolvedThumbs: Map<String, String>,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClickSong: (RecapSongStat) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        songs.forEach { song ->
            ExplorerSongTile(
                song = song,
                badgeText = if (song.rank <= 5) "TOP #${song.rank}" else null,
                footerText = "${song.playCount}x · ${formatPctLabel(song.sharePct)}",
                resolvedThumbs = resolvedThumbs,
                onHoverSong = onHoverSong,
                onClick = { onClickSong(song) },
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ExplorerSongTile(
    song: RecapSongStat,
    badgeText: String?,
    footerText: String,
    resolvedThumbs: Map<String, String>,
    onHoverSong: (RecapSongStat, Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered, song.songId) {
        onHoverSong(song, isHovered)
    }
    DisposableEffect(song.songId) {
        onDispose { onHoverSong(song, false) }
    }
    Column(
        modifier = Modifier
            .width(184.dp)
            .clip(DesktopRadii.Button)
            .background(EchoReplayPalette.SurfaceObsidian)
            .border(
                width = 1.dp,
                color = if (isHovered) EchoReplayPalette.BorderActive else EchoReplayPalette.BorderHairline,
                shape = DesktopRadii.Button,
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick),
    ) {
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EchoReplayPalette.AccentLime)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    color = EchoReplayPalette.CanvasVoid,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
        ) {
            SongArtworkThumbnail(
                song = song,
                resolvedThumbs = resolvedThumbs,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, EchoReplayPalette.CanvasVoid.copy(alpha = 0.88f)),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = song.title,
                    color = EchoReplayPalette.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    color = EchoReplayPalette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(EchoReplayPalette.CanvasVoid)
                .padding(vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = footerText,
                color = EchoReplayPalette.TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun RecapAudioControlPill(
    volume: Float,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
) {
    val effectiveMuted = muted || volume <= 0.001f
    val icon = when {
        effectiveMuted -> Icons.AutoMirrored.Filled.VolumeOff
        volume < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
        else -> Icons.AutoMirrored.Filled.VolumeUp
    }

    Surface(
        shape = DesktopRadii.Button,
        color = EchoReplayPalette.SurfaceObsidian,
        border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
        modifier = Modifier.height(34.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onToggleMute),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (effectiveMuted) "Bunyikan Audio (M)" else "Bisukan Audio (M)",
                    tint = if (effectiveMuted) EchoReplayPalette.TextMuted else EchoReplayPalette.AccentLime,
                    modifier = Modifier.size(15.dp),
                )
            }

            RecapVolumeSlider(
                value = if (muted) 0f else volume,
                muted = effectiveMuted,
                onValueChange = onVolumeChange,
            )
        }
    }
}

@Composable
private fun RecapVolumeSlider(
    value: Float,
    muted: Boolean,
    onValueChange: (Float) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    val active = isHovered || isDragging
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val thumbRadiusTarget = if (active) 5.75f else 5f
    val thumbRadius by animateFloatAsState(
        targetValue = thumbRadiusTarget,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
    )

    Canvas(
        modifier = Modifier
            .width(64.dp)
            .height(24.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    latestOnValueChange((offset.x / w).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        isDragging = true
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        latestOnValueChange((startOffset.x / w).coerceIn(0f, 1f))
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        latestOnValueChange((change.position.x / w).coerceIn(0f, 1f))
                    },
                )
            },
    ) {
        val trackHeight = 3.dp.toPx()
        val cy = size.height / 2f
        val radiusPx = thumbRadius.dp.toPx()
        val usableWidth = (size.width - radiusPx * 2f).coerceAtLeast(1f)
        val clamped = value.coerceIn(0f, 1f)
        val fillX = radiusPx + usableWidth * clamped

        drawLine(
            color = Color(0x33FFFFFF),
            start = Offset(radiusPx, cy),
            end = Offset(size.width - radiusPx, cy),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
        )

        if (fillX > radiusPx) {
            drawLine(
                color = if (muted) Color(0xFF6A6D75) else EchoReplayPalette.AccentLime,
                start = Offset(radiusPx, cy),
                end = Offset(fillX, cy),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )
        }

        drawCircle(
            color = EchoReplayPalette.TextPrimary,
            radius = radiusPx,
            center = Offset(fillX, cy),
        )
    }
}
