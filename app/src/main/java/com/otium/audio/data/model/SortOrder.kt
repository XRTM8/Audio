package com.otium.audio.data.model

import androidx.annotation.StringRes
import com.otium.audio.R

enum class SortOrder(@StringRes val labelRes: Int) {
    DATE_ADDED_DESC(R.string.sort_date_added_desc),
    DATE_ADDED_ASC(R.string.sort_date_added_asc),
    TITLE_ASC(R.string.sort_title_asc),
    TITLE_DESC(R.string.sort_title_desc),
    ARTIST_ASC(R.string.sort_artist_asc),
    DURATION_DESC(R.string.sort_duration_desc),
    DURATION_ASC(R.string.sort_duration_asc);

    fun sort(songs: List<Song>): List<Song> = when (this) {
        DATE_ADDED_DESC -> songs.sortedByDescending { it.dateAdded }
        DATE_ADDED_ASC -> songs.sortedBy { it.dateAdded }
        TITLE_ASC -> songs.sortedBy { it.displayTitle.lowercase() }
        TITLE_DESC -> songs.sortedByDescending { it.displayTitle.lowercase() }
        ARTIST_ASC -> songs.sortedBy { it.artist.lowercase() }
        DURATION_DESC -> songs.sortedByDescending { it.durationMs }
        DURATION_ASC -> songs.sortedBy { it.durationMs }
    }
}
