package com.metrolist.desktop.recap

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Aggregates raw [ListeningPlayEvent] records into a [YearlyRecapData] snapshot.
 */
object YearlyRecapAggregator {

    val MONTH_LABELS_ID = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    private val artistSplitRegex = Regex(
        """\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bx\b|/)\s*""",
        RegexOption.IGNORE_CASE,
    )

    private enum class TimeBucket {
        MORNING,
        AFTERNOON,
        EVENING,
        NIGHT,
    }

    fun aggregate(
        year: Int,
        events: List<ListeningPlayEvent>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): YearlyRecapData {
        val yearEvents = events
            .asSequence()
            .filter { it.listenedMs > 0L }
            .map { event ->
                val zdt = Instant.ofEpochMilli(event.playedAtEpochMs).atZone(zoneId)
                event to zdt
            }
            .filter { (_, zdt) -> zdt.year == year }
            .toList()

        if (yearEvents.isEmpty()) {
            return YearlyRecapData(
                year = year,
                isSampleData = false,
                totalListenedMs = 0L,
                totalMinutes = 0,
                totalHours = 0,
                totalPlays = 0,
                uniqueSongs = 0,
                uniqueArtists = 0,
                activeDays = 0,
                longestDayLabel = "—",
                longestStreakDays = 0,
                persona = ListeningPersona(
                    headline = "Siap Mengisi Tahun.",
                    description = "Putar lagu pertamamu di Echo untuk melihat ritme dan cerita musikmu tahun ini.",
                    dominantPercentage = 0,
                ),
                monthlyStats = MONTH_LABELS_ID.mapIndexed { idx, label ->
                    MonthListeningStat(
                        monthIndex = idx,
                        shortLabel = label,
                        listenedMs = 0L,
                        hours = 0,
                        displayValue = "0j",
                        isPeak = false,
                        isSecondaryHigh = false,
                    )
                },
                peakMonthIndex = -1,
                topSongs = emptyList(),
                topArtists = emptyList(),
            )
        }

        val totalListenedMs = yearEvents.sumOf { it.first.listenedMs }
        val totalMinutes = (totalListenedMs / 60_000L).toInt()
        val totalHours = (totalListenedMs / 3_600_000.0).roundToInt()
        val totalPlays = yearEvents.size

        val dayTotals = mutableMapOf<LocalDate, Long>()
        val monthTotals = LongArray(12)
        val bucketCounts = mutableMapOf<TimeBucket, Int>()

        class SongAccumulator(
            val songId: String,
            var title: String,
            var artist: String,
            var thumbnailUrl: String?,
            var durationMs: Long = 0L,
            var playCount: Int = 0,
            var totalMs: Long = 0L,
        )

        class ArtistAccumulator(
            var playCount: Int = 0,
            var totalMs: Long = 0L,
            val songKeys: MutableSet<String> = mutableSetOf(),
            val nameCounts: MutableMap<String, Int> = mutableMapOf(),
            var bestThumbSongPlayCount: Int = -1,
            var bestThumbUrl: String? = null,
        )

        val songMap = LinkedHashMap<String, SongAccumulator>()
        val artistMap = LinkedHashMap<String, ArtistAccumulator>()

        for ((event, zdt) in yearEvents) {
            val localDate = zdt.toLocalDate()
            dayTotals[localDate] = (dayTotals[localDate] ?: 0L) + event.listenedMs

            val monthIdx = (zdt.monthValue - 1).coerceIn(0, 11)
            monthTotals[monthIdx] += event.listenedMs

            val bucket = when (zdt.hour) {
                in 5..10 -> TimeBucket.MORNING
                in 11..16 -> TimeBucket.AFTERNOON
                in 17..20 -> TimeBucket.EVENING
                else -> TimeBucket.NIGHT
            }
            bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1

            val songKey = event.songId.trim().ifBlank {
                "${event.title.trim().lowercase()}|${event.artist.trim().lowercase()}"
            }
            val songAcc = songMap.getOrPut(songKey) {
                SongAccumulator(
                    songId = event.songId.ifBlank { songKey },
                    title = event.title.ifBlank { "Tanpa Judul" },
                    artist = event.artist.ifBlank { "Artis Tidak Diketahui" },
                    thumbnailUrl = event.thumbnailUrl?.takeIf { it.isNotBlank() },
                    durationMs = event.durationMs.coerceAtLeast(0L),
                )
            }
            songAcc.playCount += 1
            songAcc.totalMs += event.listenedMs
            if (!event.thumbnailUrl.isNullOrBlank()) {
                songAcc.thumbnailUrl = event.thumbnailUrl
            }
            if (event.durationMs > 0L) {
                songAcc.durationMs = event.durationMs
            }

            val primaryArtist = extractPrimaryArtist(event.artist)
            val artistKey = primaryArtist.lowercase()
            val artistAcc = artistMap.getOrPut(artistKey) { ArtistAccumulator() }
            artistAcc.playCount += 1
            artistAcc.totalMs += event.listenedMs
            artistAcc.songKeys.add(songKey)
            artistAcc.nameCounts[primaryArtist] = (artistAcc.nameCounts[primaryArtist] ?: 0) + 1
            val thumbCandidate = event.thumbnailUrl?.takeIf { it.isNotBlank() }
            if (thumbCandidate != null && songAcc.playCount >= artistAcc.bestThumbSongPlayCount) {
                artistAcc.bestThumbSongPlayCount = songAcc.playCount
                artistAcc.bestThumbUrl = thumbCandidate
            }
        }

        val activeDays = dayTotals.size
        val longestDayEntry = dayTotals.entries.maxWithOrNull(
            compareBy<Map.Entry<LocalDate, Long>> { it.value }.thenBy { it.key },
        )
        val longestDayLabel = if (longestDayEntry != null) {
            val d = longestDayEntry.key
            val monLabel = MONTH_LABELS_ID[(d.monthValue - 1).coerceIn(0, 11)]
            val durationStr = formatCompactDuration(longestDayEntry.value)
            "${d.dayOfMonth} $monLabel · $durationStr"
        } else {
            "—"
        }

        val longestStreakDays = computeLongestStreak(dayTotals.keys)

        val maxMonthMs = monthTotals.maxOrNull() ?: 0L
        val peakMonthIndex = if (maxMonthMs > 0L) {
            monthTotals.indexOfFirst { it == maxMonthMs }
        } else {
            -1
        }
        val monthlyStats = MONTH_LABELS_ID.mapIndexed { idx, label ->
            val ms = monthTotals[idx]
            val hours = (ms / 3_600_000.0).roundToInt()
            val minutes = (ms / 60_000.0).roundToInt()
            val displayValue = when {
                ms <= 0L -> "0j"
                hours >= 1 -> "${hours}j"
                minutes >= 1 -> "${minutes}m"
                else -> "<1m"
            }
            val isPeak = idx == peakMonthIndex
            val ratio = if (maxMonthMs > 0L) ms.toFloat() / maxMonthMs.toFloat() else 0f
            MonthListeningStat(
                monthIndex = idx,
                shortLabel = label,
                listenedMs = ms,
                hours = hours,
                displayValue = displayValue,
                isPeak = isPeak,
                isSecondaryHigh = !isPeak && ms > 0L && ratio >= 0.62f,
            )
        }

        val dominantEntry = bucketCounts.entries.maxByOrNull { it.value }
        val dominantPct = if (dominantEntry != null && totalPlays > 0) {
            ((dominantEntry.value.toDouble() / totalPlays.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)
        } else {
            0
        }
        val persona = when (dominantEntry?.key ?: TimeBucket.NIGHT) {
            TimeBucket.NIGHT -> ListeningPersona(
                headline = "Penjaga Larut Malam.",
                description = "$dominantPct% lagumu diputar saat dunia mulai sepi antara pukul 21:00 sampai dini hari. Senang bisa menemani jam-jam tenangmu.",
                dominantPercentage = dominantPct,
            )
            TimeBucket.MORNING -> ListeningPersona(
                headline = "Penyambut Pagi.",
                description = "$dominantPct% lagumu mengalun antara pukul 05:00 sampai 11:00. Musik jadi cara favoritmu menyalakan semangat pagi.",
                dominantPercentage = dominantPct,
            )
            TimeBucket.AFTERNOON -> ListeningPersona(
                headline = "Teman Produktif Siang.",
                description = "$dominantPct% lagumu diputar di jam sibuk pukul 11:00 sampai 17:00. Terima kasih sudah mengajak Echo menemani fokusmu.",
                dominantPercentage = dominantPct,
            )
            TimeBucket.EVENING -> ListeningPersona(
                headline = "Penikmat Senja.",
                description = "$dominantPct% lagumu mengisi sore menuju malam antara pukul 17:00 sampai 21:00. Waktu terbaikmu untuk melepas penat.",
                dominantPercentage = dominantPct,
            )
        }

        val topSongs = songMap.values
            .sortedWith(
                compareByDescending<SongAccumulator> { it.playCount }
                    .thenByDescending { it.totalMs }
                    .thenBy { it.title.lowercase() },
            )
            .take(5)
            .mapIndexed { idx, acc ->
                RecapSongStat(
                    rank = idx + 1,
                    songId = acc.songId,
                    title = acc.title,
                    artist = acc.artist,
                    playCount = acc.playCount,
                    totalListenedMs = acc.totalMs,
                    thumbnailUrl = acc.thumbnailUrl,
                    durationMs = acc.durationMs,
                )
            }

        val topArtists = artistMap.values
            .sortedWith(
                compareByDescending<ArtistAccumulator> { it.playCount }
                    .thenByDescending { it.totalMs }
                    .thenByDescending { it.songKeys.size },
            )
            .take(5)
            .mapIndexed { idx, acc ->
                val displayName = acc.nameCounts.maxByOrNull { it.value }?.key ?: "Artis Tidak Diketahui"
                RecapArtistStat(
                    rank = idx + 1,
                    name = displayName,
                    playCount = acc.playCount,
                    totalListenedMs = acc.totalMs,
                    uniqueTrackCount = acc.songKeys.size,
                    photoUrl = acc.bestThumbUrl,
                )
            }

        return YearlyRecapData(
            year = year,
            isSampleData = false,
            totalListenedMs = totalListenedMs,
            totalMinutes = totalMinutes,
            totalHours = totalHours,
            totalPlays = totalPlays,
            uniqueSongs = songMap.size,
            uniqueArtists = artistMap.size,
            activeDays = activeDays,
            longestDayLabel = longestDayLabel,
            longestStreakDays = longestStreakDays,
            persona = persona,
            monthlyStats = monthlyStats,
            peakMonthIndex = peakMonthIndex,
            topSongs = topSongs,
            topArtists = topArtists,
        )
    }

    fun extractPrimaryArtist(rawArtist: String): String {
        var cleaned = rawArtist.trim()
        if (cleaned.endsWith(" - Topic", ignoreCase = true)) {
            cleaned = cleaned.substring(0, cleaned.length - 8).trim()
        }
        val firstPart = artistSplitRegex.split(cleaned, limit = 2)
            .firstOrNull()
            ?.trim()
            .orEmpty()
        return firstPart.ifBlank { cleaned.ifBlank { "Artis Tidak Diketahui" } }
    }

    fun formatIndonesianNumber(value: Int): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))
        return formatter.format(value)
    }

    fun formatHoursMinutes(ms: Long, shortMinuteSuffix: Boolean = false): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        val minWord = if (shortMinuteSuffix) "mnt" else "menit"
        return when {
            hours > 0L && minutes > 0L -> "$hours jam $minutes $minWord"
            hours > 0L -> "$hours jam"
            totalMinutes > 0L -> "$totalMinutes $minWord"
            else -> "0 $minWord"
        }
    }

    private fun formatCompactDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}j ${minutes}m"
            hours > 0L -> "${hours}j"
            else -> "${totalMinutes}m"
        }
    }

    private fun computeLongestStreak(dates: Set<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        val sorted = dates.sorted()
        var best = 1
        var current = 1
        for (i in 1 until sorted.size) {
            if (sorted[i - 1].plusDays(1) == sorted[i]) {
                current += 1
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }
}

/**
 * Sample 8-slide dataset matching the approved visual preview so users with zero recorded plays
 * can immediately explore and test Echo Recap right away.
 */
object RecapSampleData {
    fun createSample(year: Int = LocalDate.now().year): YearlyRecapData {
        val monthlyHours = listOf(9, 11, 8, 13, 10, 12, 9, 14, 11, 16, 22, 13)
        val monthlyStats = YearlyRecapAggregator.MONTH_LABELS_ID.mapIndexed { idx, label ->
            val h = monthlyHours[idx]
            val ms = h * 3_600_000L
            MonthListeningStat(
                monthIndex = idx,
                shortLabel = label,
                listenedMs = ms,
                hours = h,
                displayValue = "${h}j",
                isPeak = idx == 10,
                isSecondaryHigh = idx == 7 || idx == 9,
            )
        }
        return YearlyRecapData(
            year = year,
            isSampleData = true,
            totalListenedMs = 8904L * 60_000L,
            totalMinutes = 8904,
            totalHours = 148,
            totalPlays = 2340,
            uniqueSongs = 312,
            uniqueArtists = 64,
            activeDays = 186,
            longestDayLabel = "14 Nov · 6j 12m",
            longestStreakDays = 21,
            persona = ListeningPersona(
                headline = "Penjaga Larut Malam.",
                description = "41% lagumu diputar saat dunia mulai sepi antara pukul 21:00 sampai tengah malam. Senang bisa menemani jam-jam tenangmu.",
                dominantPercentage = 41,
            ),
            monthlyStats = monthlyStats,
            peakMonthIndex = 10,
            topSongs = listOf(
                RecapSongStat(1, "sample_1", "Cincin", "Hindia", 94, 94L * 215_000L),
                RecapSongStat(2, "sample_2", "Backburner", "NIKI", 78, 78L * 235_000L),
                RecapSongStat(3, "sample_3", "Nina", ".Feast", 65, 65L * 245_000L),
                RecapSongStat(4, "sample_4", "Secukupnya", "Hindia", 59, 59L * 205_000L),
                RecapSongStat(5, "sample_5", "Night Dancer", "imase", 51, 51L * 210_000L),
            ),
            topArtists = listOf(
                RecapArtistStat(1, "Hindia", 342, (26L * 60L + 50L) * 60_000L, 19),
                RecapArtistStat(2, "NIKI", 218, (15L * 60L + 40L) * 60_000L, 14),
                RecapArtistStat(3, ".Feast", 184, (13L * 60L + 12L) * 60_000L, 12),
                RecapArtistStat(4, "YOASOBI", 162, (11L * 60L + 20L) * 60_000L, 15),
                RecapArtistStat(5, "Reality Club", 129, (9L * 60L + 45L) * 60_000L, 11),
            ),
        )
    }
}
