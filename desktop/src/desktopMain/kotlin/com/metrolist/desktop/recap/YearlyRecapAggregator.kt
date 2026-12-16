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

    val MONTH_FULL_LABELS_ID = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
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

    private data class StreakRange(
        val days: Int,
        val startDate: LocalDate?,
        val endDate: LocalDate?,
    )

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
                playPatternSlices = buildEmptyPlayPatterns(),
            )
        }

        val totalListenedMs = yearEvents.sumOf { it.first.listenedMs }
        val totalMinutes = (totalListenedMs / 60_000L).toInt()
        val totalHours = (totalListenedMs / 3_600_000.0).roundToInt()
        val totalPlays = yearEvents.size

        val dayTotals = mutableMapOf<LocalDate, Long>()
        val monthTotals = LongArray(12)
        val bucketCounts = mutableMapOf<TimeBucket, Int>()
        val monthSongTotals = Array(12) { LinkedHashMap<String, Long>() }

        class SongAccumulator(
            val songId: String,
            var title: String,
            var artist: String,
            var thumbnailUrl: String?,
            var durationMs: Long = 0L,
            var playCount: Int = 0,
            var totalMs: Long = 0L,
            val monthlyMs: LongArray = LongArray(12),
            val activeDates: MutableSet<LocalDate> = mutableSetOf(),
            var firstPlayedMonthIndex: Int = 12,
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
            songAcc.monthlyMs[monthIdx] += event.listenedMs
            songAcc.activeDates.add(localDate)
            if (monthIdx < songAcc.firstPlayedMonthIndex) {
                songAcc.firstPlayedMonthIndex = monthIdx
            }
            if (!event.thumbnailUrl.isNullOrBlank()) {
                songAcc.thumbnailUrl = event.thumbnailUrl
            }
            if (event.durationMs > 0L) {
                songAcc.durationMs = event.durationMs
            }

            monthSongTotals[monthIdx][songKey] = (monthSongTotals[monthIdx][songKey] ?: 0L) + event.listenedMs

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

        val streakRange = computeLongestStreakRange(dayTotals.keys)
        val longestStreakDays = streakRange.days

        // Rank all songs so top songs get deterministic color slots across charts
        val sortedSongEntries = songMap.entries.sortedWith(
            compareByDescending<Map.Entry<String, SongAccumulator>> { it.value.playCount }
                .thenByDescending { it.value.totalMs }
                .thenBy { it.value.title.lowercase() },
        )

        val keyToColorSlot = HashMap<String, Int>()
        val rankedAllSongs = sortedSongEntries.mapIndexed { idx, (songKey, acc) ->
            val colorSlot = if (idx < 8) idx else -1
            if (colorSlot >= 0) keyToColorSlot[songKey] = colorSlot
            val sharePct = if (totalListenedMs > 0L) {
                ((acc.totalMs.toDouble() / totalListenedMs.toDouble()) * 100.0).toFloat()
            } else {
                0f
            }
            RecapSongStat(
                rank = idx + 1,
                songId = acc.songId,
                title = acc.title,
                artist = acc.artist,
                playCount = acc.playCount,
                totalListenedMs = acc.totalMs,
                thumbnailUrl = acc.thumbnailUrl,
                durationMs = acc.durationMs,
                sharePct = sharePct,
                monthlyMs = acc.monthlyMs.toList(),
                firstPlayedMonthIndex = if (acc.firstPlayedMonthIndex in 0..11) acc.firstPlayedMonthIndex else -1,
                longestStreakDays = computeLongestStreakRange(acc.activeDates).days,
                colorSlotIndex = colorSlot,
            )
        }

        val keyToSongStat = sortedSongEntries.indices.associate { idx ->
            sortedSongEntries[idx].key to rankedAllSongs[idx]
        }

        val topSongs = rankedAllSongs.take(5)
        val allSongs = rankedAllSongs.take(24)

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
            val shareOfYear = if (totalListenedMs > 0L) {
                ((ms.toDouble() / totalListenedMs.toDouble()) * 100.0).toFloat()
            } else {
                0f
            }
            val songSlices = if (ms > 0L) {
                buildMonthSlices(
                    monthTotalMs = ms,
                    songTotals = monthSongTotals[idx],
                    keyToSongStat = keyToSongStat,
                    keyToColorSlot = keyToColorSlot,
                )
            } else {
                emptyList()
            }
            MonthListeningStat(
                monthIndex = idx,
                shortLabel = label,
                listenedMs = ms,
                hours = hours,
                displayValue = displayValue,
                isPeak = isPeak,
                isSecondaryHigh = !isPeak && ms > 0L && ratio >= 0.62f,
                shareOfYearPct = shareOfYear,
                songSlices = songSlices,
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

        val timeOfDay = TimeOfDayDistribution(
            morningPct = pctOf(bucketCounts[TimeBucket.MORNING] ?: 0, totalPlays),
            afternoonPct = pctOf(bucketCounts[TimeBucket.AFTERNOON] ?: 0, totalPlays),
            eveningPct = pctOf(bucketCounts[TimeBucket.EVENING] ?: 0, totalPlays),
            nightPct = pctOf(bucketCounts[TimeBucket.NIGHT] ?: 0, totalPlays),
        )

        val playPatternSlices = computePlayPatternSlices(rankedAllSongs, totalListenedMs)

        val streakSpotlight = buildStreakSpotlight(
            streakRange = streakRange,
            yearEvents = yearEvents,
            keyToSongStat = keyToSongStat,
        )

        val timelineMonths = (0 until 12).mapNotNull { monthIdx ->
            val monthMs = monthTotals[monthIdx]
            if (monthMs <= 0L) return@mapNotNull null
            val entries = monthSongTotals[monthIdx].entries
                .sortedByDescending { it.value }
                .take(6)
                .mapNotNull { (key, songMonthMs) ->
                    val stat = keyToSongStat[key] ?: return@mapNotNull null
                    TimelineSongEntry(
                        song = stat,
                        monthListenedMs = songMonthMs,
                        shareOfMonthPct = ((songMonthMs.toDouble() / monthMs.toDouble()) * 100.0).toFloat(),
                        isFirstPlayedThisYear = stat.firstPlayedMonthIndex == monthIdx,
                    )
                }
            if (entries.isEmpty()) return@mapNotNull null
            TimelineMonthGroup(
                monthIndex = monthIdx,
                shortLabel = MONTH_LABELS_ID[monthIdx],
                fullLabel = MONTH_FULL_LABELS_ID[monthIdx],
                entries = entries,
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

        val firstActiveIdx = monthTotals.indexOfFirst { it > 0L }
        val firstActiveLabel = if (firstActiveIdx in 0..11) MONTH_FULL_LABELS_ID[firstActiveIdx] else "—"
        val avgMinutesPerDay = if (activeDays > 0) (totalMinutes.toFloat() / activeDays.toFloat()).roundToInt() else 0

        return YearlyRecapData(
            year = year,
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
            allSongs = allSongs,
            playPatternSlices = playPatternSlices,
            timeOfDay = timeOfDay,
            streakSpotlight = streakSpotlight,
            timelineMonths = timelineMonths,
            avgMinutesPerActiveDay = avgMinutesPerDay,
            firstActiveMonthLabel = firstActiveLabel,
        )
    }

    private fun buildMonthSlices(
        monthTotalMs: Long,
        songTotals: Map<String, Long>,
        keyToSongStat: Map<String, RecapSongStat>,
        keyToColorSlot: Map<String, Int>,
    ): List<MonthSongSlice> {
        if (monthTotalMs <= 0L || songTotals.isEmpty()) return emptyList()
        val sorted = songTotals.entries.sortedByDescending { it.value }
        val primaryEntries = sorted.take(4)
        val slices = primaryEntries.mapNotNull { (key, ms) ->
            val stat = keyToSongStat[key] ?: return@mapNotNull null
            MonthSongSlice(
                songId = stat.songId,
                title = stat.title,
                artist = stat.artist,
                thumbnailUrl = stat.thumbnailUrl,
                listenedMs = ms,
                shareOfMonthPct = ((ms.toDouble() / monthTotalMs.toDouble()) * 100.0).toFloat(),
                colorSlotIndex = keyToColorSlot[key] ?: 6,
            )
        }.toMutableList()

        val coveredMs = primaryEntries.sumOf { it.value }
        val remainderMs = (monthTotalMs - coveredMs).coerceAtLeast(0L)
        if (remainderMs > 0L) {
            slices.add(
                MonthSongSlice(
                    songId = "others",
                    title = "Lagu lainnya",
                    artist = "${(sorted.size - primaryEntries.size).coerceAtLeast(1)} lagu lain",
                    thumbnailUrl = null,
                    listenedMs = remainderMs,
                    shareOfMonthPct = ((remainderMs.toDouble() / monthTotalMs.toDouble()) * 100.0).toFloat(),
                    colorSlotIndex = -1,
                ),
            )
        }
        return slices
    }

    private fun computePlayPatternSlices(
        songs: List<RecapSongStat>,
        totalListenedMs: Long,
    ): List<PlayPatternSlice> {
        if (songs.isEmpty() || totalListenedMs <= 0L) return buildEmptyPlayPatterns()

        val coreSongs = songs.filter { it.playCount >= 3 }
        val regularSongs = songs.filter { it.playCount == 2 }
        val exploreSongs = songs.filter { it.playCount <= 1 }

        fun makeSlice(
            key: String,
            label: String,
            descPrefix: String,
            bucket: List<RecapSongStat>,
        ): PlayPatternSlice {
            val ms = bucket.sumOf { it.totalListenedMs }
            val plays = bucket.sumOf { it.playCount }
            val pct = ((ms.toDouble() / totalListenedMs.toDouble()) * 100.0).toFloat()
            val topInBucket = bucket.firstOrNull()
            return PlayPatternSlice(
                key = key,
                label = label,
                description = "$descPrefix (${bucket.size} lagu menyumbang ${formatHoursMinutes(ms, shortMinuteSuffix = true)}).",
                secondaryTitle = "${bucket.size} lagu · ${formatIndonesianNumber(plays)} putar",
                secondaryDetail = if (topInBucket != null) {
                    "Paling menonjol: ${topInBucket.title} — ${topInBucket.artist}"
                } else {
                    "Belum ada lagu di kategori ini tahun ini"
                },
                songCount = bucket.size,
                playCount = plays,
                totalListenedMs = ms,
                sharePct = pct,
                highlightSongTitle = topInBucket?.title,
            )
        }

        return listOf(
            makeSlice(
                key = "core",
                label = "Lagu Andalan",
                descPrefix = "Porsi waktu dari lagu yang paling sering kamu ulang (3× atau lebih)",
                bucket = coreSongs,
            ),
            makeSlice(
                key = "regular",
                label = "Sering Mampir",
                descPrefix = "Lagu yang kembali kamu putar tepat 2× di berbagai momen",
                bucket = regularSongs,
            ),
            makeSlice(
                key = "explore",
                label = "Eksplorasi Baru",
                descPrefix = "Temuan baru dan lagu sekali putar sepanjang 2026",
                bucket = exploreSongs,
            ),
        )
    }

    private fun buildEmptyPlayPatterns(): List<PlayPatternSlice> = listOf(
        PlayPatternSlice(
            key = "core",
            label = "Lagu Andalan",
            description = "Lagu yang diputar 3× atau lebih akan terkumpul di sini.",
            secondaryTitle = "0 lagu · 0 putar",
            secondaryDetail = "Belum ada rekaman lagu andalan",
            songCount = 0,
            playCount = 0,
            totalListenedMs = 0L,
            sharePct = 0f,
        ),
        PlayPatternSlice(
            key = "regular",
            label = "Sering Mampir",
            description = "Lagu yang diputar ulang 2× akan tampil di sini.",
            secondaryTitle = "0 lagu · 0 putar",
            secondaryDetail = "Belum ada lagu di kategori ini",
            songCount = 0,
            playCount = 0,
            totalListenedMs = 0L,
            sharePct = 0f,
        ),
        PlayPatternSlice(
            key = "explore",
            label = "Eksplorasi Baru",
            description = "Lagu yang baru dicoba 1× tampil sebagai eksplorasi.",
            secondaryTitle = "0 lagu · 0 putar",
            secondaryDetail = "Belum ada eksplorasi tercatat",
            songCount = 0,
            playCount = 0,
            totalListenedMs = 0L,
            sharePct = 0f,
        ),
    )

    private fun buildStreakSpotlight(
        streakRange: StreakRange,
        yearEvents: List<Pair<ListeningPlayEvent, java.time.ZonedDateTime>>,
        keyToSongStat: Map<String, RecapSongStat>,
    ): StreakSpotlight {
        val start = streakRange.startDate
        val end = streakRange.endDate
        if (streakRange.days <= 0 || start == null || end == null) {
            return StreakSpotlight()
        }

        val startLabel = "${start.dayOfMonth} ${MONTH_LABELS_ID[(start.monthValue - 1).coerceIn(0, 11)]}"
        val endLabel = "${end.dayOfMonth} ${MONTH_LABELS_ID[(end.monthValue - 1).coerceIn(0, 11)]}"

        val countsInRange = HashMap<String, Pair<Int, Long>>()
        for ((event, zdt) in yearEvents) {
            val d = zdt.toLocalDate()
            if (!d.isBefore(start) && !d.isAfter(end)) {
                val songKey = event.songId.trim().ifBlank {
                    "${event.title.trim().lowercase()}|${event.artist.trim().lowercase()}"
                }
                val prev = countsInRange[songKey]
                countsInRange[songKey] = ((prev?.first ?: 0) + 1) to ((prev?.second ?: 0L) + event.listenedMs)
            }
        }

        val dominantKey = countsInRange.entries.maxWithOrNull(
            compareBy<Map.Entry<String, Pair<Int, Long>>> { it.value.first }.thenBy { it.value.second },
        )?.key

        return StreakSpotlight(
            days = streakRange.days,
            startDateLabel = startLabel,
            endDateLabel = endLabel,
            dominantSong = dominantKey?.let { keyToSongStat[it] },
            uniqueSongsInStreak = countsInRange.size,
        )
    }

    private fun pctOf(part: Int, total: Int): Int {
        if (total <= 0 || part <= 0) return 0
        return ((part.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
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

    fun formatCompactDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}j ${minutes}m"
            hours > 0L -> "${hours}j"
            else -> "${totalMinutes}m"
        }
    }

    private fun computeLongestStreakRange(dates: Set<LocalDate>): StreakRange {
        if (dates.isEmpty()) return StreakRange(0, null, null)
        val sorted = dates.sorted()
        var bestLen = 1
        var bestStart = sorted[0]
        var bestEnd = sorted[0]
        var curLen = 1
        var curStart = sorted[0]
        for (i in 1 until sorted.size) {
            if (sorted[i - 1].plusDays(1) == sorted[i]) {
                curLen += 1
                if (curLen > bestLen) {
                    bestLen = curLen
                    bestStart = curStart
                    bestEnd = sorted[i]
                }
            } else {
                curLen = 1
                curStart = sorted[i]
            }
        }
        return StreakRange(bestLen, bestStart, bestEnd)
    }
}
