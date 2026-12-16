package com.example.pocketfolderplayer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.session.MediaController

@Composable
internal fun PlayerScreen(
    listState: LazyListState,
    folder: SavedFolder?,
    tracks: List<AudioTrack>,
    playback: PlaybackSnapshot,
    controller: MediaController?,
    actions: TrackActionUi,
    trackLocked: (AudioTrack) -> Boolean,
    loading: Boolean,
    noPlayableTracks: Boolean,
    onRefresh: () -> Unit,
    onChooseFolder: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = 12.dp)
    ) {
        if (folder == null) {
            item {
                EmptyMessage("No folder selected", "Select a saved folder to start your playlist.")
                Button(onClick = onChooseFolder) { Text("Choose folder") }
            }
        } else {
            item(key = "player-controls") {
                NowPlayingCard(
                    folder.name, playback, controller,
                    enabled = controller != null && tracks.isNotEmpty() && !noPlayableTracks,
                    canRefresh = !actions.busy && !loading, loading = loading, onRefresh = onRefresh
                )
            }
            item(key = "playlist-heading") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playlist", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        if (tracks.size == 1) "1 track" else "${tracks.size} tracks",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (tracks.isEmpty() || noPlayableTracks) {
                item(key = "playlist-status") {
                    Text(
                        if (tracks.isEmpty()) "No supported music files found."
                        else "No playable tracks. Refresh after replacing or fixing the files.",
                        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(tracks, key = { it.uri.toString() }, contentType = { "track" }) { track ->
                val isCurrent = documentIdentity(track.uri) == playback.currentId
                val shape = RoundedCornerShape(14.dp)
                ListItem(
                    headlineContent = {
                        Text(
                            track.filename, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    leadingContent = {
                        Icon(
                            if (isCurrent && playback.isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = { TrackActionsMenu(track, folder, actions, trackLocked(track)) },
                    colors = ListItemDefaults.colors(
                        containerColor = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.clip(shape)
                        .semantics { selected = isCurrent }
                        .clickable(enabled = !actions.busy && controller != null) {
                            controller?.let { active ->
                                val index = (0 until active.mediaItemCount).firstOrNull {
                                    active.getMediaItemAt(it).mediaId == track.uri.toString()
                                } ?: return@let
                                active.seekTo(index, 0L)
                                active.play()
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun NowPlayingCard(
    folderName: String,
    playback: PlaybackSnapshot,
    controller: MediaController?,
    enabled: Boolean,
    canRefresh: Boolean,
    loading: Boolean,
    onRefresh: () -> Unit
) {
    var scrubMs by remember(playback.currentId) { mutableFloatStateOf(0f) }
    var scrubbing by remember(playback.currentId) { mutableStateOf(false) }
    val maxPosition = playback.duration.coerceAtLeast(1L).toFloat()
    val displayedPosition = if (scrubbing) scrubMs.toLong() else playback.position

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(Icons.Default.Pets, contentDescription = null, modifier = Modifier.padding(8.dp).size(18.dp))
                }
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text("Now playing", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(enabled = canRefresh, onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh folder")
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                playback.filename.ifEmpty { "No track selected" },
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Slider(
                value = displayedPosition.toFloat().coerceIn(0f, maxPosition),
                onValueChange = { scrubMs = it; scrubbing = true },
                onValueChangeFinished = {
                    if (scrubbing) controller?.seekTo(scrubMs.toLong())
                    scrubbing = false
                },
                valueRange = 0f..maxPosition,
                enabled = enabled && playback.duration > 0
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                Text(formatTime(displayedPosition), style = timeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatTime(playback.duration), style = timeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconToggleButton(checked = playback.shuffle, onCheckedChange = { controller?.shuffleModeEnabled = it },
                    enabled = enabled, colors = IconButtonDefaults.iconToggleButtonColors(
                        checkedContentColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Shuffle")
                }
                IconButton(onClick = {
                    controller?.let { if (it.currentPosition > 3_000L) it.seekTo(0L) else it.seekToPreviousMediaItem() }
                }, enabled = enabled) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(28.dp))
                }
                FilledIconButton(onClick = {
                    controller?.let { if (it.playWhenReady) it.pause() else it.play() }
                }, modifier = Modifier.size(54.dp), enabled = enabled) {
                    Icon(if (playback.playWhenReady) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playback.playWhenReady) "Pause" else "Play", modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { controller?.seekToNextMediaItem() }, enabled = enabled) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next track", modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = {
                    controller?.repeatMode = when (playback.repeat) {
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                        else -> Player.REPEAT_MODE_ALL
                    }
                }, enabled = enabled, colors = IconButtonDefaults.iconButtonColors(
                    contentColor = if (playback.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )) {
                    Icon(if (playback.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = when (playback.repeat) {
                            Player.REPEAT_MODE_ONE -> "Repeat one"
                            Player.REPEAT_MODE_ALL -> "Repeat all"
                            else -> "Repeat off"
                        })
                }
            }
        }
    }
}
