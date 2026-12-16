package com.metrolist.desktop.recap

import com.metrolist.desktop.model.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.FontMetrics
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.geom.AffineTransform
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/**
 * Exports Echo Replay summary posters in 3 Steam-Replay-inspired aspect ratios (`Square`, `Wide`, `Tall`)
 * styled with Echo Desktop's `Void` + `AcidLime` palette, and supports copying images to clipboard.
 */
object RecapPosterExporter {

    private val COLOR_VOID = Color(0x08, 0x09, 0x0A)
    private val COLOR_OLIVE_WASH = Color(0x13, 0x18, 0x0B)
    private val COLOR_CARBON = Color(0x0F, 0x10, 0x11)
    private val COLOR_OBSIDIAN_TILE = Color(0x16, 0x19, 0x14, 224)
    private val COLOR_TILE_BORDER = Color(0x36, 0x3E, 0x24, 180)
    private val COLOR_PAPER = Color(0xFF, 0xFF, 0xFF)
    private val COLOR_MIST = Color(0xD0, 0xD6, 0xE0)
    private val COLOR_FOG = Color(0x8A, 0x8F, 0x98)
    private val COLOR_LIME = Color(0xE4, 0xF2, 0x22)
    private val COLOR_TEAL = Color(0x02, 0xB8, 0xCC)

    private val CAPSULE_ACCENTS = listOf(
        Color(0xE4, 0xF2, 0x22),
        Color(0x02, 0xB8, 0xCC),
        Color(0x27, 0xA6, 0x44),
        Color(0xE5, 0xA1, 0x24),
        Color(0xEB, 0x57, 0x57),
    )

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
    }

    fun defaultPicturesDir(): File {
        val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: "."
        val pictures = File(home, "Pictures")
        val echoReplayDir = File(pictures, "Echo Replay")
        if (echoReplayDir.exists() || echoReplayDir.mkdirs()) {
            return echoReplayDir
        }
        if (pictures.exists() || pictures.mkdirs()) {
            return pictures
        }
        return File(home)
    }

    suspend fun exportPosterPng(
        recap: YearlyRecapData,
        outputDir: File = defaultPicturesDir(),
        resolvedTopSongThumbUrl: String? = null,
    ): Result<File> = exportPosterPng(
        recap = recap,
        format = RecapPosterFormat.TALL,
        outputDir = outputDir,
        resolvedSongThumbs = emptyMap(),
        resolvedTopSongThumbUrl = resolvedTopSongThumbUrl,
    )

    suspend fun exportPosterPng(
        recap: YearlyRecapData,
        format: RecapPosterFormat,
        outputDir: File = defaultPicturesDir(),
        resolvedSongThumbs: Map<String, String> = emptyMap(),
        resolvedTopSongThumbUrl: String? = null,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            outputDir.mkdirs()
            val formatSuffix = when (format) {
                RecapPosterFormat.TALL -> ""
                RecapPosterFormat.SQUARE -> "-square"
                RecapPosterFormat.WIDE -> "-wide"
            }
            val targetFile = File(outputDir, "Echo-Recap-${recap.year}$formatSuffix.png")

            val canvas = renderPosterImage(
                recap = recap,
                format = format,
                resolvedSongThumbs = resolvedSongThumbs,
                resolvedTopSongThumbUrl = resolvedTopSongThumbUrl,
            )
            ImageIO.write(canvas, "png", targetFile)
            targetFile
        }
    }

    suspend fun renderPosterImage(
        recap: YearlyRecapData,
        format: RecapPosterFormat = RecapPosterFormat.TALL,
        resolvedSongThumbs: Map<String, String> = emptyMap(),
        resolvedTopSongThumbUrl: String? = null,
    ): BufferedImage = withContext(Dispatchers.IO) {
        val songs = recap.topSongs.take(5)
        val coverImages = songs.mapIndexed { idx, song ->
            async {
                val key = "${song.title.lowercase()}|${song.artist.lowercase()}"
                val url = when {
                    idx == 0 && !resolvedTopSongThumbUrl.isNullOrBlank() -> resolvedTopSongThumbUrl
                    !resolvedSongThumbs[key].isNullOrBlank() -> resolvedSongThumbs[key]
                    !song.thumbnailUrl.isNullOrBlank() -> song.thumbnailUrl
                    else -> null
                }
                fetchCoverImage(url?.resize(544, 544))
            }
        }.awaitAll()

        val canvas = BufferedImage(format.width, format.height, BufferedImage.TYPE_INT_ARGB)
        val g2 = canvas.createGraphics()
        try {
            renderPoster(g2, recap, format, coverImages)
        } finally {
            g2.dispose()
        }
        canvas
    }

    fun copyPosterToClipboard(image: BufferedImage): Result<Unit> = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val transferable = object : Transferable {
            override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)
            override fun isDataFlavorSupported(flavor: DataFlavor?): Boolean = DataFlavor.imageFlavor == flavor
            override fun getTransferData(flavor: DataFlavor?): Any {
                if (flavor != DataFlavor.imageFlavor) throw UnsupportedFlavorException(flavor)
                return image as Image
            }
        }
        clipboard.setContents(transferable, null)
    }

    private fun fetchCoverImage(url: String?): BufferedImage? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(3))
                .GET()
                .build()
            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray())
            if (response.statusCode() in 200..299 && response.body().isNotEmpty()) {
                ByteArrayInputStream(response.body()).use { ImageIO.read(it) }
            } else {
                null
            }
        }.getOrNull()
    }

    private fun renderPoster(
        g2: Graphics2D,
        recap: YearlyRecapData,
        format: RecapPosterFormat,
        coverImages: List<BufferedImage?>,
    ) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)

        val w = format.width
        val h = format.height

        drawAngledCollageBackground(g2, w, h, recap, coverImages)

        when (format) {
            RecapPosterFormat.TALL -> renderTallLayout(g2, w, h, recap, coverImages)
            RecapPosterFormat.SQUARE -> renderSquareLayout(g2, w, h, recap, coverImages)
            RecapPosterFormat.WIDE -> renderWideLayout(g2, w, h, recap, coverImages)
        }
    }

    private fun drawAngledCollageBackground(
        g2: Graphics2D,
        w: Int,
        h: Int,
        recap: YearlyRecapData,
        coverImages: List<BufferedImage?>,
    ) {
        // Base Void + subtle olive tint inspired by Steam Replay's textured dark backdrop
        g2.paint = GradientPaint(0f, 0f, COLOR_OLIVE_WASH, 0f, h.toFloat(), COLOR_VOID)
        g2.fillRect(0, 0, w, h)

        val oldTransform: AffineTransform = g2.transform
        val oldComp = g2.composite

        g2.rotate(Math.toRadians(-12.0), w / 2.0, h / 2.0)
        g2.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f)

        val tileSize = (w.coerceAtMost(h) * 0.24f).roundToInt().coerceIn(180, 290)
        val gap = 16
        val cols = (w / tileSize) + 4
        val rows = (h / tileSize) + 4
        val startX = -tileSize * 2
        val startY = -tileSize * 2

        val songs = recap.topSongs
        var idx = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tx = startX + c * (tileSize + gap)
                val ty = startY + r * (tileSize + gap)
                val cover = if (coverImages.isNotEmpty()) coverImages[idx % coverImages.size] else null
                val round = RoundRectangle2D.Double(tx.toDouble(), ty.toDouble(), tileSize.toDouble(), tileSize.toDouble(), 14.0, 14.0)
                if (cover != null) {
                    val prevClip = g2.clip
                    g2.clip = round
                    g2.drawImage(cover, tx, ty, tileSize, tileSize, null)
                    g2.clip = prevClip
                } else {
                    g2.color = CAPSULE_ACCENTS[idx % CAPSULE_ACCENTS.size]
                    g2.fill(round)
                    val title = songs.getOrNull(idx % songs.size.coerceAtLeast(1))?.title ?: "ECHO"
                    g2.color = COLOR_VOID
                    g2.font = Font("SansSerif", Font.BOLD, 34)
                    g2.drawString(title.take(8).uppercase(), tx + 18, ty + tileSize / 2)
                }
                idx++
            }
        }

        g2.transform = oldTransform
        g2.composite = oldComp

        // Directional scrim for crisp readability
        g2.paint = GradientPaint(
            0f,
            0f,
            Color(0x0D, 0x11, 0x07, 198),
            0f,
            h.toFloat(),
            Color(0x08, 0x09, 0x0A, 224),
        )
        g2.fillRect(0, 0, w, h)

        // Top subtle AcidLime accent bar
        g2.color = COLOR_LIME
        g2.fillRect(0, 0, w, 6)
    }

    private fun renderTallLayout(
        g2: Graphics2D,
        w: Int,
        h: Int,
        recap: YearlyRecapData,
        coverImages: List<BufferedImage?>,
    ) {
        drawBrandHeader(g2, centerX = w / 2, topY = 96, recap = recap, titleSize = 72)

        // Hero big stat ("312 Lagu Diputar")
        val heroNum = YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueSongs)
        drawCenteredHeroMetric(
            g2 = g2,
            centerX = w / 2,
            numY = 390,
            value = heroNum,
            label = "Lagu Diputar",
            valueSize = 148,
            labelSize = 36,
        )

        // 2x2 Steam-style translucent KPI grid
        val gridX = 86
        val gridW = w - gridX * 2
        drawStatTileGrid(
            g2 = g2,
            x = gridX,
            y = 505,
            width = gridW,
            tileHeight = 228,
            gap = 24,
            recap = recap,
            valueSize = 66,
            labelSize = 26,
        )

        // Bottom Top 5 Songs Capsule Row
        drawTopSongsCapsuleRow(
            g2 = g2,
            x = 74,
            y = 1110,
            width = w - 148,
            capsuleHeight = 460,
            recap = recap,
            coverImages = coverImages,
            headingSize = 28,
        )

        drawFooterSignature(g2, centerX = w / 2, y = h - 76, recap = recap)
    }

    private fun renderSquareLayout(
        g2: Graphics2D,
        w: Int,
        h: Int,
        recap: YearlyRecapData,
        coverImages: List<BufferedImage?>,
    ) {
        drawBrandHeader(g2, centerX = w / 2, topY = 40, recap = recap, titleSize = 52)

        // Hero metric + 2x2 Grid arranged cleanly with breathing room below headline
        val heroNum = YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueSongs)
        drawCenteredHeroMetric(
            g2 = g2,
            centerX = w / 2,
            numY = 296,
            value = heroNum,
            label = "Lagu Diputar",
            valueSize = 90,
            labelSize = 24,
        )

        drawStatTileGrid(
            g2 = g2,
            x = 84,
            y = 364,
            width = w - 168,
            tileHeight = 122,
            gap = 16,
            recap = recap,
            valueSize = 44,
            labelSize = 19,
        )

        drawTopSongsCapsuleRow(
            g2 = g2,
            x = 72,
            y = 668,
            width = w - 144,
            capsuleHeight = 282,
            recap = recap,
            coverImages = coverImages,
            headingSize = 22,
        )

        drawFooterSignature(g2, centerX = w / 2, y = h - 34, recap = recap)
    }

    private fun renderWideLayout(
        g2: Graphics2D,
        w: Int,
        h: Int,
        recap: YearlyRecapData,
        coverImages: List<BufferedImage?>,
    ) {
        // Left Column: Brand + Hero + 2x2 Stat Grid
        val leftX = 96
        val leftW = 760
        drawBrandHeaderLeft(g2, x = leftX, topY = 92, recap = recap, titleSize = 62)

        val heroNum = YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueSongs)
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, 128)
        g2.drawString(heroNum, leftX, 344)

        g2.color = COLOR_LIME
        g2.font = Font("SansSerif", Font.BOLD, 30)
        g2.drawString("Lagu Diputar", leftX, 392)

        drawStatTileGrid(
            g2 = g2,
            x = leftX,
            y = 446,
            width = leftW,
            tileHeight = 210,
            gap = 22,
            recap = recap,
            valueSize = 58,
            labelSize = 24,
        )

        // Right Column: Top 5 Songs Vertical Showcase Capsules
        val rightX = 930
        val rightW = w - rightX - 96
        drawTopSongsCapsuleRow(
            g2 = g2,
            x = rightX,
            y = 180,
            width = rightW,
            capsuleHeight = 680,
            recap = recap,
            coverImages = coverImages,
            headingSize = 28,
        )

        // Footer bottom bar
        g2.color = COLOR_FOG
        g2.font = Font("SansSerif", Font.BOLD, 22)
        g2.drawString("Echo Desktop · Recap Tahunan ${recap.year}", leftX, h - 54)
    }

    private fun drawBrandHeader(
        g2: Graphics2D,
        centerX: Int,
        topY: Int,
        recap: YearlyRecapData,
        titleSize: Int,
    ) {
        // 3-bar AcidLime Echo mark
        val eqW = 38
        val eqX = centerX - eqW / 2
        g2.color = COLOR_LIME
        g2.fillRoundRect(eqX, topY + 10, 9, 24, 4, 4)
        g2.fillRoundRect(eqX + 14, topY, 9, 34, 4, 4)
        g2.fillRoundRect(eqX + 28, topY + 6, 9, 28, 4, 4)

        val ownerText = "Echo Desktop"
        g2.color = COLOR_LIME
        g2.font = Font("SansSerif", Font.BOLD, (titleSize * 0.42f).roundToInt().coerceAtLeast(22))
        val fmOwner = g2.fontMetrics
        g2.drawString(ownerText, centerX - fmOwner.stringWidth(ownerText) / 2, topY + 76)

        val headline = "ECHO REPLAY ${recap.year}"
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, titleSize)
        val fmTitle = g2.fontMetrics
        g2.drawString(headline, centerX - fmTitle.stringWidth(headline) / 2, topY + 86 + fmTitle.ascent)
    }

    private fun drawBrandHeaderLeft(
        g2: Graphics2D,
        x: Int,
        topY: Int,
        recap: YearlyRecapData,
        titleSize: Int,
    ) {
        g2.color = COLOR_LIME
        g2.fillRoundRect(x, topY + 8, 9, 22, 4, 4)
        g2.fillRoundRect(x + 14, topY, 9, 30, 4, 4)
        g2.fillRoundRect(x + 28, topY + 5, 9, 25, 4, 4)

        val ownerText = "Echo Desktop"
        g2.font = Font("SansSerif", Font.BOLD, 28)
        g2.drawString(ownerText, x + 52, topY + 28)

        val headline = "ECHO REPLAY ${recap.year}"
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, titleSize)
        val fmTitle = g2.fontMetrics
        g2.drawString(headline, x, topY + 56 + fmTitle.ascent)
    }

    private fun drawCenteredHeroMetric(
        g2: Graphics2D,
        centerX: Int,
        numY: Int,
        value: String,
        label: String,
        valueSize: Int,
        labelSize: Int,
    ) {
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, valueSize)
        val fmVal = g2.fontMetrics
        g2.drawString(value, centerX - fmVal.stringWidth(value) / 2, numY)

        g2.color = COLOR_LIME
        g2.font = Font("SansSerif", Font.BOLD, labelSize)
        val fmLabel = g2.fontMetrics
        g2.drawString(label, centerX - fmLabel.stringWidth(label) / 2, numY + (labelSize * 1.45f).roundToInt())
    }

    private fun drawStatTileGrid(
        g2: Graphics2D,
        x: Int,
        y: Int,
        width: Int,
        tileHeight: Int,
        gap: Int,
        recap: YearlyRecapData,
        valueSize: Int,
        labelSize: Int,
    ) {
        val tileW = (width - gap) / 2
        val totalDurationValue = if (recap.totalHours >= 1) {
            "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalHours)} jam"
        } else {
            "${recap.totalMinutes} mnt"
        }

        val tiles = listOf(
            totalDurationValue to "Total Waktu Dengar",
            "${recap.longestStreakDays} hari" to "Streak Terpanjang",
            YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays) to "Kali Diputar",
            YearlyRecapAggregator.formatIndonesianNumber(recap.uniqueArtists) to "Artis Unik",
        )

        tiles.forEachIndexed { idx, (valStr, lblStr) ->
            val col = idx % 2
            val row = idx / 2
            val tx = x + col * (tileW + gap)
            val ty = y + row * (tileHeight + gap)

            val shape = RoundRectangle2D.Double(tx.toDouble(), ty.toDouble(), tileW.toDouble(), tileHeight.toDouble(), 14.0, 14.0)
            g2.color = COLOR_OBSIDIAN_TILE
            g2.fill(shape)
            g2.color = COLOR_TILE_BORDER
            g2.stroke = BasicStroke(1.5f)
            g2.draw(shape)

            g2.color = COLOR_PAPER
            g2.font = Font("SansSerif", Font.BOLD, valueSize)
            val fmV = g2.fontMetrics
            val valY = ty + (tileHeight * 0.54f).roundToInt()
            g2.drawString(valStr, tx + (tileW - fmV.stringWidth(valStr)) / 2, valY)

            g2.color = COLOR_MIST
            g2.font = Font("SansSerif", Font.PLAIN, labelSize)
            val fmL = g2.fontMetrics
            g2.drawString(lblStr, tx + (tileW - fmL.stringWidth(lblStr)) / 2, valY + (labelSize * 1.4f).roundToInt())
        }
    }

    private fun drawTopSongsCapsuleRow(
        g2: Graphics2D,
        x: Int,
        y: Int,
        width: Int,
        capsuleHeight: Int,
        recap: YearlyRecapData,
        coverImages: List<BufferedImage?>,
        headingSize: Int,
    ) {
        val songs = recap.topSongs.take(5)
        if (songs.isEmpty()) return

        val title = "Lagu Paling Sering Diputar:"
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, headingSize)
        val fmT = g2.fontMetrics
        g2.drawString(title, x + (width - fmT.stringWidth(title)) / 2, y)

        val sub = "% DARI TOTAL WAKTU DENGAR"
        g2.color = COLOR_FOG
        g2.font = Font("SansSerif", Font.BOLD, (headingSize * 0.62f).roundToInt().coerceAtLeast(14))
        val fmSub = g2.fontMetrics
        g2.drawString(sub, x + (width - fmSub.stringWidth(sub)) / 2, y + (headingSize * 1.15f).roundToInt())

        val rowTop = y + (headingSize * 2.0f).roundToInt()
        val count = songs.size.coerceAtLeast(1)
        val gap = 14
        val cardW = (width - gap * (count - 1)) / count
        val pctBarH = 40
        val artH = (capsuleHeight - pctBarH - (headingSize * 2)).coerceAtLeast(140)

        songs.forEachIndexed { idx, song ->
            val cx = x + idx * (cardW + gap)
            val cardShape = RoundRectangle2D.Double(cx.toDouble(), rowTop.toDouble(), cardW.toDouble(), artH.toDouble(), 10.0, 10.0)
            val prevClip = g2.clip
            g2.clip = cardShape

            val cover = coverImages.getOrNull(idx)
            if (cover != null) {
                // Center-crop cover into vertical capsule
                val scale = maxOf(cardW.toDouble() / cover.width.toDouble(), artH.toDouble() / cover.height.toDouble())
                val drawW = (cover.width * scale).roundToInt()
                val drawH = (cover.height * scale).roundToInt()
                val drawX = cx + (cardW - drawW) / 2
                val drawY = rowTop + (artH - drawH) / 2
                g2.drawImage(cover, drawX, drawY, drawW, drawH, null)
            } else {
                g2.color = CAPSULE_ACCENTS[idx % CAPSULE_ACCENTS.size]
                g2.fillRect(cx, rowTop, cardW, artH)
            }

            // Bottom gradient scrim for readable title inside capsule
            g2.paint = GradientPaint(
                cx.toFloat(),
                (rowTop + artH * 0.42f),
                Color(0x08, 0x09, 0x0A, 20),
                cx.toFloat(),
                (rowTop + artH).toFloat(),
                Color(0x08, 0x09, 0x0A, 235),
            )
            g2.fillRect(cx, rowTop, cardW, artH)

            // Rank tag top-left
            g2.color = Color(0x08, 0x09, 0x0A, 210)
            g2.fillRoundRect(cx + 8, rowTop + 8, 42, 26, 6, 6)
            g2.color = COLOR_LIME
            g2.font = Font("SansSerif", Font.BOLD, 16)
            g2.drawString("#${idx + 1}", cx + 16, rowTop + 27)

            // Song title & artist near bottom of artwork
            g2.color = COLOR_PAPER
            g2.font = Font("SansSerif", Font.BOLD, if (cardW > 165) 18 else 15)
            val fmTitle = g2.fontMetrics
            val shortTitle = ellipsize(song.title, fmTitle, cardW - 18)
            g2.drawString(shortTitle, cx + 9, rowTop + artH - 30)

            g2.color = COLOR_MIST
            g2.font = Font("SansSerif", Font.PLAIN, if (cardW > 165) 14 else 12)
            val fmArt = g2.fontMetrics
            val shortArtist = ellipsize(song.artist, fmArt, cardW - 18)
            g2.drawString(shortArtist, cx + 9, rowTop + artH - 11)

            g2.clip = prevClip

            // Crisp border around capsule
            g2.color = Color(0xFF, 0xFF, 0xFF, 32)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(cardShape)

            // Percentage pill directly underneath (Steam Replay style!)
            val pctY = rowTop + artH + 8
            val pctShape = RoundRectangle2D.Double(cx.toDouble(), pctY.toDouble(), cardW.toDouble(), pctBarH.toDouble(), 6.0, 6.0)
            g2.color = if (idx == 0) COLOR_LIME else COLOR_CARBON
            g2.fill(pctShape)
            if (idx != 0) {
                g2.color = COLOR_TILE_BORDER
                g2.draw(pctShape)
            }

            val pctText = if (song.sharePct >= 1f || song.sharePct == 0f) {
                "${song.sharePct.roundToInt()}%"
            } else {
                "<1%"
            }
            g2.color = if (idx == 0) COLOR_VOID else COLOR_PAPER
            g2.font = Font("SansSerif", Font.BOLD, 20)
            val fmPct = g2.fontMetrics
            g2.drawString(pctText, cx + (cardW - fmPct.stringWidth(pctText)) / 2, pctY + 27)
        }
    }

    private fun drawFooterSignature(
        g2: Graphics2D,
        centerX: Int,
        y: Int,
        recap: YearlyRecapData,
    ) {
        val label = "ECHO DESKTOP · REKAP MUSIK ${recap.year}"
        g2.color = COLOR_FOG
        g2.font = Font("SansSerif", Font.BOLD, 20)
        val fm = g2.fontMetrics
        g2.drawString(label, centerX - fm.stringWidth(label) / 2, y)
    }

    private fun ellipsize(text: String, fm: FontMetrics, maxWidth: Int): String {
        if (fm.stringWidth(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && fm.stringWidth(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }
}
