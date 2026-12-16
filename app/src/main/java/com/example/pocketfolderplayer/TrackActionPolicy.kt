package com.example.pocketfolderplayer

/** Playback intent is stronger than isPlaying: buffering can resume on its own. */
internal fun canManageTrack(trackId: String, currentId: String?, playWhenReady: Boolean): Boolean =
    trackId != currentId || !playWhenReady
