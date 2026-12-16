package com.metrolist.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.desktop.recap.RecapPosterExporter
import com.metrolist.desktop.recap.RecapPosterFormat
import com.metrolist.desktop.recap.RecapSongStat
import com.metrolist.desktop.recap.YearlyRecapAggregator
import com.metrolist.desktop.recap.YearlyRecapData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.image.BufferedImage
import java.io.File

/**
 * Expanded Steam-Replay-style song detail modal opened by clicking any song capsule in Highlights or Explorer.
 */
@Composable
internal fun SongDetailModal(
    song: RecapSongStat?,
    resolvedThumbs: Map<String, String>,
    isPreviewPlaying: Boolean,
    onTogglePreview: (RecapSongStat) -> Unit,
    onDismiss: () -> Unit,
) {
    var lastRenderedSong by remember { mutableStateOf<RecapSongStat?>(null) }
    if (song != null) {
        lastRenderedSong = song
    }
    val displaySong = song ?: lastRenderedSong

    AnimatedVisibility(
        visible = song != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(440)),
    ) {
        if (displaySong != null) {
            val activeSong = displaySong
            val accent = songAccentColor(activeSong.colorSlotIndex)
            val artUrl = resolveSongArtworkUrl(activeSong, resolvedThumbs)
            val firstMonthName = if (activeSong.firstPlayedMonthIndex in 0..11) {
                YearlyRecapAggregator.MONTH_FULL_LABELS_ID[activeSong.firstPlayedMonthIndex]
            } else {
                "Sepanjang Tahun"
            }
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

            val boxSlideProgress = remember(activeSong.songId) { Animatable(0f) }
            val contentRevealProgress = remember(activeSong.songId) { Animatable(0f) }
            LaunchedEffect(activeSong.songId) {
                boxSlideProgress.snapTo(0f)
                contentRevealProgress.snapTo(0f)
                coroutineScope {
                    // 1. Kotakan naik dari bawah ke posisi normal
                    launch {
                        boxSlideProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 480, easing = SteamReplayEasing),
                        )
                    }
                    // 2. Isi mulai fade in + scale up saat kotakan hampir sampai posisi normal,
                    // sehingga ikut bergerak ke atas sebentar lalu selesai scale up saat kotakan normal
                    launch {
                        delay(260L)
                        contentRevealProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 560, easing = SteamReplayEasing),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC908090A))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            ) {
                Surface(
                    shape = RectangleShape,
                    color = EchoReplayPalette.SurfaceCarbon,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(top = 68.dp)
                        .fillMaxSize()
                        .animateEnterExit(
                            enter = EnterTransition.None,
                            exit = slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = tween(durationMillis = 460, easing = SteamReplayEasing),
                            ),
                        )
                        .graphicsLayer {
                            translationY = size.height * (1f - boxSlideProgress.value)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    ) {
                        // Inner content (artwork + scrims + typography + chart) fades in and scales up
                        // right as the sheet nears its resting position, matching Steam Replay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = contentRevealProgress.value.coerceIn(0f, 1f)
                                    alpha = p
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                },
                        ) {
                            // Full-bleed atmospheric artwork backdrop matching Steam Replay modal
                            if (artUrl != null) {
                                AsyncImage(
                                    model = artUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                    alpha = 0.48f,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.88f),
                                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.54f),
                                                EchoReplayPalette.CanvasVoid.copy(alpha = 0.28f),
                                            ),
                                        ),
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.55f),
                                                0.22f to Color.Transparent,
                                                0.62f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.58f),
                                                0.90f to EchoReplayPalette.CanvasVoid.copy(alpha = 0.92f),
                                                1.0f to EchoReplayPalette.CanvasVoid,
                                            ),
                                        ),
                                    ),
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 60.dp, end = 60.dp, top = 46.dp, bottom = 44.dp),
                            ) {
                                Column(modifier = Modifier.padding(end = 56.dp)) {
                                    Text(
                                        text = activeSong.title,
                                        color = Color.White,
                                        fontSize = 58.sp,
                                        lineHeight = 62.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = (-1.4).sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(shadow = titleShadow),
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${activeSong.artist} · Pertama diputar di $firstMonthName",
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(shadow = bodyShadow),
                                    )

                                    Spacer(modifier = Modifier.height(28.dp))

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(46.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        ModalStatItem(
                                            value = formatPctLabel(activeSong.sharePct),
                                            label = "dari Total Waktu",
                                            shadow = bodyShadow,
                                        )
                                        ModalStatItem(
                                            value = YearlyRecapAggregator.formatIndonesianNumber(activeSong.playCount),
                                            label = "Kali Diputar",
                                            shadow = bodyShadow,
                                        )
                                        ModalStatItem(
                                            value = "${activeSong.longestStreakDays}",
                                            label = "Hari Streak",
                                            shadow = bodyShadow,
                                        )
                                        ModalStatItem(
                                            value = YearlyRecapAggregator.formatHoursMinutes(
                                                activeSong.totalListenedMs,
                                                shortMinuteSuffix = true,
                                            ),
                                            label = "Total Durasi",
                                            shadow = bodyShadow,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                Text(
                                    text = "Pertama kali diputar di bulan $firstMonthName.",
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = LocalTextStyle.current.copy(shadow = bodyShadow),
                                    modifier = Modifier.padding(start = 52.dp, bottom = 12.dp),
                                )

                                SongMonthlyBarChart(
                                    song = activeSong,
                                    barColor = accent,
                                    chartHeight = 270.dp,
                                    steamStyle = true,
                                    animateTrigger = contentRevealProgress.value > 0.02f,
                                )
                            }
                        }

                        // Top-right circular white close button riding directly on the rising sheet
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(24.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.88f))
                                .clickable(onClick = onDismiss)
                                .pointerHoverIcon(PointerIcon.Hand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup Detail Lagu",
                                tint = EchoReplayPalette.CanvasVoid,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModalStatItem(
    value: String,
    label: String,
    shadow: Shadow? = null,
) {
    Column {
        Text(
            text = value,
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.6).sp,
            style = LocalTextStyle.current.copy(shadow = shadow),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            style = LocalTextStyle.current.copy(shadow = shadow),
        )
    }
}

/**
 * Steam Replay "Share Your Replay" dialog adapted for Echo Desktop:
 * cycles between Square (1080x1080), Wide (1920x1080), and Tall (1080x1920) live Java2D previews
 * with PNG export, Clipboard copy, and Pictures folder reveal — without unnecessary Steam privacy/URL controls.
 */
@Composable
internal fun ShareRecapDialog(
    visible: Boolean,
    recap: YearlyRecapData,
    resolvedSongThumbs: Map<String, String>,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(200, easing = SteamReplayEasing)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.97f, animationSpec = tween(140)),
    ) {
        var selectedFormat by remember { mutableStateOf(RecapPosterFormat.TALL) }
        var previewBuffered by remember { mutableStateOf<BufferedImage?>(null) }
        var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var isRenderingPreview by remember { mutableStateOf(false) }
        var isExporting by remember { mutableStateOf(false) }
        var lastSavedFile by remember { mutableStateOf<File?>(null) }
        var statusMessage by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(visible, selectedFormat, recap, resolvedSongThumbs.size) {
            if (!visible) return@LaunchedEffect
            isRenderingPreview = true
            val img = RecapPosterExporter.renderPosterImage(
                recap = recap,
                format = selectedFormat,
                resolvedSongThumbs = resolvedSongThumbs,
                resolvedTopSongThumbUrl = recap.topSongs.firstOrNull()?.let { s ->
                    resolvedSongThumbs["${s.title.lowercase()}|${s.artist.lowercase()}"] ?: s.thumbnailUrl
                },
            )
            val composeBmp = withContext(Dispatchers.Default) { img.toComposeImageBitmap() }
            previewBuffered = img
            previewBitmap = composeBmp
            isRenderingPreview = false
        }

        fun cycleFormat(delta: Int) {
            val all = RecapPosterFormat.entries
            val nextIdx = (all.indexOf(selectedFormat) + delta + all.size) % all.size
            selectedFormat = all[nextIdx]
            statusMessage = null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC08090A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = DesktopRadii.Card,
                color = EchoReplayPalette.SurfaceCarbon,
                border = BorderStroke(1.dp, EchoReplayPalette.BorderActive),
                modifier = Modifier
                    .widthIn(max = 980.dp)
                    .fillMaxWidth(0.92f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Bagikan Replay ${recap.year}",
                            color = EchoReplayPalette.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        SquareActionButton(
                            onClick = onDismiss,
                            icon = Icons.Default.Close,
                            contentDescription = "Tutup Dialog Bagikan",
                            size = 34.dp,
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Two-column Steam Share Stage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Left: Preview Stage + Format Tabs
                        Column(
                            modifier = Modifier.weight(1.35f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(350.dp)
                                    .clip(DesktopRadii.Button)
                                    .background(EchoReplayPalette.CanvasVoid)
                                    .border(1.dp, EchoReplayPalette.BorderHairline, DesktopRadii.Button)
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                SquareActionButton(
                                    onClick = { cycleFormat(-1) },
                                    icon = Icons.Default.ChevronLeft,
                                    contentDescription = "Format Sebelumnya",
                                    size = 36.dp,
                                    modifier = Modifier.align(Alignment.CenterStart),
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(horizontal = 46.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AnimatedContent(
                                        targetState = selectedFormat to previewBitmap,
                                        transitionSpec = {
                                            fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                                        },
                                    ) { (fmt, bmp) ->
                                        val ratio = fmt.width.toFloat() / fmt.height.toFloat()
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = "Pratinjau Poster ${fmt.label}",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .aspectRatio(ratio)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .border(1.dp, EchoReplayPalette.BorderSubtle, RoundedCornerShape(4.dp)),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .aspectRatio(ratio)
                                                    .background(EchoReplayPalette.SurfaceObsidian),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                CircularProgressIndicator(
                                                    color = EchoReplayPalette.AccentLime,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                        }
                                    }

                                    if (isRenderingPreview) {
                                        CircularProgressIndicator(
                                            color = EchoReplayPalette.AccentLime,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(8.dp)
                                                .size(18.dp),
                                        )
                                    }
                                }

                                SquareActionButton(
                                    onClick = { cycleFormat(1) },
                                    icon = Icons.Default.ChevronRight,
                                    contentDescription = "Format Berikutnya",
                                    size = 36.dp,
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Square | Wide | Tall Segmented Selector (exact match to screenshot bottom bar)
                            Row(
                                modifier = Modifier
                                    .clip(DesktopRadii.Button)
                                    .background(EchoReplayPalette.SurfaceObsidian)
                                    .border(1.dp, EchoReplayPalette.BorderHairline, DesktopRadii.Button)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                RecapPosterFormat.entries.forEach { fmt ->
                                    val selected = fmt == selectedFormat
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (selected) EchoReplayPalette.AccentLime else Color.Transparent)
                                            .clickable {
                                                selectedFormat = fmt
                                                statusMessage = null
                                            }
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            color = if (selected) EchoReplayPalette.CanvasVoid else EchoReplayPalette.TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = selectedFormat.recommendation,
                                color = EchoReplayPalette.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        // Right: Focused Local Export & Clipboard Actions
                        Column(
                            modifier = Modifier.weight(0.95f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = DesktopRadii.Button,
                                color = EchoReplayPalette.SurfaceObsidian,
                                border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Format ${selectedFormat.label}",
                                        color = EchoReplayPalette.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Resolusi: ${selectedFormat.width} × ${selectedFormat.height} px · PNG",
                                        color = EchoReplayPalette.AccentLime,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Menggunakan histori dengar lokal Echo Desktop ${recap.year}.",
                                        color = EchoReplayPalette.TextMuted,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (isExporting) return@Button
                                    isExporting = true
                                    statusMessage = null
                                    scope.launch {
                                        val res = RecapPosterExporter.exportPosterPng(
                                            recap = recap,
                                            format = selectedFormat,
                                            resolvedSongThumbs = resolvedSongThumbs,
                                            resolvedTopSongThumbUrl = recap.topSongs.firstOrNull()?.let { s ->
                                                resolvedSongThumbs["${s.title.lowercase()}|${s.artist.lowercase()}"]
                                                    ?: s.thumbnailUrl
                                            },
                                        )
                                        isExporting = false
                                        res.onSuccess { file ->
                                            lastSavedFile = file
                                            statusMessage = "Tersimpan di ${file.absolutePath}"
                                        }.onFailure { err ->
                                            statusMessage = "Gagal menyimpan: ${err.message ?: "error"}"
                                        }
                                    }
                                },
                                enabled = !isExporting,
                                shape = DesktopRadii.Button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EchoReplayPalette.AccentLime,
                                    contentColor = EchoReplayPalette.CanvasVoid,
                                ),
                                contentPadding = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isExporting) "Menyimpan..." else "Simpan Poster PNG",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val img = previewBuffered
                                    if (img == null) {
                                        statusMessage = "Pratinjau belum siap, tunggu sebentar."
                                        return@OutlinedButton
                                    }
                                    RecapPosterExporter.copyPosterToClipboard(img)
                                        .onSuccess {
                                            statusMessage = "Gambar disalin ke clipboard (siap Ctrl+V)."
                                        }
                                        .onFailure { err ->
                                            statusMessage = "Gagal menyalin: ${err.message ?: "error"}"
                                        }
                                },
                                shape = DesktopRadii.Button,
                                border = BorderStroke(1.dp, EchoReplayPalette.BorderActive),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = EchoReplayPalette.SurfaceObsidian,
                                    contentColor = EchoReplayPalette.TextPrimary,
                                ),
                                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Salin Gambar ke Clipboard",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val dir = lastSavedFile?.parentFile ?: RecapPosterExporter.defaultPicturesDir()
                                    dir.mkdirs()
                                    runCatching {
                                        val saved = lastSavedFile
                                        if (saved != null && saved.exists() &&
                                            System.getProperty("os.name").contains("Windows", ignoreCase = true)
                                        ) {
                                            ProcessBuilder("explorer.exe", "/select,${saved.absolutePath}").start()
                                        } else if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().open(dir)
                                        }
                                    }.onFailure {
                                        statusMessage = "Folder output: ${dir.absolutePath}"
                                    }
                                },
                                shape = DesktopRadii.Button,
                                border = BorderStroke(1.dp, EchoReplayPalette.BorderHairline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = EchoReplayPalette.TextSecondary,
                                ),
                                contentPadding = PaddingValues(vertical = 11.dp, horizontal = 16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Buka Folder Echo Replay",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }

                            if (!statusMessage.isNullOrBlank()) {
                                Surface(
                                    shape = DesktopRadii.Button,
                                    color = EchoReplayPalette.OliveCard,
                                    border = BorderStroke(1.dp, EchoReplayPalette.AccentLime.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = statusMessage!!,
                                        color = EchoReplayPalette.AccentLime,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        modifier = Modifier.padding(12.dp),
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
