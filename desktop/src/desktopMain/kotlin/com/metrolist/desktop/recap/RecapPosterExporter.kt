package com.metrolist.desktop.recap

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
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

/**
 * Exports Slide 8 ("Poster Ringkasan Akhir") as a crisp 1080x1920 PNG poster via Java2D.
 */
object RecapPosterExporter {

    private const val WIDTH = 1080
    private const val HEIGHT = 1920

    private val COLOR_VOID = Color(0x08, 0x09, 0x0A)
    private val COLOR_CARBON = Color(0x0F, 0x10, 0x11)
    private val COLOR_BORDER = Color(0x23, 0x25, 0x2A)
    private val COLOR_PAPER = Color(0xFF, 0xFF, 0xFF)
    private val COLOR_MIST = Color(0xD0, 0xD6, 0xE0)
    private val COLOR_FOG = Color(0x9A, 0xA0, 0xAA)
    private val COLOR_ASH = Color(0x62, 0x66, 0x6D)
    private val COLOR_LIME = Color(0xE4, 0xF2, 0x22)
    private val COLOR_VINYL = Color(0x0A, 0x0A, 0x0B)
    private val COLOR_GROOVE_1 = Color(0x2D, 0x2D, 0x32)
    private val COLOR_GROOVE_2 = Color(0x1B, 0x1B, 0x1F)

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
    }

    fun defaultPicturesDir(): File {
        val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: "."
        val pictures = File(home, "Pictures")
        if (pictures.exists() || pictures.mkdirs()) {
            return pictures
        }
        return File(home)
    }

    suspend fun exportPosterPng(
        recap: YearlyRecapData,
        outputDir: File = defaultPicturesDir(),
        resolvedTopSongThumbUrl: String? = null,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            outputDir.mkdirs()
            val suffix = if (recap.isSampleData) "-contoh" else ""
            val targetFile = File(outputDir, "Echo-Recap-${recap.year}$suffix.png")

            val thumbUrl = resolvedTopSongThumbUrl ?: recap.topSongs.firstOrNull()?.thumbnailUrl
            val coverImage = fetchCoverImage(thumbUrl)

            val canvas = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB)
            val g2 = canvas.createGraphics()
            try {
                renderPoster(g2, recap, coverImage)
            } finally {
                g2.dispose()
            }

            ImageIO.write(canvas, "png", targetFile)
            targetFile
        }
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

    private fun renderPoster(g2: Graphics2D, recap: YearlyRecapData, coverImage: BufferedImage?) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)

        // 1. Full Void canvas
        g2.color = COLOR_VOID
        g2.fillRect(0, 0, WIDTH, HEIGHT)

        // 2. Carbon editorial card
        val cardShape = RoundRectangle2D.Double(72.0, 88.0, 936.0, 1744.0, 48.0, 48.0)
        g2.color = COLOR_CARBON
        g2.fill(cardShape)
        g2.color = COLOR_BORDER
        g2.stroke = BasicStroke(2f)
        g2.draw(cardShape)

        // 3. Top Header: Echo 3-bar equalizer + Echo Recap <Year>
        val eqX = 144
        val eqY = 154
        g2.color = COLOR_LIME
        g2.fillRoundRect(eqX, eqY + 12, 8, 24, 4, 4)
        g2.fillRoundRect(eqX + 14, eqY, 8, 36, 4, 4)
        g2.fillRoundRect(eqX + 28, eqY + 7, 8, 29, 4, 4)

        g2.color = COLOR_MIST
        g2.font = Font("SansSerif", Font.BOLD, 28)
        g2.drawString("Echo Recap ${recap.year}", eqX + 54, eqY + 28)

        if (recap.isSampleData) {
            val tag = "CONTOH"
            g2.font = Font("SansSerif", Font.BOLD, 20)
            val fmTag = g2.fontMetrics
            val tagW = fmTag.stringWidth(tag) + 28
            g2.color = COLOR_BORDER
            g2.fillRoundRect(936 - tagW, eqY + 2, tagW, 36, 18, 18)
            g2.color = COLOR_LIME
            g2.drawString(tag, 936 - tagW + 14, eqY + 27)
        }

        // 4. Mini vinyl record centered with top #1 cover
        val vinylCenterX = WIDTH / 2.0
        val vinylCenterY = 396.0
        val vinylRadius = 122.0

        g2.color = COLOR_VINYL
        g2.fill(Ellipse2D.Double(vinylCenterX - vinylRadius, vinylCenterY - vinylRadius, vinylRadius * 2, vinylRadius * 2))
        g2.color = COLOR_GROOVE_1
        g2.stroke = BasicStroke(2.2f)
        g2.draw(Ellipse2D.Double(vinylCenterX - vinylRadius, vinylCenterY - vinylRadius, vinylRadius * 2, vinylRadius * 2))

        for (r in listOf(108.0, 94.0, 80.0, 68.0)) {
            g2.color = COLOR_GROOVE_2
            g2.stroke = BasicStroke(1.4f)
            g2.draw(Ellipse2D.Double(vinylCenterX - r, vinylCenterY - r, r * 2, r * 2))
        }

        val labelRadius = 56.0
        val labelBounds = Ellipse2D.Double(
            vinylCenterX - labelRadius,
            vinylCenterY - labelRadius,
            labelRadius * 2,
            labelRadius * 2,
        )
        val prevClip = g2.clip
        g2.clip = labelBounds
        if (coverImage != null) {
            g2.drawImage(
                coverImage,
                (vinylCenterX - labelRadius).toInt(),
                (vinylCenterY - labelRadius).toInt(),
                (labelRadius * 2).toInt(),
                (labelRadius * 2).toInt(),
                null,
            )
        } else {
            g2.color = COLOR_LIME
            g2.fill(labelBounds)
            val initial = recap.topSongs.firstOrNull()?.title?.firstOrNull()?.uppercaseChar()?.toString() ?: "E"
            g2.color = COLOR_VOID
            g2.font = Font("SansSerif", Font.BOLD, 44)
            val fmInit = g2.fontMetrics
            g2.drawString(
                initial,
                (vinylCenterX - fmInit.stringWidth(initial) / 2.0).toInt(),
                (vinylCenterY + fmInit.ascent / 2.6).toInt(),
            )
        }
        g2.clip = prevClip

        // Spindle hole
        val spindleR = 9.0
        g2.color = COLOR_VOID
        g2.fill(Ellipse2D.Double(vinylCenterX - spindleR, vinylCenterY - spindleR, spindleR * 2, spindleR * 2))
        g2.color = COLOR_PAPER
        g2.stroke = BasicStroke(2f)
        g2.draw(Ellipse2D.Double(vinylCenterX - spindleR, vinylCenterY - spindleR, spindleR * 2, spindleR * 2))

        // 5. Giant Hero Total Minutes
        val minutesText = YearlyRecapAggregator.formatIndonesianNumber(recap.totalMinutes)
        g2.color = COLOR_LIME
        g2.font = Font("SansSerif", Font.BOLD, 128)
        val fmHero = g2.fontMetrics
        g2.drawString(minutesText, (WIDTH - fmHero.stringWidth(minutesText)) / 2, 668)

        val subtitleText = "menit bersama Echo di ${recap.year}"
        g2.color = COLOR_PAPER
        g2.font = Font("SansSerif", Font.BOLD, 34)
        val fmSub = g2.fontMetrics
        g2.drawString(subtitleText, (WIDTH - fmSub.stringWidth(subtitleText)) / 2, 728)

        val metaText = "${YearlyRecapAggregator.formatIndonesianNumber(recap.totalPlays)} kali diputar · ${recap.activeDays} hari aktif"
        g2.color = COLOR_FOG
        g2.font = Font("SansSerif", Font.PLAIN, 25)
        val fmMeta = g2.fontMetrics
        g2.drawString(metaText, (WIDTH - fmMeta.stringWidth(metaText)) / 2, 774)

        // Subtle horizontal divider above columns
        g2.color = COLOR_BORDER
        g2.stroke = BasicStroke(1.5f)
        g2.drawLine(144, 838, 936, 838)

        // 6. Two-Column Top 5 Songs & Top 5 Artists
        val leftX = 144
        val rightX = 564
        val colWidth = 372
        val headerY = 910

        g2.color = COLOR_LIME
        g2.font = Font("SansSerif", Font.BOLD, 26)
        g2.drawString("Lagu Teratas", leftX, headerY)
        g2.drawString("Artis Teratas", rightX, headerY)

        val itemFontBold = Font("SansSerif", Font.BOLD, 30)
        val itemFontNormal = Font("SansSerif", Font.PLAIN, 28)
        val itemMetaFont = Font("SansSerif", Font.PLAIN, 22)

        for (i in 0 until 5) {
            val rowY = 986 + i * 96
            val song = recap.topSongs.getOrNull(i)
            if (song != null) {
                g2.color = if (i == 0) COLOR_PAPER else COLOR_MIST
                g2.font = if (i == 0) itemFontBold else itemFontNormal
                val fmSong = g2.fontMetrics
                val titleLine = ellipsize("${i + 1}. ${song.title}", fmSong, colWidth)
                g2.drawString(titleLine, leftX, rowY)

                g2.color = COLOR_ASH
                g2.font = itemMetaFont
                val fmSongSub = g2.fontMetrics
                val subLine = ellipsize("    ${song.artist} · ${song.playCount}x", fmSongSub, colWidth)
                g2.drawString(subLine, leftX, rowY + 30)
            }

            val artist = recap.topArtists.getOrNull(i)
            if (artist != null) {
                g2.color = if (i == 0) COLOR_PAPER else COLOR_MIST
                g2.font = if (i == 0) itemFontBold else itemFontNormal
                val fmArt = g2.fontMetrics
                val artLine = ellipsize("${i + 1}. ${artist.name}", fmArt, colWidth)
                g2.drawString(artLine, rightX, rowY)

                g2.color = COLOR_ASH
                g2.font = itemMetaFont
                val fmArtSub = g2.fontMetrics
                val artSub = ellipsize("    ${artist.playCount} putar", fmArtSub, colWidth)
                g2.drawString(artSub, rightX, rowY + 30)
            }
        }

        // 7. Bottom appreciation closing message
        g2.color = COLOR_BORDER
        g2.stroke = BasicStroke(1.5f)
        g2.drawLine(144, 1500, 936, 1500)

        val closingCopy = "Terima kasih sudah tumbuh dan melewati ${recap.year} bersama Echo. Sampai jumpa di nada-nada baru tahun depan."
        g2.color = COLOR_FOG
        g2.font = Font("SansSerif", Font.PLAIN, 28)
        drawWrappedText(g2, closingCopy, 144, 1574, 792, 42)

        g2.color = COLOR_ASH
        g2.font = Font("SansSerif", Font.BOLD, 22)
        g2.drawString("Echo Desktop", 144, 1762)
    }

    private fun ellipsize(text: String, fm: FontMetrics, maxWidth: Int): String {
        if (fm.stringWidth(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && fm.stringWidth(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }

    private fun drawWrappedText(
        g2: Graphics2D,
        text: String,
        x: Int,
        startY: Int,
        maxWidth: Int,
        lineHeight: Int,
    ) {
        val fm = g2.fontMetrics
        val words = text.split(" ")
        val line = StringBuilder()
        var y = startY
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (fm.stringWidth(candidate) <= maxWidth) {
                line.clear()
                line.append(candidate)
            } else {
                g2.drawString(line.toString(), x, y)
                y += lineHeight
                line.clear()
                line.append(word)
            }
        }
        if (line.isNotEmpty()) {
            g2.drawString(line.toString(), x, y)
        }
    }
}
