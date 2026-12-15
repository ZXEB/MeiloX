package com.ljyh.mei.playback

import com.ljyh.mei.source.api.AlbumRef
import com.ljyh.mei.source.api.ArtistRef
import com.ljyh.mei.source.api.PlaylistRef
import com.ljyh.mei.source.api.ProviderIds
import com.ljyh.mei.source.api.TrackRef
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackHistoryOriginTest {
    private val provider = ProviderIds.NETEASE
    private val song = TrackRef(provider, "123")

    @Test fun usesContainerWithoutChangingSongId() {
        val id = "9007199254740993"
        assertEquals(PlaybackHistoryOrigin("list", id), playbackHistoryOrigin(song, PlaylistRef(provider, id)))
        assertEquals(PlaybackHistoryOrigin("album", "2"), playbackHistoryOrigin(song, AlbumRef(provider, "2")))
        assertEquals(PlaybackHistoryOrigin("artist", "3"), playbackHistoryOrigin(song, ArtistRef(provider, "3")))
    }

    @Test fun ignoresUnknownOrUnrelatedOrigin() {
        for (origin in listOf(null, TrackRef(provider, "99"), AlbumRef("other", "4"),
            PlaylistRef(provider, "0"), ArtistRef(provider, "search-term"), PlaylistRef(provider, "9".repeat(20)))) {
            assertEquals(PlaybackHistoryOrigin("track", "123"), playbackHistoryOrigin(song, origin))
        }
    }

    @Test fun leavesOtherPluginsAlone() {
        assertEquals(PlaybackHistoryOrigin("track", "abc"),
            playbackHistoryOrigin(TrackRef("other", "abc"), AlbumRef("other", "2")))
    }
}
