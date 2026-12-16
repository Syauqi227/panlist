package com.metrolist.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.desktop.model.resize
import com.metrolist.desktop.recap.MonthListeningStat
import com.metrolist.desktop.recap.PlayPatternSlice
import com.metrolist.desktop.recap.RecapSongStat
import com.metrolist.desktop.recap.TimeOfDayDistribution
import com.metrolist.desktop.recap.YearlyRecapAggregator
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal object EchoReplayPalette {
    val CanvasVoid = DesktopColors.Void               // #08090A
    val SurfaceCarbon = DesktopColors.Carbon          // #0F1011
    val SurfaceObsidian = DesktopColors.Obsidian      // #161718
    val SurfaceSlate = DesktopColors.Slate            // #23252A
    val OliveBackdrop = Color(0xFF101309)             // Deep olive-void wash matching Echo AcidLime
    val OliveCard = Color(0xFF151A0C)                 // Tilted Steam-style bento card surface
    val OliveCardBorder = Color(0xFF2B3417)
    val BorderHairline = DesktopColors.Border
    val BorderSubtle = DesktopColors.BorderSubtle
    val BorderActive = DesktopColors.Smoke

    val TextPrimary = DesktopColors.Paper
    val TextBone = DesktopColors.Bone
    val TextSecondary = DesktopColors.Mist
    val TextMuted = DesktopColors.Fog
    val TextDim = DesktopColors.Ash

    val AccentLime = DesktopColors.AcidLime           // #E4F222
    val AccentTeal = DesktopColors.SignalTeal         // #02B8CC
    val AccentGreen = DesktopColors.PulseGreen        // #27A644
    val AccentAmber = DesktopColors.Warning           // #E5A124
    val AccentCoral = DesktopColors.CoralRed          // #EB5757
}

internal val SteamReplayEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

internal val EchoReplayFontFamily: FontFamily = FontFamily(
    Font(resource = "fonts/Outfit-Regular.ttf", weight = FontWeight.Normal),
    Font(resource = "fonts/Outfit-Medium.ttf", weight = FontWeight.Medium),
    Font(resource = "fonts/Outfit-SemiBold.ttf", weight = FontWeight.SemiBold),
    Font(resource = "fonts/Outfit-Bold.ttf", weight = FontWeight.Bold),
    Font(resource = "fonts/Outfit-ExtraBold.ttf", weight = FontWeight.ExtraBold),
    Font(resource = "fonts/Outfit-Black.ttf", weight = FontWeight.Black),
)

internal fun songAccentColor(colorSlotIndex: Int): Color = when (colorSlotIndex) {
    0 -> EchoReplayPalette.AccentLime
    1 -> EchoReplayPalette.AccentTeal
    2 -> EchoReplayPalette.AccentGreen
    3 -> EchoReplayPalette.AccentAmber
    4 -> EchoReplayPalette.AccentCoral
    5 -> Color(0xFF8CE04B)
    6 -> Color(0xFF22C3A6)
    7 -> Color(0xFFE58E3C)
    else -> EchoReplayPalette.BorderActive
}

internal fun donutSliceColor(index: Int): Color = when (index) {
    0 -> EchoReplayPalette.AccentTeal
    1 -> EchoReplayPalette.AccentCoral
    2 -> EchoReplayPalette.AccentLime
    else -> EchoReplayPalette.AccentGreen
}

internal fun formatPctLabel(pct: Float): String = when {
    pct <= 0f -> "0%"
    pct < 1f -> "<1%"
    else -> "${pct.roundToInt()}%"
}

internal fun resolveSongArtworkUrl(
    song: RecapSongStat,
    resolvedThumbs: Map<String, String>,
): String? {
    val key = "${song.title.lowercase()}|${song.artist.lowercase()}"
    val raw = resolvedThumbs[key] ?: song.thumbnailUrl
    return raw?.takeIf { it.isNotBlank() }?.resize(544, 544)
}

@Composable
internal fun SongArtworkThumbnail(
    song: RecapSongStat,
    resolvedThumbs: Map<String, String>,
    modifier: Modifier = Modifier,
    fallbackSlot: Int = song.colorSlotIndex.coerceAtLeast(0),
) {
    val url = resolveSongArtworkUrl(song, resolvedThumbs)
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.background(EchoReplayPalette.SurfaceObsidian),
        )
    } else {
        val bg = songAccentColor(fallbackSlot)
        val initials = song.title
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "E" }
        Box(
            modifier = modifier.background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = EchoReplayPalette.CanvasVoid,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
            )
        }
    }
}

/**
 * Scroll-triggered horizontal milestone progress bar modeled after Steam Replay's "How You Compare" bars,
 * featuring animated count-up numbers, diagonal striped bar end-cap, and reference tick line.
 */
@Composable
internal fun MilestoneProgressBarRow(
    icon: ImageVector,
    prefixText: String,
    targetValue: Int,
    unitSuffix: String,
    fillFraction: Float,
    markerFraction: Float,
    markerLabel: String,
    animateTrigger: Boolean,
    accentColor: Color = EchoReplayPalette.AccentLime,
    animationDelayMs: Int = 0,
) {
    val animatedFrac = remember { Animatable(0f) }
    val animatedNum = remember { Animatable(0f) }

    LaunchedEffect(animateTrigger, targetValue, fillFraction) {
        if (animateTrigger) {
            animatedFrac.snapTo(0f)
            animatedNum.snapTo(0f)
            animatedFrac.animateTo(
                targetValue = fillFraction.coerceIn(0.03f, 1f),
                animationSpec = tween(durationMillis = 1450, delayMillis = animationDelayMs, easing = SteamReplayEasing),
            )
        }
    }

    LaunchedEffect(animateTrigger, targetValue) {
        if (animateTrigger) {
            animatedNum.animateTo(
                targetValue = targetValue.toFloat(),
                animationSpec = tween(durationMillis = 1450, delayMillis = animationDelayMs, easing = SteamReplayEasing),
            )
        }
    }

    val displayCount = animatedNum.value.roundToInt()

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFF0C0E07),
        border = BorderStroke(1.dp, EchoReplayPalette.OliveCardBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left icon compartment matching Steam Replay "How You Compare"
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF171B09)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(42.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$prefixText ",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = "${YearlyRecapAggregator.formatIndonesianNumber(displayCount)} $unitSuffix",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.alignByBaseline(),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                ) {
                    val barH = 16.dp.toPx()
                    val barTop = 0f
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

                    // Track background with subtle border
                    drawRoundRect(
                        color = Color(0xFF070805),
                        topLeft = Offset(0f, barTop),
                        size = Size(size.width, barH),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = Color(0xFF2D3315),
                        topLeft = Offset(0f, barTop),
                        size = Size(size.width, barH),
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    // Animated filled segment + subtle speckled/hatch tip
                    val fillW = (size.width * animatedFrac.value).coerceAtLeast(barH)
                    val fillPath = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = 0f,
                                top = barTop,
                                right = fillW,
                                bottom = barTop + barH,
                                cornerRadius = corner,
                            ),
                        )
                    }
                    clipPath(fillPath) {
                        drawRect(
                            color = accentColor,
                            topLeft = Offset(0f, barTop),
                            size = Size(fillW, barH),
                        )
                        val stripeStart = (fillW - 24.dp.toPx()).coerceAtLeast(0f)
                        var sx = stripeStart - barH
                        while (sx < fillW + barH) {
                            drawLine(
                                color = EchoReplayPalette.CanvasVoid.copy(alpha = 0.22f),
                                start = Offset(sx, barTop + barH),
                                end = Offset(sx + barH, barTop),
                                strokeWidth = 2.5.dp.toPx(),
                            )
                            sx += 7.dp.toPx()
                        }
                    }

                    // Upward triangle pointer (▲) below bar matching Steam Median marker
                    val tickX = size.width * markerFraction.coerceIn(0.05f, 0.95f)
                    val triTopY = barH + 2.dp.toPx()
                    val triHalfW = 5.dp.toPx()
                    val triH = 6.dp.toPx()
                    val triPath = Path().apply {
                        moveTo(tickX, triTopY)
                        lineTo(tickX - triHalfW, triTopY + triH)
                        lineTo(tickX + triHalfW, triTopY + triH)
                        close()
                    }
                    drawPath(path = triPath, color = EchoReplayPalette.TextSecondary)
                }

                Spacer(modifier = Modifier.height(2.dp))
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val frac = markerFraction.coerceIn(0.08f, 0.92f)
                    val offsetX = (maxWidth * frac) - 95.dp
                    Text(
                        text = markerLabel,
                        color = EchoReplayPalette.TextSecondary,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(190.dp)
                            .offset(x = offsetX.coerceIn(0.dp, (maxWidth - 190.dp).coerceAtLeast(0.dp))),
                    )
                }
            }
        }
    }
}

/**
 * Interactive Steam Replay Donut chart for Play Pattern distribution (`Lagu Andalan`, `Sering Mampir`, `Eksplorasi Baru`).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InteractivePlayPatternDonut(
    slices: List<PlayPatternSlice>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIdx = selectedIndex.coerceIn(0, (slices.size - 1).coerceAtLeast(0))

    // Pre-compute sweep angles for positive slices
    val positiveSum = slices.sumOf { it.sharePct.toDouble() }.toFloat().coerceAtLeast(0.01f)
    val startAngles = remember(slices) {
        var angle = -90f
        slices.map { slice ->
            val sweep = (slice.sharePct / positiveSum) * 360f
            val pair = angle to sweep
            angle += sweep
            pair
        }
    }

    val radiusAnim0 by animateFloatAsState(
        targetValue = if (activeIdx == 0) 16f else 0f,
        animationSpec = tween(durationMillis = 380, easing = SteamReplayEasing),
    )
    val radiusAnim1 by animateFloatAsState(
        targetValue = if (activeIdx == 1) 16f else 0f,
        animationSpec = tween(durationMillis = 380, easing = SteamReplayEasing),
    )
    val radiusAnim2 by animateFloatAsState(
        targetValue = if (activeIdx == 2) 16f else 0f,
        animationSpec = tween(durationMillis = 380, easing = SteamReplayEasing),
    )
    val extraRadii = listOf(radiusAnim0, radiusAnim1, radiusAnim2)

    val alpha0 by animateFloatAsState(if (activeIdx == 0) 1f else 0.30f, tween(380, easing = SteamReplayEasing))
    val alpha1 by animateFloatAsState(if (activeIdx == 1) 1f else 0.30f, tween(380, easing = SteamReplayEasing))
    val alpha2 by animateFloatAsState(if (activeIdx == 2) 1f else 0.30f, tween(380, easing = SteamReplayEasing))
    val sliceAlphas = listOf(alpha0, alpha1, alpha2)

    fun hitTestSlice(pos: Offset, width: Float, height: Float): Int {
        val cx = width / 2f
        val cy = height / 2f
        val dx = pos.x - cx
        val dy = pos.y - cy
        val dist = hypot(dx, dy)
        val maxR = minOf(width, height) * 0.45f
        val minR = maxR * 0.42f
        if (dist < minR || dist > maxR + 24f) return -1

        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (deg < -90f) deg += 360f
        for (i in startAngles.indices) {
            val (start, sweep) = startAngles[i]
            if (sweep <= 0.5f) continue
            if (deg >= start && deg <= start + sweep) return i
        }
        return -1
    }

    Box(
        modifier = modifier
            .size(276.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .onPointerEvent(PointerEventType.Move) { ev ->
                val pos = ev.changes.firstOrNull()?.position ?: return@onPointerEvent
                val hit = hitTestSlice(pos, size.width.toFloat(), size.height.toFloat())
                if (hit in slices.indices && hit != activeIdx) {
                    onSelectIndex(hit)
                }
            }
            .pointerInput(slices) {
                detectTapGestures { offset ->
                    val hit = hitTestSlice(offset, size.width.toFloat(), size.height.toFloat())
                    if (hit in slices.indices) {
                        onSelectIndex(hit)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseDiameter = minOf(size.width, size.height) * 0.78f
            val baseStroke = baseDiameter * 0.25f

            if (slices.all { it.sharePct <= 0f }) {
                drawArc(
                    color = EchoReplayPalette.SurfaceSlate,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = baseStroke),
                    topLeft = Offset((size.width - baseDiameter) / 2f, (size.height - baseDiameter) / 2f),
                    size = Size(baseDiameter, baseDiameter),
                )
            } else {
                startAngles.forEachIndexed { idx, (startAngle, sweep) ->
                    if (sweep > 0.5f) {
                        val isSelected = idx == activeIdx
                        val pop = extraRadii.getOrElse(idx) { 0f }
                        val sliceAlpha = sliceAlphas.getOrElse(idx) { 0.30f }
                        val d = baseDiameter + pop
                        val stroke = baseStroke + pop * 0.7f
                        val gap = if (slices.count { it.sharePct > 0.5f } > 1) 2.5f else 0f
                        val baseColor = donutSliceColor(idx)
                        if (isSelected) {
                            drawArc(
                                color = baseColor.copy(alpha = 0.28f),
                                startAngle = startAngle + gap / 2f,
                                sweepAngle = (sweep - gap).coerceAtLeast(1f),
                                useCenter = false,
                                style = Stroke(width = stroke + 10.dp.toPx(), cap = StrokeCap.Butt),
                                topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f),
                                size = Size(d, d),
                            )
                        }
                        drawArc(
                            color = baseColor.copy(alpha = sliceAlpha),
                            startAngle = startAngle + gap / 2f,
                            sweepAngle = (sweep - gap).coerceAtLeast(1f),
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f),
                            size = Size(d, d),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 4-axis spider/radar polygon chart mapping `Pagi`, `Siang`, `Sore`, and `Malam` listening distribution.
 */
@Composable
internal fun ListeningRhythmRadarChart(
    distribution: TimeOfDayDistribution,
    animateTrigger: Boolean,
    modifier: Modifier = Modifier,
) {
    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(animateTrigger, distribution) {
        if (animateTrigger) {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1300, easing = SteamReplayEasing),
            )
        }
    }

    val axes = listOf(
        Triple("Pagi (05–10)", -PI / 2.0, distribution.morningPct),
        Triple("Siang (11–16)", 0.0, distribution.afternoonPct),
        Triple("Sore (17–20)", PI / 2.0, distribution.eveningPct),
        Triple("Malam (21–04)", PI, distribution.nightPct),
    )
    val maxPct = maxOf(45, axes.maxOf { it.third })

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(312.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(244.dp),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = minOf(size.width, size.height) * 0.42f

            // Concentric reference diamond rings
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { factor ->
                val ringPath = Path()
                axes.forEachIndexed { idx, (_, angle, _) ->
                    val px = cx + (cos(angle) * maxR * factor).toFloat()
                    val py = cy + (sin(angle) * maxR * factor).toFloat()
                    if (idx == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                ringPath.close()
                drawPath(
                    path = ringPath,
                    color = EchoReplayPalette.BorderActive.copy(alpha = 0.45f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // Axis spokes
            axes.forEach { (_, angle, _) ->
                drawLine(
                    color = EchoReplayPalette.BorderActive.copy(alpha = 0.55f),
                    start = Offset(cx, cy),
                    end = Offset(cx + (cos(angle) * maxR).toFloat(), cy + (sin(angle) * maxR).toFloat()),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Animated data polygon
            val dataPts = axes.map { (_, angle, pct) ->
                val norm = ((pct.toFloat() / maxPct.toFloat()) * animProgress.value).coerceIn(0.06f, 1f)
                Offset(
                    x = cx + (cos(angle) * maxR * norm).toFloat(),
                    y = cy + (sin(angle) * maxR * norm).toFloat(),
                )
            }
            val dataPath = Path().apply {
                dataPts.forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
                close()
            }
            drawPath(
                path = dataPath,
                color = EchoReplayPalette.AccentLime.copy(alpha = 0.28f),
            )
            drawPath(
                path = dataPath,
                color = EchoReplayPalette.AccentLime,
                style = Stroke(width = 2.2.dp.toPx()),
            )
            dataPts.forEach { pt ->
                drawCircle(
                    color = EchoReplayPalette.AccentLime,
                    radius = 4.5.dp.toPx(),
                    center = pt,
                )
                drawCircle(
                    color = EchoReplayPalette.CanvasVoid,
                    radius = 2.dp.toPx(),
                    center = pt,
                )
            }
        }

        // Crisp Compose labels positioned outside the 4 vertices
        Text(
            text = "Pagi · ${distribution.morningPct}%",
            color = EchoReplayPalette.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        Text(
            text = "Sore · ${distribution.eveningPct}%",
            color = EchoReplayPalette.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        Text(
            text = "Malam\n${distribution.nightPct}%",
            color = EchoReplayPalette.AccentLime,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            lineHeight = 18.sp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp),
        )
        Text(
            text = "Siang\n${distribution.afternoonPct}%",
            color = EchoReplayPalette.AccentTeal,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
            lineHeight = 18.sp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        )
    }
}

/**
 * 12-month vertical bar chart for an individual song (used inside Top 5 Deep-Dive Banners and Detail Modal),
 * featuring hover highlighting and Steam-style floating tooltip ("X% waktu dengar [Title] terjadi di [Bulan]").
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SongMonthlyBarChart(
    song: RecapSongStat,
    barColor: Color,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 142.dp,
    steamStyle: Boolean = false,
    animateTrigger: Boolean = true,
) {
    val monthlyMs = if (song.monthlyMs.size == 12) song.monthlyMs else List(12) { 0L }
    val songTotalMs = monthlyMs.sum().coerceAtLeast(1L)
    val monthlyPcts = monthlyMs.map { ((it.toDouble() / songTotalMs.toDouble()) * 100.0).toFloat() }
    val maxPct = monthlyPcts.maxOrNull()?.coerceAtLeast(10f) ?: 10f

    var hoveredMonth by remember { mutableIntStateOf(-1) }
    var hoveredPointerY by remember { mutableFloatStateOf(0f) }
    val animGrowth = remember(song.songId) { Animatable(0f) }
    LaunchedEffect(song.songId, animateTrigger) {
        if (!animateTrigger) {
            animGrowth.snapTo(0f)
            return@LaunchedEffect
        }
        animGrowth.snapTo(0f)
        animGrowth.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1200, easing = SteamReplayEasing),
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val yAxisW = if (steamStyle) 52.dp else 42.dp
        val yTicks = if (steamStyle) {
            listOf(
                "${maxPct.roundToInt()}%",
                "${(maxPct * 0.75f).roundToInt()}%",
                "${(maxPct * 0.50f).roundToInt()}%",
                "${(maxPct * 0.25f).roundToInt()}%",
                "<1%",
            )
        } else {
            listOf(
                "${maxPct.roundToInt()}%",
                "${(maxPct * 0.5f).roundToInt()}%",
                "<1%",
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Y-Axis Labels (0 baseline at bottom)
                Column(
                    modifier = Modifier
                        .width(yAxisW)
                        .fillMaxHeight()
                        .padding(end = if (steamStyle) 10.dp else 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    yTicks.forEachIndexed { idx, label ->
                        val isLast = idx == yTicks.lastIndex
                        Text(
                            text = label,
                            color = when {
                                steamStyle -> Color.White.copy(alpha = if (isLast) 0.72f else 0.88f)
                                isLast -> EchoReplayPalette.TextDim
                                else -> EchoReplayPalette.TextMuted
                            },
                            fontSize = if (steamStyle) 13.sp else 10.sp,
                            fontWeight = if (steamStyle) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }

                // 12 Month Bars with optional Steam horizontal gridlines
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    if (steamStyle) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = Color.White.copy(alpha = 0.16f)
                            val axisColor = Color.White.copy(alpha = 0.26f)
                            // Vertical Y-axis line
                            drawLine(
                                color = axisColor,
                                start = Offset(0f, 0f),
                                end = Offset(0f, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                            // Horizontal gridlines matching Y ticks
                            val steps = yTicks.size - 1
                            for (i in 0..steps) {
                                val y = (size.height / steps) * i
                                drawLine(
                                    color = if (i == steps) axisColor else gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(if (steamStyle) 8.dp else 6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for (mIdx in 0 until 12) {
                            val pct = monthlyPcts[mIdx]
                            val isHovered = hoveredMonth == mIdx
                            val normalized = if (monthlyMs[mIdx] > 0L) {
                                (pct / maxPct).coerceIn(0.06f, 1f)
                            } else {
                                0f
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        when {
                                            isHovered && steamStyle -> Color(0x28FFFFFF)
                                            isHovered -> Color(0x14FFFFFF)
                                            else -> Color.Transparent
                                        },
                                        RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                    )
                                    .onPointerEvent(PointerEventType.Enter) { event ->
                                        hoveredMonth = mIdx
                                        event.changes.firstOrNull()?.position?.y?.let { hoveredPointerY = it }
                                    }
                                    .onPointerEvent(PointerEventType.Move) { event ->
                                        hoveredMonth = mIdx
                                        event.changes.firstOrNull()?.position?.y?.let { hoveredPointerY = it }
                                    }
                                    .onPointerEvent(PointerEventType.Exit) {
                                        if (hoveredMonth == mIdx) hoveredMonth = -1
                                    },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (!steamStyle) {
                                    // Subtle baseline hairline per column
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(EchoReplayPalette.BorderSubtle),
                                    )
                                }
                                if (normalized > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(if (steamStyle) 0.62f else 0.68f)
                                            .fillMaxHeight(normalized * animGrowth.value)
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = if (steamStyle) 2.dp else 3.dp,
                                                    topEnd = if (steamStyle) 2.dp else 3.dp,
                                                ),
                                            )
                                            .background(barColor),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (steamStyle) 12.dp else 6.dp))

            // X-Axis Month Labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = yAxisW),
                horizontalArrangement = Arrangement.spacedBy(if (steamStyle) 8.dp else 6.dp),
            ) {
                YearlyRecapAggregator.MONTH_LABELS_ID.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        color = when {
                            hoveredMonth == idx -> Color.White
                            steamStyle -> Color.White.copy(alpha = 0.84f)
                            else -> EchoReplayPalette.TextMuted
                        },
                        fontSize = if (steamStyle) 13.sp else 11.sp,
                        fontWeight = if (hoveredMonth == idx) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (steamStyle) {
                                    Modifier.graphicsLayer { rotationZ = -32f }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }
        }

        // Hover tooltip card positioned away from hovered bar and following cursor Y
        if (hoveredMonth in 0..11 && monthlyMs[hoveredMonth] > 0L) {
            val pctStr = formatPctLabel(monthlyPcts[hoveredMonth])
            val monthName = YearlyRecapAggregator.MONTH_FULL_LABELS_ID[hoveredMonth]
            val density = LocalDensity.current
            val tooltipMaxW = 248.dp
            val tooltipWidthPx = with(density) { tooltipMaxW.toPx() }
            val gapPx = with(density) { 22.dp.toPx() }
            val maxWidthPx = with(density) { maxWidth.toPx() }
            val yAxisPx = with(density) { yAxisW.toPx() }
            val barAreaWidthPx = (maxWidthPx - yAxisPx).coerceAtLeast(1f)
            val colWidthPx = barAreaWidthPx / 12f
            val colLeftPx = yAxisPx + hoveredMonth * colWidthPx
            val colRightPx = colLeftPx + colWidthPx

            val tooltipOffsetX = if (colRightPx + gapPx + tooltipWidthPx <= maxWidthPx) {
                (colRightPx + gapPx).roundToInt()
            } else {
                (colLeftPx - gapPx - tooltipWidthPx).coerceAtLeast(0f).roundToInt()
            }
            val chartHeightPx = with(density) { chartHeight.toPx() }
            val estimatedTooltipHeightPx = with(density) { 52.dp.toPx() }
            val tooltipOffsetY = (hoveredPointerY - estimatedTooltipHeightPx * 0.5f)
                .coerceIn(0f, (chartHeightPx - estimatedTooltipHeightPx).coerceAtLeast(0f))
                .roundToInt()

            Surface(
                shape = DesktopRadii.Button,
                color = EchoReplayPalette.CanvasVoid.copy(alpha = 0.94f),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(tooltipOffsetX, tooltipOffsetY) }
                    .widthIn(max = tooltipMaxW),
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(
                        text = "$pctStr waktu dengar ${song.title} terjadi di $monthName",
                        color = EchoReplayPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

/**
 * Full-width Steam Replay "Your Playtime by Month" stacked vertical bar chart.
 * Each month stacks colored segments for the top songs in that month + "Lagu lainnya",
 * with column hover illumination and a rich floating breakdown popover.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun StackedMonthlyPlaytimeChart(
    monthlyStats: List<MonthListeningStat>,
    resolvedThumbs: Map<String, String>,
    animateTrigger: Boolean,
    modifier: Modifier = Modifier,
) {
    val maxYearPct = monthlyStats.maxOfOrNull { it.shareOfYearPct }?.coerceAtLeast(8f) ?: 20f
    var hoveredMonth by remember { mutableIntStateOf(-1) }
    var hoveredSliceId by remember { mutableStateOf<String?>(null) }
    var hoveredPointerY by remember { mutableFloatStateOf(0f) }

    val animGrowth = remember { Animatable(0f) }
    LaunchedEffect(animateTrigger, monthlyStats) {
        if (animateTrigger) {
            animGrowth.snapTo(0f)
            animGrowth.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1350, easing = SteamReplayEasing),
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val chartHeight = 340.dp
        val yAxisW = 52.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier
                        .width(yAxisW)
                        .fillMaxHeight()
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("${maxYearPct.roundToInt()}%", color = Color.White.copy(alpha = 0.86f), fontSize = 12.5.sp)
                    Text("${(maxYearPct * 0.66f).roundToInt()}%", color = Color.White.copy(alpha = 0.86f), fontSize = 12.5.sp)
                    Text("${(maxYearPct * 0.33f).roundToInt()}%", color = Color.White.copy(alpha = 0.86f), fontSize = 12.5.sp)
                    Text("<1%", color = Color.White.copy(alpha = 0.68f), fontSize = 12.5.sp)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Horizontal faint guide lines matching Steam
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.16f)),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        monthlyStats.forEachIndexed { idx, month ->
                            val isHovered = hoveredMonth == idx
                            val colFrac = if (month.listenedMs > 0L) {
                                (month.shareOfYearPct / maxYearPct).coerceIn(0.05f, 1f)
                            } else {
                                0f
                            }
                            val namedSlices = month.songSlices.filter { it.colorSlotIndex >= 0 }
                            // Do not render "lagu lainnya" segment in the bar chart; keep only named song slices
                            val barSlicesTopToBottom = namedSlices.reversed()

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(
                                        if (isHovered && colFrac > 0f) Color(0xE6ECEFF2) else Color.Transparent,
                                    )
                                    .onPointerEvent(PointerEventType.Enter) { event ->
                                        hoveredMonth = idx
                                        event.changes.firstOrNull()?.position?.y?.let { hoveredPointerY = it }
                                    }
                                    .onPointerEvent(PointerEventType.Move) { event ->
                                        hoveredMonth = idx
                                        event.changes.firstOrNull()?.position?.y?.let { hoveredPointerY = it }
                                    }
                                    .onPointerEvent(PointerEventType.Exit) {
                                        if (hoveredMonth == idx) {
                                            hoveredMonth = -1
                                            hoveredSliceId = null
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (colFrac > 0f) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth(0.72f)
                                            .fillMaxHeight(colFrac * animGrowth.value),
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        if (barSlicesTopToBottom.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(EchoReplayPalette.AccentLime),
                                            )
                                        } else {
                                            barSlicesTopToBottom.forEach { slice ->
                                                val segWeight = slice.shareOfMonthPct.coerceAtLeast(2f)
                                                val isSegmentHovered = isHovered && hoveredSliceId == slice.songId
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .weight(segWeight)
                                                        .background(songAccentColor(slice.colorSlotIndex))
                                                        .then(
                                                            if (isSegmentHovered) {
                                                                Modifier.border(1.5.dp, Color(0xFF14181F))
                                                            } else {
                                                                Modifier
                                                            },
                                                        )
                                                        .onPointerEvent(PointerEventType.Enter) {
                                                            hoveredMonth = idx
                                                            hoveredSliceId = slice.songId
                                                        }
                                                        .onPointerEvent(PointerEventType.Move) {
                                                            hoveredMonth = idx
                                                            hoveredSliceId = slice.songId
                                                        },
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

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = yAxisW),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                monthlyStats.forEachIndexed { idx, month ->
                    Text(
                        text = month.shortLabel,
                        color = when {
                            hoveredMonth == idx -> Color.White
                            month.isPeak -> EchoReplayPalette.AccentLime
                            else -> Color.White.copy(alpha = 0.82f)
                        },
                        fontSize = 13.sp,
                        fontWeight = if (hoveredMonth == idx || month.isPeak) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer { rotationZ = -32f },
                    )
                }
            }
        }

        // Rich Steam-style floating breakdown popover on column/segment hover
        val hoveredStat = monthlyStats.getOrNull(hoveredMonth)
        AnimatedVisibility(
            visible = hoveredStat != null && hoveredStat.listenedMs > 0L,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(110)),
        ) {
            if (hoveredStat != null && hoveredStat.listenedMs > 0L) {
                val density = LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val yAxisPx = with(density) { yAxisW.toPx() }
                val colAreaW = (maxWidthPx - yAxisPx).coerceAtLeast(1f)
                val colWidthPx = colAreaW / 12f
                val colLeftPx = yAxisPx + hoveredStat.monthIndex * colWidthPx
                val colRightPx = colLeftPx + colWidthPx

                val popoverW = 284.dp
                val popoverWPx = with(density) { popoverW.toPx() }
                val gapPx = with(density) { 12.dp.toPx() }
                val xPx = if (colRightPx + gapPx + popoverWPx <= maxWidthPx) {
                    colRightPx + gapPx
                } else {
                    (colLeftPx - gapPx - popoverWPx).coerceAtLeast(0f)
                }

                val chartHeightPx = with(density) { chartHeight.toPx() }
                val estPopoverHPx = with(density) { 148.dp.toPx() }
                val yPx = (hoveredPointerY - estPopoverHPx * 0.45f)
                    .coerceIn(0f, (chartHeightPx - estPopoverHPx).coerceAtLeast(0f))

                val namedSlices = hoveredStat.songSlices.filter { it.colorSlotIndex >= 0 }
                val otherSlice = hoveredStat.songSlices.firstOrNull { it.colorSlotIndex < 0 }
                val listSlices = buildList {
                    addAll(namedSlices.reversed())
                    if (otherSlice != null) add(otherSlice)
                }
                val activeSlice = listSlices.firstOrNull { it.songId == hoveredSliceId }
                    ?: namedSlices.firstOrNull()
                    ?: listSlices.firstOrNull()
                val coverSlice = activeSlice?.takeIf { it.colorSlotIndex >= 0 }
                    ?: namedSlices.firstOrNull()
                val activeColor = if (activeSlice != null) {
                    songAccentColor(activeSlice.colorSlotIndex)
                } else {
                    EchoReplayPalette.AccentLime
                }
                val monthName = YearlyRecapAggregator.MONTH_FULL_LABELS_ID[hoveredStat.monthIndex]

                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color(0xFF565C66),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .width(popoverW),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Light cool-gray Steam header strip
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFA2A8B0))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                        append(formatPctLabel(hoveredStat.shareOfYearPct))
                                    }
                                    append(" waktu dengar tahun ini di $monthName")
                                },
                                color = Color(0xFF101318),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // Split body: Left active-song colored cover panel + Right breakdown list
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                        ) {
                            // Left panel tinted with active song's bar color
                            Box(
                                modifier = Modifier
                                    .width(78.dp)
                                    .fillMaxHeight()
                                    .background(activeColor)
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (coverSlice != null) {
                                    val thumb = (resolvedThumbs["${coverSlice.title.lowercase()}|${coverSlice.artist.lowercase()}"]
                                        ?: coverSlice.thumbnailUrl)?.resize(240, 240)
                                    if (!thumb.isNullOrBlank()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = coverSlice.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(EchoReplayPalette.SurfaceCarbon),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(EchoReplayPalette.CanvasVoid.copy(alpha = 0.72f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = coverSlice.title.take(2).uppercase(),
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                        }
                                    }
                                }
                            }

                            // Right slate panel with highlighted active song row (includes "lagu lainnya")
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF565C66))
                                    .padding(top = 6.dp, bottom = 7.dp, end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = "Dari waktu tersebut:",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Normal,
                                    modifier = Modifier.padding(start = 10.dp, bottom = 2.dp),
                                )

                                listSlices.forEach { slice ->
                                    val isRowActive = activeSlice?.songId == slice.songId
                                    val rowColor = songAccentColor(slice.colorSlotIndex)
                                    val rowTextColor = if (isRowActive && rowColor.luminance() > 0.55f) {
                                        Color(0xFF101318)
                                    } else {
                                        Color.White
                                    }
                                    val isOthers = slice.colorSlotIndex < 0

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isRowActive) rowColor else Color.Transparent)
                                            .padding(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                                                    append(formatPctLabel(slice.shareOfMonthPct))
                                                }
                                                append(" di ")
                                                withStyle(
                                                    SpanStyle(
                                                        fontWeight = if (isOthers) FontWeight.Normal else FontWeight.Bold,
                                                    ),
                                                ) {
                                                    append(if (isOthers) "lagu lainnya" else slice.title)
                                                }
                                            },
                                            color = rowTextColor,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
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
}
