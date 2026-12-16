package com.example.pocketfolderplayer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
            item(key = "player-header") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Player", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold)
                        Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedIconButton(
                        onClick = onRefresh,
                        enabled = !actions.busy && !loading,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh folder")
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 6.dp))
            }
            item(key = "player-controls") {
                NowPlayingCard(playback, controller,
                    enabled = controller != null && tracks.isNotEmpty() && !noPlayableTracks)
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
            itemsIndexed(tracks, key = { _, track -> track.uri.toString() }, contentType = { _, _ -> "track" }) { index, track ->
                val isCurrent = documentIdentity(track.uri) == playback.currentId
                val shape = RoundedCornerShape(14.dp)
                val style = if (isCurrent) Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                else Modifier
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(shape).then(style)
                            .semantics { selected = isCurrent }
                            .clickable(enabled = !actions.busy && controller != null) {
                                controller?.let { active ->
                                    val queueIndex = (0 until active.mediaItemCount).firstOrNull {
                                        active.getMediaItemAt(it).mediaId == track.uri.toString()
                                    } ?: return@let
                                    active.seekTo(queueIndex, 0L)
                                    active.play()
                                }
                            }
                            .heightIn(min = 52.dp).padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text((index + 1).toString().padStart(2, '0'),
                            modifier = Modifier.widthIn(min = 28.dp),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(track.filename, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal)
                            if (isCurrent) {
                                Text(when {
                                    playback.isPlaying -> "Now playing"
                                    playback.playWhenReady -> "Loading"
                                    else -> "Paused"
                                }, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (isCurrent && playback.isPlaying) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            TrackActionsMenu(track, folder, actions, trackLocked(track))
                        }
                    }
                    if (!isCurrent) HorizontalDivider(
                        modifier = Modifier.padding(start = 48.dp, end = 48.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingCard(
    playback: PlaybackSnapshot,
    controller: MediaController?,
    enabled: Boolean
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
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Now playing", style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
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
