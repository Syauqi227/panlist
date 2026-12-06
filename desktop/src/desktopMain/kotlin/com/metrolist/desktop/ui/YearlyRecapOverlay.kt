package com.metrolist.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.desktop.player.DesktopPlaybackManager
import com.metrolist.desktop.recap.MonthListeningStat
import com.metrolist.desktop.recap.RecapArtistStat
import com.metrolist.desktop.recap.RecapAudioController
import com.metrolist.desktop.recap.RecapPosterExporter
import com.metrolist.desktop.recap.RecapSongStat
import com.metrolist.desktop.recap.YearlyRecapAggregator
import com.metrolist.desktop.recap.YearlyRecapData
import com.metrolist.desktop.repository.DesktopMusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt

private object RecapPalette {
    val Scrim = Color(0xCC101114)
    val Void = Color(0xFF08090A)
    val Carbon = Color(0xFF0F1011)
    val Lime = Color(0xFFE4F222)
    val Cream = Color(0xFFF4F1EA)
    val CreamInk = Color(0xFF08090A)
    val CreamLabel = Color(0xFF57534A)
    val CreamBody = Color(0xFF47433B)
    val Emerald = Color(0xFF0E2F23)
    val EmeraldMint = Color(0xFFB9D5C9)
    val EmeraldBarNormal = Color(0xFF1E5640)
    val Terracotta = Color(0xFF6E1F1B)
    val TerracottaCream = Color(0xFFFAF7F0)
    val TerracottaMuted = Color(0xFFF3D6CF)
    val Charcoal = Color(0xFF121210)
    val CharcoalSub = Color(0xFFB7B5AE)
    val CharcoalRowSub = Color(0xFF9C9B94)
    val Teal = Color(0xFF0B2D36)
    val TealMuted = Color(0xFFA8CDD6)
    val LimeTile = Color(0xFFD5E31C)
    val LimeInkSecondary = Color(0xFF1D2005)
}

private val StoryEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RiseEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private const val SLIDE_DURATION_MS = 6500L
private const val TOTAL_SLIDES = 8

@Composable
fun YearlyRecapOverlay(
    repository: DesktopMusicRepository,
    onClose: () -> Unit,
    onRegisterKeyHandler: ((KeyEvent) -> Boolean) -> Unit,
    playbackManager: DesktopPlaybackManager? = null,
) {
    val currentYear = remember { LocalDate.now().year }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var activeRecap by remember {
        mutableStateOf(YearlyRecapAggregator.aggregate(currentYear, emptyList()))
    }

    val resolvedArtistPhotos = remember { mutableStateMapOf<String, String>() }
    val resolvedSongThumbs = remember { mutableStateMapOf<String, String>() }

    var currentSlide by remember { mutableIntStateOf(0) }
    var slideVisitNonce by remember { mutableIntStateOf(0) }
    var autoPlay by remember { mutableStateOf(true) }
    var manualPaused by remember { mutableStateOf(false) }
    var holdPaused by remember { mutableStateOf(false) }
    var slideProgress by remember { mutableFloatStateOf(1f) }
    var spaceHeldDown by remember { mutableStateOf(false) }

    val audioController = remember(repository) { RecapAudioController(repository) }
    var audioVolume by remember { mutableFloatStateOf(RecapAudioController.DEFAULT_MASTER_VOLUME) }
    var audioMuted by remember { mutableStateOf(false) }
    var hoveredSlide5Song by remember { mutableStateOf<RecapSongStat?>(null) }

    var exportStatus by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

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

    // Load recorded listening history directly for the active year + any live active song (>= 30s)
    LaunchedEffect(Unit) {
        val years = repository.listeningHistoryStore.listAvailableYears()
        val targetYear = if (years.isNotEmpty() && !years.contains(currentYear)) years.first() else currentYear
        selectedYear = targetYear
        val events = repository.listeningHistoryStore.loadEventsForYear(targetYear)
        val liveEvent = playbackManager?.getInProgressListeningEvent()?.takeIf { ev ->
            Instant.ofEpochMilli(ev.playedAtEpochMs).atZone(ZoneId.systemDefault()).year == targetYear
        }
        val combinedEvents = if (liveEvent != null) events + liveEvent else events
        activeRecap = YearlyRecapAggregator.aggregate(targetYear, combinedEvents)
        exportStatus = null
    }

    // Async portrait & cover hydration without blocking initial presentation
    LaunchedEffect(activeRecap.year, activeRecap.totalPlays) {
        val recap = activeRecap
        coroutineScope {
            recap.topArtists.forEach { artist ->
                val existing = artist.photoUrl
                val key = artist.name.lowercase()
                if (!existing.isNullOrBlank()) {
                    resolvedArtistPhotos.putIfAbsent(key, existing)
                } else if (!resolvedArtistPhotos.containsKey(key)) {
                    async {
                        repository.getArtistPhotoUrl(artist.name)?.let { url ->
                            resolvedArtistPhotos[key] = url
                        }
                    }
                }
            }
            recap.topSongs.forEach { song ->
                if (!song.thumbnailUrl.isNullOrBlank()) {
                    val sKey = "${song.title.lowercase()}|${song.artist.lowercase()}"
                    resolvedSongThumbs.putIfAbsent(sKey, song.thumbnailUrl)
                } else {
                    val sKey = "${song.title.lowercase()}|${song.artist.lowercase()}"
                    if (!resolvedSongThumbs.containsKey(sKey)) {
                        async {
                            repository.getSongThumbnailUrl(song.title, song.artist)?.let { url ->
                                resolvedSongThumbs[sKey] = url
                            }
                        }
                    }
                }
            }
        }
    }

    fun goToSlide(index: Int) {
        val target = index.coerceIn(0, TOTAL_SLIDES - 1)
        currentSlide = target
        slideVisitNonce++
        slideProgress = if (target == 0 || target == TOTAL_SLIDES - 1 || !autoPlay) 1f else 0f
    }

    fun nextSlide() {
        if (currentSlide < TOTAL_SLIDES - 1) {
            goToSlide(currentSlide + 1)
        }
    }

    fun prevSlide() {
        if (currentSlide > 0) {
            goToSlide(currentSlide - 1)
        }
    }

    fun restartRecap() {
        manualPaused = false
        holdPaused = false
        goToSlide(0)
    }

    fun toggleAudioMute() {
        if (audioMuted) {
            audioMuted = false
            if (audioVolume <= 0.01f) {
                audioVolume = 0.5f
            }
        } else {
            audioMuted = true
        }
    }

    val latestOnClose by rememberUpdatedState(onClose)
    val latestCurrentSlide by rememberUpdatedState(currentSlide)

    fun handleClose() {
        audioController.stopAllImmediate()
        latestOnClose()
    }

    val keyHandler: (KeyEvent) -> Boolean = remember {
        { event ->
            val key = event.key
            val handledKey = key == Key.Escape ||
                key == Key.DirectionRight ||
                key == Key.DirectionLeft ||
                key == Key.Spacebar ||
                key == Key.R ||
                key == Key.M
            if (!handledKey) {
                false
            } else if (event.type == KeyEventType.KeyUp) {
                if (key == Key.Spacebar) {
                    spaceHeldDown = false
                }
                true
            } else if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed) {
                true
            } else {
                when (key) {
                    Key.Escape -> handleClose()
                    Key.DirectionRight -> nextSlide()
                    Key.DirectionLeft -> prevSlide()
                    Key.Spacebar -> if (!spaceHeldDown) {
                        spaceHeldDown = true
                        if (latestCurrentSlide == 0) {
                            nextSlide()
                        } else {
                            manualPaused = !manualPaused
                        }
                    }
                    Key.R -> restartRecap()
                    Key.M -> toggleAudioMute()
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
        onDispose {
            onRegisterKeyHandler { false }
        }
    }

    val isPausedEffective = manualPaused || holdPaused
    val latestPaused by rememberUpdatedState(isPausedEffective)
    val latestAutoPlay by rememberUpdatedState(autoPlay)

    LaunchedEffect(activeRecap.topSongs) {
        audioController.prefetchTopSongs(activeRecap.topSongs)
    }
    LaunchedEffect(currentSlide) {
        if (currentSlide != 4) {
            hoveredSlide5Song = null
        }
    }
    LaunchedEffect(currentSlide, activeRecap.topSongs, hoveredSlide5Song) {
        audioController.updatePlaybackTarget(
            slideIndex = currentSlide,
            topSong = activeRecap.topSongs.firstOrNull(),
            hoveredSong = hoveredSlide5Song,
        )
    }
    LaunchedEffect(isPausedEffective) {
        audioController.setDucked(isPausedEffective)
    }
    LaunchedEffect(audioVolume) {
        audioController.setMasterVolume(audioVolume)
    }
    LaunchedEffect(audioMuted) {
        audioController.setMuted(audioMuted)
    }

    // Key strictly on slide identity + visit nonce + autoPlay so returning to ANY slide always resets elapsed time to 0!
    LaunchedEffect(currentSlide, slideVisitNonce, autoPlay, activeRecap.year) {
        val mySlide = currentSlide
        val myVisit = slideVisitNonce
        if (mySlide == 0 || mySlide == TOTAL_SLIDES - 1) {
            slideProgress = 1f
            return@LaunchedEffect
        }
        if (!latestAutoPlay) {
            slideProgress = 1f
            return@LaunchedEffect
        }

        slideProgress = 0f
        var elapsedMs = 0L
        var lastNanos = withFrameNanos { it }

        while (isActive && currentSlide == mySlide && slideVisitNonce == myVisit) {
            withFrameNanos { nanos ->
                if (currentSlide != mySlide || slideVisitNonce != myVisit) return@withFrameNanos
                val dtMs = ((nanos - lastNanos) / 1_000_000L).coerceIn(0L, 100L)
                lastNanos = nanos
                if (!latestAutoPlay) {
                    slideProgress = 1f
                    return@withFrameNanos
                }
                if (!latestPaused) {
                    elapsedMs = (elapsedMs + dtMs).coerceAtMost(SLIDE_DURATION_MS)
                    slideProgress = (elapsedMs.toFloat() / SLIDE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                }
            }
            if (latestAutoPlay && elapsedMs >= SLIDE_DURATION_MS) {
                break
            }
        }

        if (isActive && currentSlide == mySlide && slideVisitNonce == myVisit && latestAutoPlay && elapsedMs >= SLIDE_DURATION_MS) {
            slideProgress = 1f
            nextSlide()
        }
    }

    // Shared vinyl continuous rotation across Slides 4, 5, and 8
    var vinylRotationDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPausedEffective, currentSlide) {
        if (isPausedEffective || (currentSlide != 3 && currentSlide != 4 && currentSlide != 7)) {
            return@LaunchedEffect
        }
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { nanos ->
                val dtSec = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = nanos
                vinylRotationDeg = (vinylRotationDeg + dtSec * 40f) % 360f
            }
        }
    }

    val slideBgTarget = when (currentSlide) {
        0 -> RecapPalette.Void
        1 -> RecapPalette.Cream
        2 -> RecapPalette.Emerald
        3 -> RecapPalette.Terracotta
        4 -> RecapPalette.Charcoal
        5 -> RecapPalette.Teal
        6 -> RecapPalette.Lime
        else -> RecapPalette.Void
    }
    val animatedCardBg by animateColorAsState(
        targetValue = slideBgTarget,
        animationSpec = tween(durationMillis = 480, easing = StoryEasing),
    )
    val isLightSlide = currentSlide == 1 || currentSlide == 6

    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = FontFamily.SansSerif),
    ) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RecapPalette.Scrim)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent(keyHandler)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = ::handleClose,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val stageMaxWidth = maxWidth
        val cardHeight = (maxHeight - 136.dp).coerceIn(440.dp, 746.dp)
        val cardWidth = cardHeight * (9f / 16f)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}, // Consume background clicks on the stage area
                ),
        ) {
            // 1. Minimal Floating Top Controls Bar
            Row(
                modifier = Modifier
                    .width((cardWidth + 116.dp).coerceAtMost(stageMaxWidth - 32.dp))
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecapAudioControlPill(
                    volume = audioVolume,
                    muted = audioMuted,
                    onToggleMute = ::toggleAudioMute,
                    onVolumeChange = { newVol ->
                        audioVolume = newVol.coerceIn(0f, 1f)
                        if (newVol > 0.005f && audioMuted) {
                            audioMuted = false
                        }
                    },
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecapControlChip(
                        label = if (autoPlay) "Auto" else "Manual",
                        highlighted = autoPlay,
                        onClick = { autoPlay = !autoPlay },
                    )
                    RecapControlChip(
                        label = if (manualPaused) "Lanjut" else "Jeda",
                        highlighted = manualPaused,
                        icon = if (manualPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        onClick = { manualPaused = !manualPaused },
                    )
                    RecapControlIconButton(
                        icon = Icons.Default.Replay,
                        contentDescription = "Putar Ulang",
                        onClick = ::restartRecap,
                    )
                    RecapControlIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Tutup Recap",
                        onClick = ::handleClose,
                    )
                }
            }

            // 2. Center Row: Prev Arrow + 9:16 Card + Next Arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OuterNavCircleButton(
                    icon = Icons.Default.ChevronLeft,
                    contentDescription = "Slide Sebelumnya",
                    enabled = currentSlide > 0,
                    onClick = ::prevSlide,
                )

                StoryCardViewport(
                    cardWidth = cardWidth,
                    cardHeight = cardHeight,
                    cardBg = animatedCardBg,
                    isLightSlide = isLightSlide,
                    recap = activeRecap,
                    currentSlide = currentSlide,
                    slideVisitNonce = slideVisitNonce,
                    slideProgress = slideProgress,
                    vinylRotationDeg = vinylRotationDeg,
                    resolvedArtistPhotos = resolvedArtistPhotos,
                    resolvedSongThumbs = resolvedSongThumbs,
                    hoveredSongId = hoveredSlide5Song?.songId,
                    isExporting = isExporting,
                    exportStatus = exportStatus,
                    onHoldChanged = { holding -> holdPaused = holding },
                    onTapLeft = ::prevSlide,
                    onTapRight = ::nextSlide,
                    onJumpSlide = ::goToSlide,
                    onRestart = ::restartRecap,
                    onHoveredSongChanged = { song -> hoveredSlide5Song = song },
                    onExportPoster = { recap ->
                        if (!isExporting) {
                            isExporting = true
                            exportStatus = "Menyiapkan poster PNG..."
                            val topSong = recap.topSongs.firstOrNull()
                            val thumbOverride = topSong?.let { s ->
                                s.thumbnailUrl ?: resolvedSongThumbs["${s.title.lowercase()}|${s.artist.lowercase()}"]
                            }
                            scope.launch {
                                val res = RecapPosterExporter.exportPosterPng(
                                    recap = recap,
                                    resolvedTopSongThumbUrl = thumbOverride,
                                )
                                isExporting = false
                                exportStatus = res.fold(
                                    onSuccess = { file -> "Tersimpan di ${file.parentFile.name}/${file.name}" },
                                    onFailure = { err -> "Gagal menyimpan poster: ${err.message ?: "Error tidak diketahui"}" },
                                )
                            }
                        }
                    },
                )

                OuterNavCircleButton(
                    icon = Icons.Default.ChevronRight,
                    contentDescription = "Slide Berikutnya",
                    enabled = currentSlide < TOTAL_SLIDES - 1,
                    onClick = ::nextSlide,
                )
            }

            // 3. Subtle Bottom Keyboard/Interaction Hint
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "${currentSlide + 1} / $TOTAL_SLIDES · Klik kiri/kanan kartu, tahan untuk jeda, atau tekan ← / → / Spasi / M",
                color = Color(0xFFB4BAC5),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
            )
        }
    }
    }
}

@Composable
private fun StoryCardViewport(
    cardWidth: Dp,
    cardHeight: Dp,
    cardBg: Color,
    isLightSlide: Boolean,
    recap: YearlyRecapData,
    currentSlide: Int,
    slideVisitNonce: Int,
    slideProgress: Float,
    vinylRotationDeg: Float,
    resolvedArtistPhotos: Map<String, String>,
    resolvedSongThumbs: Map<String, String>,
    hoveredSongId: String?,
    isExporting: Boolean,
    exportStatus: String?,
    onHoldChanged: (Boolean) -> Unit,
    onTapLeft: () -> Unit,
    onTapRight: () -> Unit,
    onJumpSlide: (Int) -> Unit,
    onRestart: () -> Unit,
    onHoveredSongChanged: (RecapSongStat?) -> Unit,
    onExportPoster: (YearlyRecapData) -> Unit,
) {
    val density = LocalDensity.current
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var slotVinylS4Rect by remember { mutableStateOf<Rect?>(null) }
    var slotVinylS5Rect by remember { mutableStateOf<Rect?>(null) }
    var slotArtistS6Rect by remember { mutableStateOf<Rect?>(null) }
    var slotArtistS7Rect by remember { mutableStateOf<Rect?>(null) }

    val vinylLeft = remember { Animatable(0f) }
    val vinylTop = remember { Animatable(0f) }
    val vinylSize = remember { Animatable(0f) }
    val vinylAlpha = remember { Animatable(0f) }
    var lastVinylSlide by remember { mutableIntStateOf(-1) }

    val artistLeft = remember { Animatable(0f) }
    val artistTop = remember { Animatable(0f) }
    val artistSize = remember { Animatable(0f) }
    val artistCornerPx = remember { Animatable(with(density) { 20.dp.toPx() }) }
    val artistAlpha = remember { Animatable(0f) }
    var lastArtistSlide by remember { mutableIntStateOf(-1) }

    val coroutineScope = rememberCoroutineScope()

    // Coordinate shared spinning vinyl morph across Slide 4 (idx 3) <-> Slide 5 (idx 4)
    val showSharedVinyl = currentSlide == 3 || (currentSlide == 4 && recap.topSongs.isNotEmpty())
    val targetVinylRect = when (currentSlide) {
        3 -> slotVinylS4Rect
        4 -> slotVinylS5Rect
        else -> null
    }
    LaunchedEffect(currentSlide, targetVinylRect, showSharedVinyl) {
        if (!showSharedVinyl) {
            lastVinylSlide = currentSlide
            vinylAlpha.animateTo(0f, tween(160))
            return@LaunchedEffect
        }
        val rect = targetVinylRect ?: return@LaunchedEffect
        val isMorphTransition = lastVinylSlide in 3..4 && lastVinylSlide != currentSlide && vinylAlpha.value > 0.1f
        lastVinylSlide = currentSlide
        if (isMorphTransition) {
            val spec = tween<Float>(durationMillis = 620, easing = StoryEasing)
            launch { vinylLeft.animateTo(rect.left, spec) }
            launch { vinylTop.animateTo(rect.top, spec) }
            launch { vinylSize.animateTo(rect.width, spec) }
            launch { vinylAlpha.animateTo(1f, tween(200)) }
        } else {
            vinylLeft.snapTo(rect.left)
            vinylTop.snapTo(rect.top)
            vinylSize.snapTo(rect.width)
            vinylAlpha.animateTo(1f, tween(240))
        }
    }

    // Coordinate shared Artist #1 portrait shrink & corner circle morph across Slide 6 (idx 5) <-> Slide 7 (idx 6)
    val showSharedArtist = currentSlide == 5 || (currentSlide == 6 && recap.topArtists.isNotEmpty())
    val targetArtistRect = when (currentSlide) {
        5 -> slotArtistS6Rect
        6 -> slotArtistS7Rect
        else -> null
    }
    val roundedSquarePx = with(density) { 20.dp.toPx() }
    LaunchedEffect(currentSlide, targetArtistRect, showSharedArtist) {
        if (!showSharedArtist) {
            lastArtistSlide = currentSlide
            artistAlpha.animateTo(0f, tween(160))
            return@LaunchedEffect
        }
        val rect = targetArtistRect ?: return@LaunchedEffect
        val targetCorner = if (currentSlide == 6) rect.width / 2f else roundedSquarePx
        val isMorphTransition = lastArtistSlide in 5..6 && lastArtistSlide != currentSlide && artistAlpha.value > 0.1f
        lastArtistSlide = currentSlide
        if (isMorphTransition) {
            val spec = tween<Float>(durationMillis = 620, easing = StoryEasing)
            launch { artistLeft.animateTo(rect.left, spec) }
            launch { artistTop.animateTo(rect.top, spec) }
            launch { artistSize.animateTo(rect.width, spec) }
            launch { artistCornerPx.animateTo(targetCorner, spec) }
            launch { artistAlpha.animateTo(1f, tween(200)) }
        } else {
            artistLeft.snapTo(rect.left)
            artistTop.snapTo(rect.top)
            artistSize.snapTo(rect.width)
            artistCornerPx.snapTo(targetCorner)
            artistAlpha.animateTo(1f, tween(240))
        }
    }

    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .border(BorderStroke(1.dp, Color(0x26FFFFFF)), RoundedCornerShape(24.dp))
            .onGloballyPositioned { cardCoords = it }
            .pointerInput(currentSlide) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    var triggeredHold = false
                    val holdJob = coroutineScope.launch {
                        delay(200L)
                        triggeredHold = true
                        onHoldChanged(true)
                    }
                    val up = waitForUpOrCancellation()
                    holdJob.cancel()
                    if (triggeredHold) {
                        onHoldChanged(false)
                    } else if (up != null && !down.isConsumed && !up.isConsumed) {
                        val elapsed = System.currentTimeMillis() - downTime
                        if (elapsed < 220L) {
                            val ratioX = down.position.x / size.width.toFloat().coerceAtLeast(1f)
                            if (ratioX < 0.30f) {
                                onTapLeft()
                            } else {
                                onTapRight()
                            }
                        }
                    }
                }
            },
    ) {
        // Slides content
        AnimatedContent(
                targetState = currentSlide,
                transitionSpec = {
                    fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(180, easing = FastOutSlowInEasing))
                },
                modifier = Modifier.fillMaxSize(),
            ) { slideIndex ->
                when (slideIndex) {
                    0 -> Slide1Intro(
                        recap = recap,
                        resetKey = slideVisitNonce,
                        onStart = onTapRight,
                    )
                    1 -> Slide2TotalMinutes(
                        recap = recap,
                        resetKey = slideVisitNonce,
                    )
                    2 -> Slide3MonthlyBars(
                        recap = recap,
                        resetKey = slideVisitNonce,
                    )
                    3 -> Slide4VinylSong(
                        recap = recap,
                        resetKey = slideVisitNonce,
                        vinylSize = (cardWidth * 0.54f).coerceIn(160.dp, 232.dp),
                        onSlotPositioned = { coords ->
                            cardCoords?.let { parent ->
                                slotVinylS4Rect = parent.localBoundingBoxOf(coords, clipBounds = false)
                            }
                        },
                    )
                    4 -> Slide5TopSongs(
                        recap = recap,
                        resetKey = slideVisitNonce,
                        vinylRotationDeg = vinylRotationDeg,
                        resolvedSongThumbs = resolvedSongThumbs,
                        hoveredSongId = hoveredSongId,
                        onHoveredSongChanged = onHoveredSongChanged,
                        onSlot1Positioned = { coords ->
                            cardCoords?.let { parent ->
                                slotVinylS5Rect = parent.localBoundingBoxOf(coords, clipBounds = false)
                            }
                        },
                    )
                    5 -> Slide6ArtistSpotlight(
                        recap = recap,
                        resetKey = slideVisitNonce,
                        portraitSize = (cardWidth * 0.66f).coerceIn(176.dp, 272.dp),
                        onSlotPositioned = { coords ->
                            cardCoords?.let { parent ->
                                slotArtistS6Rect = parent.localBoundingBoxOf(coords, clipBounds = false)
                            }
                        },
                    )
                    6 -> Slide7TopArtists(
                        recap = recap,
                        resetKey = slideVisitNonce,
                        resolvedArtistPhotos = resolvedArtistPhotos,
                        onSlot1Positioned = { coords ->
                            cardCoords?.let { parent ->
                                slotArtistS7Rect = parent.localBoundingBoxOf(coords, clipBounds = false)
                            }
                        },
                    )
                    else -> Slide8SummaryPoster(
                        recap = recap,
                        vinylRotationDeg = vinylRotationDeg,
                        resolvedSongThumbs = resolvedSongThumbs,
                        isExporting = isExporting,
                        exportStatus = exportStatus,
                        onExport = { onExportPoster(recap) },
                        onRestart = onRestart,
                    )
                }
            }

            // Shared persistent spinning vinyl layer across Slide 4 <-> Slide 5
            if (vinylAlpha.value > 0.01f && vinylSize.value > 1f) {
                val topSong = recap.topSongs.firstOrNull()
                val topCoverUrl = topSong?.let { s ->
                    s.thumbnailUrl ?: resolvedSongThumbs["${s.title.lowercase()}|${s.artist.lowercase()}"]
                }
                val currentWidthDp = with(density) { vinylSize.value.toDp() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = vinylLeft.value.roundToInt(),
                                y = vinylTop.value.roundToInt(),
                            )
                        }
                        .size(currentWidthDp)
                        .graphicsLayer { alpha = vinylAlpha.value },
                    contentAlignment = Alignment.Center,
                ) {
                    VinylRecordDisc(
                        coverUrl = topCoverUrl,
                        fallbackLetter = topSong?.title?.firstOrNull()?.uppercaseChar()?.toString() ?: "E",
                        rotationDeg = vinylRotationDeg,
                        showTonearm = currentSlide == 3,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Shared persistent Artist #1 portrait across Slide 6 <-> Slide 7
            if (artistAlpha.value > 0.01f && artistSize.value > 1f) {
                val topArtist = recap.topArtists.firstOrNull()
                val photoUrl = topArtist?.let { a ->
                    resolvedArtistPhotos[a.name.lowercase()] ?: a.photoUrl
                }
                val sizeDp = with(density) { artistSize.value.toDp() }
                val cornerDp = with(density) { artistCornerPx.value.toDp() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = artistLeft.value.roundToInt(),
                                y = artistTop.value.roundToInt(),
                            )
                        }
                        .size(sizeDp)
                        .clip(RoundedCornerShape(cornerDp))
                        .background(Color(0xFF071E24))
                        .graphicsLayer { alpha = artistAlpha.value },
                    contentAlignment = Alignment.Center,
                ) {
                    PortraitImageWithFallback(
                        imageUrl = photoUrl,
                        fallbackName = topArtist?.name ?: "E",
                        placeholderBg = Color(0xFF071E24),
                        placeholderTextColor = RecapPalette.Lime,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Top 8 slim floating story progress segments
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val trackColor = if (isLightSlide) Color(0x2E08090A) else Color(0x3DFFFFFF)
                val fillColor = if (isLightSlide) Color(0xFF08090A) else Color.White
                for (i in 0 until TOTAL_SLIDES) {
                    val fillFraction = when {
                        i < currentSlide -> 1f
                        i == currentSlide -> slideProgress.coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onJumpSlide(i) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(trackColor),
                        ) {
                            if (fillFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fillFraction)
                                        .clip(CircleShape)
                                        .background(fillColor),
                                )
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun Slide1Intro(
    recap: YearlyRecapData,
    resetKey: Int,
    onStart: () -> Unit,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, resetKey) {
        rise.snapTo(0f)
        rise.animateTo(1f, tween(520, easing = RiseEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 46.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.graphicsLayer { alpha = rise.value },
        ) {
            EchoEqualizerMark(color = RecapPalette.Lime)
            Text(
                text = "Echo Recap",
                color = DesktopColors.Mist,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.graphicsLayer {
                alpha = rise.value
                translationY = (1f - rise.value) * 28f
            },
        ) {
            Text(
                text = "${recap.year}",
                color = RecapPalette.Lime,
                fontSize = 80.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 76.sp,
                letterSpacing = (-3.2).sp,
            )
            Text(
                text = "Cerita musikmu bersama Echo.",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 35.sp,
                letterSpacing = (-0.7).sp,
            )
            Text(
                text = "${recap.year} berjalan begitu cepat, tapi musik selalu setia menemani setiap langkahmu. Yuk lihat perjalanan yang kamu putar sepanjang tahun.",
                color = Color(0xFFC7CDD8),
                fontSize = 14.5.sp,
                lineHeight = 22.sp,
            )
        }

        Box(
            modifier = Modifier.graphicsLayer {
                alpha = rise.value
                translationY = (1f - rise.value) * 18f
            },
        ) {
            RecapPrimaryButton(
                label = "Mulai Recap",
                trailingArrow = true,
                onClick = onStart,
            )
        }
    }
}

@Composable
private fun Slide2TotalMinutes(
    recap: YearlyRecapData,
    resetKey: Int,
) {
    val countProgress = remember { Animatable(0f) }
    val riseProgress = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, recap.totalMinutes, resetKey) {
        countProgress.snapTo(0f)
        riseProgress.snapTo(0f)
        launch { riseProgress.animateTo(1f, tween(540, easing = RiseEasing)) }
        delay(140L)
        launch { countProgress.animateTo(1f, tween(1200, easing = LinearEasing)) }
    }

    val t = countProgress.value.coerceIn(0f, 1f)
    val easedVal = 1f - (1f - t).pow(2.4f)
    val animatedMinutes = (recap.totalMinutes * easedVal).roundToInt()

    // Balanced Top-Flow layout: raised higher with comfortable bottom breathing room
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 46.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Text(
            text = "Waktu yang Kamu Bagi",
            color = RecapPalette.CreamLabel,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(modifier = Modifier.height(34.dp))

        Column(
            modifier = Modifier.graphicsLayer {
                alpha = riseProgress.value
                translationY = (1f - riseProgress.value) * 24f
            },
        ) {
            Text(
                text = YearlyRecapAggregator.formatIndonesianNumber(animatedMinutes),
                color = RecapPalette.CreamInk,
                fontSize = 72.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 70.sp,
                letterSpacing = (-2.8).sp,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "menit penuh cerita.",
                color = RecapPalette.CreamInk,
                fontSize = 25.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 29.sp,
                letterSpacing = (-0.5).sp,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Makasih sudah terus pulang ke Echo tahun ini. Itu setara ${recap.totalHours} jam musik yang mengalir menjaga harimu tetap hangat.",
                color = RecapPalette.CreamBody,
                fontSize = 14.5.sp,
                lineHeight = 22.sp,
            )
        }

        Spacer(modifier = Modifier.height(42.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = riseProgress.value
                    translationY = (1f - riseProgress.value) * 20f
                },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MetricCell(
                    label = "Hari terpanjangmu",
                    value = recap.longestDayLabel,
                    alignEnd = false,
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "Streak terlama",
                    value = "${recap.longestStreakDays} hari",
                    alignEnd = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MetricCell(
                    label = "Lagu yang kamu putar",
                    value = "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays)} kali",
                    alignEnd = false,
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "Kamu selalu aktif",
                    value = "${recap.activeDays} hari",
                    alignEnd = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        modifier = modifier,
    ) {
        Text(
            text = label,
            color = RecapPalette.CreamLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = RecapPalette.CreamInk,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Slide3MonthlyBars(
    recap: YearlyRecapData,
    resetKey: Int,
) {
    val chartProgress = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, recap.totalListenedMs, resetKey) {
        chartProgress.snapTo(0f)
        // Wait for the slide crossfade to settle before raising the 12 monthly bars from baseline 0
        delay(240L)
        chartProgress.animateTo(1f, tween(durationMillis = 1550, easing = LinearEasing))
    }

    val maxMs = remember(recap.monthlyStats) {
        recap.monthlyStats.maxOfOrNull { it.listenedMs }?.coerceAtLeast(1L) ?: 1L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 46.dp, bottom = 38.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Ritme Dengarmu",
                color = RecapPalette.Lime,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = recap.persona.headline,
                color = RecapPalette.Cream,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp,
                letterSpacing = (-0.7).sp,
            )
            Text(
                text = recap.persona.description,
                color = RecapPalette.EmeraldMint,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Single clear clue directly above the bars (no extra "Puncak" chip)
            Text(
                text = "Total jam dengar per bulan",
                color = RecapPalette.EmeraldMint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
            ) {
                val maxStemHeight = (maxHeight - 40.dp).coerceAtLeast(100.dp)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    recap.monthlyStats.forEachIndexed { idx, stat ->
                        MonthBarColumn(
                            stat = stat,
                            maxMs = maxMs,
                            maxStemHeight = maxStemHeight,
                            globalProgress = chartProgress.value,
                            index = idx,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthBarColumn(
    stat: MonthListeningStat,
    maxMs: Long,
    maxStemHeight: Dp,
    globalProgress: Float,
    index: Int,
    modifier: Modifier = Modifier,
) {
    val startOffset = (index * 0.042f).coerceAtMost(0.48f)
    val localRaw = ((globalProgress - startOffset) / 0.50f).coerceIn(0f, 1f)
    val barScale = if (localRaw >= 1f) 1f else 1f - (1f - localRaw).pow(2.4f)

    val ratio = if (stat.listenedMs <= 0L) 0f else (stat.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0.05f, 1f)
    val animatedHeight = if (stat.listenedMs <= 0L) 0.dp else (maxStemHeight * ratio * barScale).coerceAtLeast(3.dp)

    val barColor = when {
        stat.isPeak -> RecapPalette.Lime
        stat.isSecondaryHigh -> RecapPalette.Cream
        else -> RecapPalette.EmeraldBarNormal
    }

    val valueAlpha = ((localRaw - 0.30f) / 0.65f).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stat.displayValue,
            color = if (stat.isPeak) RecapPalette.Lime else RecapPalette.EmeraldMint,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = if (stat.isPeak) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .alpha(valueAlpha)
                .padding(bottom = 4.dp),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedHeight)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                .background(barColor),
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = stat.shortLabel,
            color = if (stat.isPeak) RecapPalette.Lime else RecapPalette.EmeraldMint.copy(alpha = 0.85f),
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = if (stat.isPeak) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Slide4VinylSong(
    recap: YearlyRecapData,
    resetKey: Int,
    vinylSize: Dp,
    onSlotPositioned: (LayoutCoordinates) -> Unit,
) {
    val song = recap.topSongs.firstOrNull()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, resetKey) {
        rise.snapTo(0f)
        delay(120L)
        rise.animateTo(1f, tween(520, easing = RiseEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 46.dp, bottom = 44.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Lagu #1 Tahun Ini",
            color = RecapPalette.TerracottaMuted,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )

        // Invisible slot positioned identically where the shared spinning vinyl docks
        Box(
            modifier = Modifier
                .size(vinylSize)
                .onGloballyPositioned(onSlotPositioned),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.graphicsLayer {
                alpha = rise.value
                translationY = (1f - rise.value) * 22f
            },
        ) {
            Text(
                text = song?.title ?: "Belum Ada Lagu",
                color = RecapPalette.TerracottaCream,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 38.sp,
                letterSpacing = (-1.0).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (song != null) "${song.artist} · ${song.playCount} kali diputar" else "Putar lagu favoritmu di Echo",
                color = RecapPalette.Lime,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Ada satu lagu yang tak pernah gagal memeluk harimu. Terima kasih sudah menjadikannya bagian dari ${recap.year}-mu.",
                color = RecapPalette.TerracottaMuted,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Slide5TopSongs(
    recap: YearlyRecapData,
    resetKey: Int,
    vinylRotationDeg: Float,
    resolvedSongThumbs: Map<String, String>,
    hoveredSongId: String?,
    onHoveredSongChanged: (RecapSongStat?) -> Unit,
    onSlot1Positioned: (LayoutCoordinates) -> Unit,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, resetKey) {
        rise.snapTo(0f)
        delay(160L)
        rise.animateTo(1f, tween(780, easing = RiseEasing))
    }

    val topSong = recap.topSongs.firstOrNull()
    val otherSongs = recap.topSongs.drop(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 46.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Lagu Teratas ${recap.year}",
                color = RecapPalette.Lime,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Lima lagu yang paling tahu isi hatimu.",
                color = RecapPalette.Cream,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 30.sp,
                letterSpacing = (-0.5).sp,
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        if (topSong != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
            ) {
                // Dock slot for shrunk shared spinning vinyl
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .onGloballyPositioned(onSlot1Positioned),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = rise.value },
                ) {
                    Text(
                        text = "#1",
                        color = RecapPalette.Lime,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = topSong.title,
                        color = Color.White,
                        fontSize = 19.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${topSong.artist} · ${topSong.playCount}x diputar",
                        color = RecapPalette.CharcoalSub,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                text = "Putar lagu favoritmu minimal 30 detik untuk mulai mencatat Top 5 lagumu tahun ini.",
                color = RecapPalette.CharcoalSub,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Songs #2 - #5: Clean typography at rest; smooth hover transitions into #1 vinyl + text layout
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            otherSongs.forEachIndexed { idx, song ->
                val delayStart = (idx + 1) * 0.14f
                val localT = ((rise.value - delayStart) / 0.55f).coerceIn(0f, 1f)
                val coverUrl = song.thumbnailUrl ?: resolvedSongThumbs["${song.title.lowercase()}|${song.artist.lowercase()}"]
                HoverableTopSongRow(
                    song = song,
                    coverUrl = coverUrl,
                    vinylRotationDeg = vinylRotationDeg,
                    onHoverChanged = { hovered ->
                        if (hovered) {
                            onHoveredSongChanged(song)
                        } else if (hoveredSongId == song.songId) {
                            onHoveredSongChanged(null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = localT
                            translationY = (1f - localT) * 18f
                        },
                )
            }
        }
    }
}

@Composable
private fun HoverableTopSongRow(
    song: RecapSongStat,
    coverUrl: String?,
    vinylRotationDeg: Float,
    onHoverChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered) {
        onHoverChanged(isHovered)
    }
    DisposableEffect(song.songId) {
        onDispose {
            onHoverChanged(false)
        }
    }
    val hoverT by animateFloatAsState(
        targetValue = if (isHovered) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = StoryEasing),
    )

    val vinylAlpha = ((hoverT - 0.10f) / 0.90f).coerceIn(0f, 1f)
    val rankColor = lerp(DesktopColors.Fog, RecapPalette.Lime, hoverT)
    val titleColor = lerp(RecapPalette.Cream, Color.White, hoverT)
    val subtitleColor = lerp(RecapPalette.CharcoalRowSub, RecapPalette.CharcoalSub, hoverT)

    Box(
        modifier = modifier
            .height(58.dp)
            .hoverable(interactionSource),
    ) {
        // Spinning vinyl record fades in on the left when hovered (matching #1's 48.dp slot)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp)
                .graphicsLayer {
                    alpha = vinylAlpha
                    val scale = 0.86f + 0.14f * vinylAlpha
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            VinylRecordDisc(
                coverUrl = coverUrl,
                fallbackLetter = song.title.firstOrNull()?.uppercaseChar()?.toString() ?: "E",
                rotationDeg = vinylRotationDeg,
                showTonearm = false,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Rank badge smoothly moves from inline left (0, 10) -> directly above title (62, 0) like #1
        Text(
            text = "#${song.rank}",
            color = rankColor,
            fontSize = lerp(13f, 11.5f, hoverT).sp,
            lineHeight = 14.sp,
            fontWeight = if (hoverT > 0.5f) FontWeight.Bold else FontWeight.SemiBold,
            modifier = Modifier.offset(
                x = lerp(0f, 62f, hoverT).dp,
                y = lerp(10f, 0f, hoverT).dp,
            ),
        )

        // Title + Artist smoothly glides from (28, 6) -> (62, 14) matching #1 exact alignment
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = lerp(28f, 62f, hoverT).dp,
                    top = lerp(6f, 14f, hoverT).dp,
                    end = lerp(42f, 0f, hoverT).dp,
                ),
        ) {
            Text(
                text = song.title,
                color = titleColor,
                fontSize = lerp(17.5f, 19f, hoverT).sp,
                lineHeight = 23.sp,
                fontWeight = if (hoverT > 0.5f) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.artist,
                    color = subtitleColor,
                    fontSize = lerp(12.5f, 13f, hoverT).sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (hoverT > 0.01f) {
                    Text(
                        text = " · ${song.playCount}x diputar",
                        color = subtitleColor,
                        fontSize = lerp(12.5f, 13f, hoverT).sp,
                        lineHeight = 17.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer { alpha = hoverT },
                    )
                }
            }
        }

        // Right-aligned compact play count fades out smoothly as inline subtitle appears
        Text(
            text = "${song.playCount}x",
            color = DesktopColors.Mist,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 10.dp)
                .graphicsLayer { alpha = 1f - hoverT },
        )
    }
}

@Composable
private fun Slide6ArtistSpotlight(
    recap: YearlyRecapData,
    resetKey: Int,
    portraitSize: Dp,
    onSlotPositioned: (LayoutCoordinates) -> Unit,
) {
    val topArtist = recap.topArtists.firstOrNull()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, resetKey) {
        rise.snapTo(0f)
        delay(120L)
        rise.animateTo(1f, tween(520, easing = RiseEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 28.dp, top = 46.dp, bottom = 44.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Artis #1 Tahun Ini",
            color = RecapPalette.Lime,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )

        // Dock slot for persistent shared Artist #1 portrait
        Box(
            modifier = Modifier
                .size(portraitSize)
                .onGloballyPositioned(onSlotPositioned),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.graphicsLayer {
                alpha = rise.value
                translationY = (1f - rise.value) * 22f
            },
        ) {
            Text(
                text = topArtist?.name ?: "Belum Ada Artis",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 40.sp,
                letterSpacing = (-1.1).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (topArtist != null) {
                Text(
                    text = "${topArtist.playCount} putar · ${YearlyRecapAggregator.formatHoursMinutes(topArtist.totalListenedMs)} · ${topArtist.uniqueTrackCount} lagu",
                    color = RecapPalette.Lime,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Dari ratusan suara yang lewat sepanjang ${recap.year}, ${topArtist?.name ?: "musik favoritmu"} yang paling sering kamu cari saat butuh teman bercerita.",
                color = RecapPalette.TealMuted,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Slide7TopArtists(
    recap: YearlyRecapData,
    resetKey: Int,
    resolvedArtistPhotos: Map<String, String>,
    onSlot1Positioned: (LayoutCoordinates) -> Unit,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(recap.year, recap.isSampleData, resetKey) {
        rise.snapTo(0f)
        delay(160L)
        rise.animateTo(1f, tween(780, easing = RiseEasing))
    }

    val topArtist = recap.topArtists.firstOrNull()
    val otherArtists = recap.topArtists.drop(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 26.dp, end = 26.dp, top = 46.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Artis Teratas ${recap.year}",
                color = RecapPalette.LimeInkSecondary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Lima musisi yang menjaga harimu utuh.",
                color = RecapPalette.CreamInk,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 29.sp,
                letterSpacing = (-0.6).sp,
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (topArtist != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                // Dock slot for shrunk & circle-morphed Artist #1 portrait
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .onGloballyPositioned(onSlot1Positioned),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = rise.value },
                ) {
                    Text(
                        text = "#1",
                        color = RecapPalette.LimeInkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = topArtist.name,
                        color = RecapPalette.CreamInk,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${topArtist.playCount} putar · ${YearlyRecapAggregator.formatHoursMinutes(topArtist.totalListenedMs, shortMinuteSuffix = true)}",
                        color = RecapPalette.LimeInkSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                text = "Putar lagu favoritmu di Echo untuk melihat 5 musisi teratasmu tahun ini.",
                color = RecapPalette.LimeInkSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2x2 Artist Photo Grid (#2 - #5 ALL with real portrait photos / crisp fallback)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val rows = otherArtists.chunked(2)
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEachIndexed { colIdx, artist ->
                        val animOffset = (rowIdx * 2 + colIdx) * 0.12f
                        val localT = ((rise.value - animOffset) / 0.6f).coerceIn(0f, 1f)
                        val photo = resolvedArtistPhotos[artist.name.lowercase()] ?: artist.photoUrl
                        ArtistPortraitTile(
                            artist = artist,
                            photoUrl = photo,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    alpha = localT
                                    translationY = (1f - localT) * 18f
                                },
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistPortraitTile(
    artist: RecapArtistStat,
    photoUrl: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(RecapPalette.LimeTile)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            PortraitImageWithFallback(
                imageUrl = photoUrl,
                fallbackName = artist.name,
                placeholderBg = RecapPalette.CreamInk,
                placeholderTextColor = RecapPalette.Lime,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape),
            )
            Text(
                text = "#${artist.rank}",
                color = RecapPalette.LimeInkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Column {
            Text(
                text = artist.name,
                color = RecapPalette.CreamInk,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${artist.playCount} putar · ${YearlyRecapAggregator.formatHoursMinutes(artist.totalListenedMs, shortMinuteSuffix = true)}",
                color = RecapPalette.LimeInkSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Slide8SummaryPoster(
    recap: YearlyRecapData,
    vinylRotationDeg: Float,
    resolvedSongThumbs: Map<String, String>,
    isExporting: Boolean,
    exportStatus: String?,
    onExport: () -> Unit,
    onRestart: () -> Unit,
) {
    val topSong = recap.topSongs.firstOrNull()
    val topCoverUrl = topSong?.let { s ->
        s.thumbnailUrl ?: resolvedSongThumbs["${s.title.lowercase()}|${s.artist.lowercase()}"]
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 42.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Editorial summary poster frame
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(RecapPalette.Carbon)
                .border(BorderStroke(1.dp, Color(0xFF23252A)), RoundedCornerShape(18.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EchoEqualizerMark(color = RecapPalette.Lime, barWidth = 3.dp, totalHeight = 14.dp)
                    Text(
                        text = "Echo Recap ${recap.year}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (recap.isSampleData) {
                    Text(
                        text = "CONTOH",
                        color = RecapPalette.Lime,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VinylRecordDisc(
                    coverUrl = topCoverUrl,
                    fallbackLetter = topSong?.title?.firstOrNull()?.uppercaseChar()?.toString() ?: "E",
                    rotationDeg = vinylRotationDeg,
                    showTonearm = false,
                    modifier = Modifier.size(56.dp),
                )
                Column {
                    Text(
                        text = "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalMinutes)} mnt",
                        color = RecapPalette.Lime,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                    Text(
                        text = "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays)} putar · ${recap.activeDays} hari aktif",
                        color = DesktopColors.Fog,
                        fontSize = 11.5.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Lagu Teratas",
                        color = RecapPalette.Lime,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (recap.topSongs.isEmpty()) {
                        Text(
                            text = "—",
                            color = DesktopColors.Fog,
                            fontSize = 11.5.sp,
                        )
                    } else {
                        recap.topSongs.forEachIndexed { idx, song ->
                            Text(
                                text = "${idx + 1}. ${song.title}",
                                color = if (idx == 0) Color.White else DesktopColors.Mist,
                                fontSize = 11.5.sp,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Artis Teratas",
                        color = RecapPalette.Lime,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (recap.topArtists.isEmpty()) {
                        Text(
                            text = "—",
                            color = DesktopColors.Fog,
                            fontSize = 11.5.sp,
                        )
                    } else {
                        recap.topArtists.forEachIndexed { idx, artist ->
                            Text(
                                text = "${idx + 1}. ${artist.name}",
                                color = if (idx == 0) Color.White else DesktopColors.Mist,
                                fontSize = 11.5.sp,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Text(
                text = "Terima kasih sudah tumbuh dan melewati ${recap.year} bersama Echo. Sampai jumpa di nada-nada baru tahun depan.",
                color = Color(0xFF9AA0AA),
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RecapPrimaryButton(
                label = if (isExporting) "Menyimpan..." else "Simpan",
                enabled = !isExporting,
                onClick = onExport,
            )
            RecapGhostButton(
                label = "Putar Ulang dari Awal",
                onClick = onRestart,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!exportStatus.isNullOrBlank()) {
                    Text(
                        text = exportStatus,
                        color = DesktopColors.Fog,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun VinylRecordDisc(
    coverUrl: String?,
    fallbackLetter: String,
    rotationDeg: Float,
    showTonearm: Boolean,
    modifier: Modifier = Modifier,
) {
    val tonearmDrop = remember { Animatable(0f) }
    LaunchedEffect(showTonearm) {
        if (showTonearm) {
            tonearmDrop.snapTo(0f)
            tonearmDrop.animateTo(1f, tween(520, easing = RiseEasing))
        } else {
            tonearmDrop.snapTo(0f)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Spinning vinyl grooves + centered album cover art
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotationDeg },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                drawCircle(color = Color(0xFF0A0A0B), radius = radius)
                drawCircle(
                    color = Color(0xFF2D2D32),
                    radius = radius - 1.5f,
                    style = Stroke(width = 2f),
                )
                for (factor in listOf(0.88f, 0.78f, 0.68f, 0.58f)) {
                    drawCircle(
                        color = Color(0xFF1D1D22),
                        radius = radius * factor,
                        style = Stroke(width = 1.2f),
                    )
                }
                // Subtle vinyl sheen arc
                drawArc(
                    color = Color(0x26FFFFFF),
                    startAngle = -55f,
                    sweepAngle = 70f,
                    useCenter = false,
                    style = Stroke(width = 1.8f, cap = StrokeCap.Round),
                )
            }

            // Centered Album Art Label inside the spinning vinyl
            Box(
                modifier = Modifier
                    .fillMaxSize(0.47f)
                    .clip(CircleShape)
                    .border(BorderStroke(2.5.dp, RecapPalette.Void), CircleShape)
                    .background(Color(0xFF1A1B1F)),
                contentAlignment = Alignment.Center,
            ) {
                PortraitImageWithFallback(
                    imageUrl = coverUrl,
                    fallbackName = fallbackLetter,
                    placeholderBg = RecapPalette.Lime,
                    placeholderTextColor = RecapPalette.Void,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Center spindle hole
            Box(
                modifier = Modifier
                    .fillMaxSize(0.07f)
                    .clip(CircleShape)
                    .background(RecapPalette.Void)
                    .border(BorderStroke(1.5.dp, Color(0xB3FAF7F0)), CircleShape),
            )
        }

        // Minimalist Tonearm swinging into place on Slide 4
        if (showTonearm && tonearmDrop.value > 0.01f) {
            val armAngle = -24f + 24f * tonearmDrop.value
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = tonearmDrop.value },
            ) {
                val pivot = Offset(size.width * 0.94f, size.height * 0.08f)
                rotate(degrees = armAngle, pivot = pivot) {
                    drawCircle(color = Color(0xFF23252A), radius = size.minDimension * 0.055f, center = pivot)
                    drawCircle(color = RecapPalette.Lime, radius = size.minDimension * 0.022f, center = pivot)
                    val elbow = Offset(size.width * 0.89f, size.height * 0.34f)
                    val tip = Offset(size.width * 0.72f, size.height * 0.50f)
                    drawLine(
                        color = Color(0xFFE5E5E6),
                        start = pivot,
                        end = elbow,
                        strokeWidth = size.minDimension * 0.018f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color(0xFFE5E5E6),
                        start = elbow,
                        end = tip,
                        strokeWidth = size.minDimension * 0.018f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = RecapPalette.Lime, radius = size.minDimension * 0.024f, center = tip)
                }
            }
        }
    }
}

@Composable
private fun PortraitImageWithFallback(
    imageUrl: String?,
    fallbackName: String,
    placeholderBg: Color,
    placeholderTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val initial = fallbackName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "E"
    Box(
        modifier = modifier.background(placeholderBg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = placeholderTextColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = fallbackName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun EchoEqualizerMark(
    color: Color,
    barWidth: Dp = 4.dp,
    totalHeight: Dp = 18.dp,
) {
    Canvas(modifier = Modifier.width(barWidth * 5).height(totalHeight)) {
        val bw = barWidth.toPx()
        val gap = bw * 0.75f
        val r = CornerRadius(bw / 2f, bw / 2f)
        drawRoundRect(color, Offset(0f, size.height * 0.32f), Size(bw, size.height * 0.68f), r)
        drawRoundRect(color, Offset(bw + gap, 0f), Size(bw, size.height), r)
        drawRoundRect(color, Offset((bw + gap) * 2f, size.height * 0.18f), Size(bw, size.height * 0.82f), r)
    }
}

@Composable
private fun RecapPrimaryButton(
    label: String,
    trailingArrow: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = RecapPalette.Lime,
            contentColor = RecapPalette.Void,
            disabledContainerColor = RecapPalette.Lime.copy(alpha = 0.5f),
            disabledContentColor = RecapPalette.Void,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = if (isPressed) 0.985f else 1f
                scaleX = scale
                scaleY = scale
            }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Text(
            text = label,
            color = if (enabled) RecapPalette.Void else RecapPalette.Void.copy(alpha = 0.6f),
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
        )
        if (trailingArrow) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = if (enabled) RecapPalette.Void else RecapPalette.Void.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RecapGhostButton(
    label: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    OutlinedButton(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0x2EFFFFFF)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color(0xFF141518),
            contentColor = DesktopColors.Mist,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = if (isPressed) 0.985f else 1f
                scaleX = scale
                scaleY = scale
            }
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Text(
            text = label,
            color = DesktopColors.Paper,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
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
        shape = CircleShape,
        color = Color(0x8C18191D),
        border = BorderStroke(1.dp, Color(0x29FFFFFF)),
        modifier = Modifier.height(32.dp),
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
                    tint = if (effectiveMuted) DesktopColors.Fog else RecapPalette.Lime,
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

        // Inactive track
        drawLine(
            color = Color(0x33FFFFFF),
            start = Offset(radiusPx, cy),
            end = Offset(size.width - radiusPx, cy),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
        )

        // Active fill
        if (fillX > radiusPx) {
            drawLine(
                color = if (muted) Color(0xFF6A6D75) else RecapPalette.Lime,
                start = Offset(radiusPx, cy),
                end = Offset(fillX, cy),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round,
            )
        }

        // Thumb
        drawCircle(
            color = Color(0xFFFAF7F0),
            radius = radiusPx,
            center = Offset(fillX, cy),
        )
    }
}

@Composable
private fun RecapControlChip(
    label: String,
    highlighted: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) Color(0x24E4F222) else Color(0x8C18191D),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) Color(0x8CE4F222) else Color(0x29FFFFFF),
        ),
        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlighted) RecapPalette.Lime else DesktopColors.Mist,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                color = if (highlighted) RecapPalette.Lime else DesktopColors.Mist,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun RecapControlIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0x8C18191D),
        border = BorderStroke(1.dp, Color(0x29FFFFFF)),
        modifier = Modifier
            .size(32.dp)
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = DesktopColors.Mist,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun OuterNavCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color(0x9E16171A),
        border = BorderStroke(1.dp, Color(0x2EFFFFFF)),
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.28f }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
