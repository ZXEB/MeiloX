package com.ljyh.mei.playback

import com.ljyh.mei.source.api.AlbumRef
import com.ljyh.mei.source.api.ArtistRef
import com.ljyh.mei.source.api.ContentRef
import com.ljyh.mei.source.api.PlaylistRef
import com.ljyh.mei.source.api.ProviderIds
import com.ljyh.mei.source.api.TrackRef

internal data class PlaybackHistoryOrigin(val type: String, val id: String)

private val neteaseSourceId = Regex("[1-9][0-9]{0,18}")

internal fun playbackHistoryOrigin(track: TrackRef, origin: ContentRef?): PlaybackHistoryOrigin {
    val fallback = PlaybackHistoryOrigin("track", track.trackId)
    if (track.providerId != ProviderIds.NETEASE || origin == null ||
        origin.providerId != track.providerId || !neteaseSourceId.matches(origin.contentId)) return fallback
    val type = when (origin) {
        is PlaylistRef -> "list"
        is AlbumRef -> "album"
        is ArtistRef -> "artist"
        else -> return fallback
    }
    return PlaybackHistoryOrigin(type, origin.contentId)
}
