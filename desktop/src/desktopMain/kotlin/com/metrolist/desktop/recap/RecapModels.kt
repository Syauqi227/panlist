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
 * Monthly bar metric for Slide 3 (`Jan..Des`).
 */
data class MonthListeningStat(
    val monthIndex: Int,
    val shortLabel: String,
    val listenedMs: Long,
    val hours: Int,
    val displayValue: String,
    val isPeak: Boolean,
    val isSecondaryHigh: Boolean,
)

/**
 * Listening rhythm persona summary displayed on Slide 3.
 */
data class ListeningPersona(
    val headline: String,
    val description: String,
    val dominantPercentage: Int,
)

/**
 * Ranked song entry for Slide 4, Slide 5, and Slide 8.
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
)

/**
 * Ranked artist entry for Slide 6, Slide 7, and Slide 8.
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
 * Complete yearly recap model consumed by the 8-slide modal and PNG poster exporter.
 */
data class YearlyRecapData(
    val year: Int,
    val isSampleData: Boolean,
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
)

/**
 * Controls yearly Echo Recap visibility window (December 20..31) and once-per-year auto-open.
 */
object RecapSchedule {
    const val START_MONTH = 12
    const val START_DAY = 20

    private fun isForceOverrideActive(): Boolean {
        return java.lang.Boolean.getBoolean("echo.recap.force") ||
            System.getenv("ECHO_RECAP_FORCE").equals("true", ignoreCase = true)
    }

    fun isRecapAvailable(
        date: LocalDate = LocalDate.now(),
        forceOverride: Boolean = isForceOverrideActive(),
    ): Boolean {
        if (forceOverride) return true
        return date.monthValue == START_MONTH && date.dayOfMonth >= START_DAY
    }

    fun shouldAutoShowRecap(
        date: LocalDate,
        lastAutoShownYear: Int?,
        forceOverride: Boolean = isForceOverrideActive(),
    ): Boolean {
        return isRecapAvailable(date, forceOverride) && lastAutoShownYear != date.year
    }
}
