package com.example.pocketfolderplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackActionPolicyTest {
    @Test fun currentTrackIsLockedWhilePlayingOrBuffering() {
        assertFalse(canManageTrack("track-a", "track-a", playWhenReady = true))
    }

    @Test fun pausingUnlocksTheCurrentTrack() {
        assertTrue(canManageTrack("track-a", "track-a", playWhenReady = false))
    }

    @Test fun otherTracksStayAvailableDuringPlayback() {
        assertTrue(canManageTrack("track-b", "track-a", playWhenReady = true))
    }

    @Test fun noCurrentTrackMeansNoPlaybackLock() {
        assertTrue(canManageTrack("track-b", null, playWhenReady = false))
    }
}
