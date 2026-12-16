package com.metrolist.desktop.recap

import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * Represents a single persisted listening session for a song.
 */
@Serializable
data class ListeningPlayEvent(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val listenedMs: Long,
    val durationMs: Long = 0L,
    val playedAtEpochMs: Long,
    val completed: Boolean = false,
)

/**
 * Root JSON structure stored per year in `~/.echo/history/recap_<year>.json`.
 */
@Serializable
data class YearlyListeningHistoryFile(
    val version: Int = 1,
    val year: Int,
    val events: List<ListeningPlayEvent> = emptyList(),
)

/**
 * Per-song contribution inside a single calendar month for stacked charts and hover tooltips.
 */
data class MonthSongSlice(
    val songId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val listenedMs: Long,
    val shareOfMonthPct: Float,
    val colorSlotIndex: Int,
)

/**
 * Monthly bar metric (`Jan..Des`) including stacked per-song composition.
 */
data class MonthListeningStat(
    val monthIndex: Int,
    val shortLabel: String,
    val listenedMs: Long,
    val hours: Int,
    val displayValue: String,
    val isPeak: Boolean,
    val isSecondaryHigh: Boolean,
    val shareOfYearPct: Float = 0f,
    val songSlices: List<MonthSongSlice> = emptyList(),
)

/**
 * Listening rhythm persona summary.
 */
data class ListeningPersona(
    val headline: String,
    val description: String,
    val dominantPercentage: Int,
)

/**
 * Ranked song entry with yearly share and 12-month listening curve.
 */
data class RecapSongStat(
    val rank: Int,
    val songId: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenedMs: Long,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0L,
    val sharePct: Float = 0f,
    val monthlyMs: List<Long> = List(12) { 0L },
    val firstPlayedMonthIndex: Int = -1,
    val longestStreakDays: Int = 0,
    val colorSlotIndex: Int = -1,
)

/**
 * Ranked artist entry.
 */
data class RecapArtistStat(
    val rank: Int,
    val name: String,
    val playCount: Int,
    val totalListenedMs: Long,
    val uniqueTrackCount: Int,
    val photoUrl: String? = null,
)

/**
 * Play-frequency slice for the interactive Donut chart (`Lagu Andalan`, `Sering Mampir`, `Eksplorasi Baru`).
 */
data class PlayPatternSlice(
    val key: String,
    val label: String,
    val description: String,
    val secondaryTitle: String,
    val secondaryDetail: String,
    val songCount: Int,
    val playCount: Int,
    val totalListenedMs: Long,
    val sharePct: Float,
    val highlightSongTitle: String? = null,
)

/**
 * 4-axis time-of-day percentage breakdown for the Listening Rhythm radar chart.
 */
data class TimeOfDayDistribution(
    val morningPct: Int = 0,
    val afternoonPct: Int = 0,
    val eveningPct: Int = 0,
    val nightPct: Int = 0,
)

/**
 * Longest consecutive listening streak range and dominant song played during those dates.
 */
data class StreakSpotlight(
    val days: Int = 0,
    val startDateLabel: String = "—",
    val endDateLabel: String = "—",
    val dominantSong: RecapSongStat? = null,
    val uniqueSongsInStreak: Int = 0,
)

/**
 * Single song tile inside a month group for the Timeline / Grid Explorer.
 */
data class TimelineSongEntry(
    val song: RecapSongStat,
    val monthListenedMs: Long,
    val shareOfMonthPct: Float,
    val isFirstPlayedThisYear: Boolean,
)

/**
 * Chronological monthly group of songs for Timeline View.
 */
data class TimelineMonthGroup(
    val monthIndex: Int,
    val shortLabel: String,
    val fullLabel: String,
    val entries: List<TimelineSongEntry>,
)

/**
 * Exportable poster aspect ratios matching Steam Replay's Share modal (`Square`, `Wide`, `Tall`).
 */
enum class RecapPosterFormat(
    val label: String,
    val width: Int,
    val height: Int,
    val recommendation: String,
) {
    SQUARE(
        label = "Square",
        width = 1080,
        height = 1080,
        recommendation = "FORMAT SQUARE COCOK UNTUK: FEED INSTAGRAM / DISCORD / PROFIL",
    ),
    WIDE(
        label = "Wide",
        width = 1920,
        height = 1080,
        recommendation = "FORMAT WIDE COCOK UNTUK: DESKTOP / X (TWITTER) / PRESENTASI",
    ),
    TALL(
        label = "Tall",
        width = 1080,
        height = 1920,
        recommendation = "FORMAT TALL COCOK UNTUK: INSTAGRAM STORY / TIKTOK / WHATSAPP STATUS",
    ),
}

/**
 * Complete yearly recap model consumed by the horizontal Steam-style Echo Replay UI and 3-format PNG exporter.
 */
data class YearlyRecapData(
    val year: Int,
    val totalListenedMs: Long,
    val totalMinutes: Int,
    val totalHours: Int,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val activeDays: Int,
    val longestDayLabel: String,
    val longestStreakDays: Int,
    val persona: ListeningPersona,
    val monthlyStats: List<MonthListeningStat>,
    val peakMonthIndex: Int,
    val topSongs: List<RecapSongStat>,
    val topArtists: List<RecapArtistStat>,
    val allSongs: List<RecapSongStat> = emptyList(),
    val playPatternSlices: List<PlayPatternSlice> = emptyList(),
    val timeOfDay: TimeOfDayDistribution = TimeOfDayDistribution(),
    val streakSpotlight: StreakSpotlight = StreakSpotlight(),
    val timelineMonths: List<TimelineMonthGroup> = emptyList(),
    val avgMinutesPerActiveDay: Int = 0,
    val firstActiveMonthLabel: String = "—",
)

/**
 * Controls yearly Echo Recap visibility window (December 20..31) and once-per-year auto-open.
 */
object RecapSchedule {
    const val START_MONTH = 12
    const val START_DAY = 20

    fun isRecapAvailable(date: LocalDate = LocalDate.now()): Boolean {
        return date.monthValue == START_MONTH && date.dayOfMonth >= START_DAY
    }

    fun shouldAutoShowRecap(
        date: LocalDate,
        lastAutoShownYear: Int?,
    ): Boolean {
        return isRecapAvailable(date) && lastAutoShownYear != date.year
    }
}
