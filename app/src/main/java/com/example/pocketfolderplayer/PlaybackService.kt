package com.example.pocketfolderplayer

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionResult
import android.net.Uri
import com.example.pocketfolderplayer.diagnostics.PlayerOperation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** MediaSessionService owns playback, so music keeps playing in the background. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    lateinit var equalizer: EqualizerEngine
        private set
    private val handler = Handler(Looper.getMainLooper())
    private val failedTracks = mutableSetOf<String>()
    private var recoveringFromError = false
    private var fileActionTrack: String? = null

    internal fun refreshPlaybackIcon() {
        PlaybackStatusIcon.update(this, player.isPlaying)
    }

    private fun currentTrackIdentity() =
        player.currentMediaItem?.mediaId?.let { documentIdentity(Uri.parse(it)) }

    /** Called on the playback looper, including when the folder picker has returned. */
    internal fun beginTrackAction(track: Uri): Boolean {
        val id = documentIdentity(track)
        if (fileActionTrack != null || !canManageTrack(id, currentTrackIdentity(), player.playWhenReady)) {
            return false
        }
        fileActionTrack = id
        return true
    }

    internal fun endTrackAction() {
        fileActionTrack = null
    }

    /** Remove just the affected item so the decoder cannot open it while the provider deletes it. */
    internal suspend fun removeTrackFile(track: Uri, delete: () -> Boolean): Boolean =
        withContext(NonCancellable) {
            if (active !== this@PlaybackService) return@withContext false
            val id = documentIdentity(track)
            if (fileActionTrack != id ||
                !canManageTrack(id, currentTrackIdentity(), player.playWhenReady)
            ) return@withContext false

            val index = (0 until player.mediaItemCount).firstOrNull {
                documentIdentity(Uri.parse(player.getMediaItemAt(it).mediaId)) == id
            }
            val item = index?.let { player.getMediaItemAt(it) }
            val wasCurrent = index != null && index == player.currentMediaItemIndex
            val position = player.currentPosition
            if (index != null) {
                player.removeMediaItem(index)
                if (wasCurrent && player.mediaItemCount > 0 && index >= player.mediaItemCount) {
                    player.seekTo(0, 0L)
                }
            }
            val replacement = currentTrackIdentity()
            var deleted = false
            try {
                deleted = withContext(Dispatchers.IO) { delete() }
                return@withContext deleted
            } finally {
                if (active === this@PlaybackService && !deleted && item != null && index != null) {
                    val restoreIndex = index.coerceAtMost(player.mediaItemCount)
                    val restoreSelection = wasCurrent && !player.playWhenReady &&
                        currentTrackIdentity() == replacement
                    player.addMediaItem(restoreIndex, item)
                    if (restoreSelection) player.seekTo(restoreIndex, position)
                }
                if (active === this@PlaybackService && deleted && player.mediaItemCount == 0) {
                    FolderStore.clearPlayback(this@PlaybackService)
                }
            }
        }


    var noPlayableTracks by mutableStateOf(false)
        private set

    private val savePosition = object : Runnable {
        override fun run() {
            persistPlayback()
            if (player.isPlaying) handler.postDelayed(this, 3_000L)
        }
    }

    private fun updatePositionCheckpoint(isPlaying: Boolean) {
        handler.removeCallbacks(savePosition)
        if (isPlaying) handler.postDelayed(savePosition, 3_000L)
    }

    companion object {
        // Activity and service run in the same app process. No player instance is held by the Activity.
        var active: PlaybackService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        equalizer = EqualizerEngine(this)
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.repeatMode = FolderStore.repeatMode(this)
        player.shuffleModeEnabled = FolderStore.shuffleEnabled(this)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizer.attach(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    failedTracks.clear()
                    noPlayableTracks = false
                }
                persistPlayback()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Checkpoint periodically only while playing; keep failed-track history.
                updatePositionCheckpoint(isPlaying)
                refreshPlaybackIcon()
                persistPlayback()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) persistPlayback()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                // Save immediately when seeking or changing tracks.
                persistPlayback()
            }

            override fun onPlayerError(error: PlaybackException) {
                playerErrorLog.record(PlayerOperation.PLAY_TRACK, error)
                // Media3 enters STATE_IDLE immediately after this callback.
                // Recover on the next main-loop turn, once that transition completes.
                handler.post {
                    if (active === this@PlaybackService) skipUnplayableTrack()
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                FolderStore.saveShuffle(this@PlaybackService, shuffleModeEnabled)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                FolderStore.saveRepeat(this@PlaybackService, repeatMode)
            }
        })
        val activityIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setCallback(object : MediaSession.Callback {
                override fun onPlayerCommandRequest(
                    session: MediaSession, controller: MediaSession.ControllerInfo, playerCommand: Int
                ): Int {
                    if (playerCommand == Player.COMMAND_PLAY_PAUSE && !player.playWhenReady &&
                        fileActionTrack != null && fileActionTrack == currentTrackIdentity()
                    ) return SessionResult.RESULT_ERROR_INVALID_STATE
                    return SessionResult.RESULT_SUCCESS
                }
            })
            .build()
        active = this
    }

    /**
     * Try subsequent tracks in the playlist and stop after exhausting candidates.
     * Keep shuffle order and the user's Repeat Off / All semantics.
     * For an error only, Repeat One may advance so a broken file cannot loop.
     */
    private fun skipUnplayableTrack() {
        if (recoveringFromError) return
        recoveringFromError = true
        try {
            val badIndex = player.currentMediaItemIndex
            val badItem = player.currentMediaItem
            val badId = badItem?.mediaId?.ifEmpty { "index:$badIndex" } ?: "index:$badIndex"
            failedTracks.add(badId)
            val requestedPlayback = player.playWhenReady
            val name = badItem?.mediaMetadata?.title?.toString() ?: "a song"
            val count = player.mediaItemCount

            // On paused restoration, search beyond the end if necessary.
            // During active playback, Repeat Off must still stop at the end.
            val skipRepeat = if (requestedPlayback &&
                player.repeatMode == Player.REPEAT_MODE_OFF
            ) {
                Player.REPEAT_MODE_OFF
            } else {
                Player.REPEAT_MODE_ALL
            }
            val timeline = player.currentTimeline
            val next = PlaybackDecisions.nextPlayableIndex(
                currentIndex = badIndex,
                playlistSize = count,
                nextIndex = { i -> timeline.getNextWindowIndex(i, skipRepeat, player.shuffleModeEnabled) },
                isFailed = { i ->
                    val item = player.getMediaItemAt(i)
                    item.mediaId.ifEmpty { "index:$i" } in failedTracks
                }
            )

            if (next == C.INDEX_UNSET || failedTracks.size >= count) {
                val allFailed = count > 0 && failedTracks.size >= count
                player.stop()
                noPlayableTracks = allFailed
                val message = if (allFailed) {
                    "No playable songs remain in this folder."
                } else {
                    "Couldn't play \"$name\". Reached the end of the playlist."
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                return
            }

            player.seekTo(next, 0L)
            player.prepare()
            if (requestedPlayback) player.play() else player.pause()
            Toast.makeText(this, "Skipped \"$name\".", Toast.LENGTH_SHORT).show()
        } catch (failure: Exception) {
            playerErrorLog.record(PlayerOperation.RECOVER_PLAYBACK, failure)
            player.stop()
            Toast.makeText(this, "Unable to play this song. Playback stopped.", Toast.LENGTH_SHORT).show()
        } finally {
            recoveringFromError = false
        }
    }

    private fun persistPlayback() {
        val item = player.currentMediaItem ?: return
        if (item.mediaId.isNotEmpty()) {
            FolderStore.savePlayback(
                this, item.mediaId, player.currentPosition, player.currentMediaItemIndex
            )
        }
    }

    // Limit playback control to this app, Android system controllers and trusted media clients.
    // This retains the lock-screen, notification and Bluetooth system controls.
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        if (controllerInfo.isTrusted) session else null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.isPlaying) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        persistPlayback()
        active = null
        equalizer.release()
        session?.release()
        session = null
        player.release()
        PlaybackStatusIcon.clear(this)
        super.onDestroy()
    }
}
