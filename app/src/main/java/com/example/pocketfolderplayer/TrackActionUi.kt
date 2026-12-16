package com.example.pocketfolderplayer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.pocketfolderplayer.fileops.CopyConflict
import com.example.pocketfolderplayer.fileops.CopyConflictChoice
import com.example.pocketfolderplayer.fileops.ExpectedFileOperationException
import com.example.pocketfolderplayer.fileops.SafeCopy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import com.example.pocketfolderplayer.diagnostics.PlayerOperation

internal class TrackActionUi(
    val busy: Boolean,
    val start: (TrackRequest) -> Unit
)

private fun TrackAction.logOperation(): PlayerOperation = when (this) {
    TrackAction.COPY -> PlayerOperation.COPY
    TrackAction.MOVE -> PlayerOperation.MOVE
    TrackAction.DELETE -> PlayerOperation.DELETE
}

private data class Question(val title: String, val message: String, val accept: String,
    val cancel: String, val answer: CompletableDeferred<Boolean>)

@Composable
internal fun trackActionUi(
    onChanged: (TrackRequest, Uri?) -> Unit,
    onNotice: (String) -> Unit
): TrackActionUi {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files = remember(context) { TrackFiles(context) }
    val changed by rememberUpdatedState(onChanged)
    val notice by rememberUpdatedState(onNotice)
    var busy by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<Question?>(null) }
    var pickerResult by remember { mutableStateOf<CompletableDeferred<Intent?>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pickerResult?.complete(result.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }

    suspend fun ask(title: String, message: String, accept: String, cancel: String = "Cancel"): Boolean {
        val answer = CompletableDeferred<Boolean>()
        question = Question(title, message, accept, cancel, answer)
        return try { answer.await() } finally { question = null }
    }

    suspend fun pick(initial: Uri? = null): Intent? {
        val result = CompletableDeferred<Intent?>()
        pickerResult = result
        return try {
            picker.launch(trackFolderPicker(initial))
            result.await()
        } finally {
            pickerResult = null
        }
    }

    suspend fun resolveConflict(conflict: CopyConflict): CopyConflictChoice =
        if (ask("A file with that name exists", "Save the new file as ${conflict.suggestedName}?",
                "Keep both", "Skip")) CopyConflictChoice.Rename(conflict.suggestedName)
        else CopyConflictChoice.Skip

    suspend fun execute(request: TrackRequest) {
        val track = request.track
        val action = request.action
        val sourceTree = Uri.parse(request.folder.uri)
        if (action == TrackAction.DELETE &&
            !ask("Delete from device?", "Permanently delete ${track.filename} from ${request.folder.name}?", "Delete")
        ) return
        // Source writes are only requested for move/delete; the returned tree must match the source.
        if (action != TrackAction.COPY && !files.hasSourceWrite(request.folder)) {
            if (!ask("Allow changes to ${request.folder.name}?",
                    "Select this same folder in Android's picker to allow ${if (action == TrackAction.MOVE) "moving" else "deleting"} this track.",
                    "Choose folder")) return
            val grant = pick(sourceTree) ?: return
            if (grant.data != sourceTree || grant.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == 0) {
                notice("Write access was not granted to ${request.folder.name}. Nothing changed.")
                return
            }
            context.contentResolver.takePersistableUriPermission(sourceTree, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        val target = if (action != TrackAction.DELETE) {
            val grant = pick() ?: return
            if (grant.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == 0 ||
                grant.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION == 0) {
                notice("The destination needs read and write access. Nothing changed.")
                return
            }
            grant.data ?: return
        } else null
        val playback = PlaybackService.active
        if (playback == null) {
            notice("Reconnect to the player before managing tracks.")
            return
        }
        if (!playback.beginTrackAction(track.uri)) {
            notice("Pause the current track before managing it.")
            return
        }
        var copied = false
        try {
            val original = withContext(Dispatchers.IO) { files.source(request) }
            if (action != TrackAction.COPY) files.requireDeletable(original)
            val verifiedHash = if (target != null) {
                val totals = withContext(Dispatchers.IO) {
                    val destination = files.folder(target)
                    if (action == TrackAction.MOVE && documentIdentity(destination) ==
                        documentIdentity(files.folder(sourceTree))
                    ) throw ExpectedFileOperationException("Choose a different folder to move this track.")
                    SafeCopy(files).perform(track.uri, destination, resolveConflict = {
                        withContext(Dispatchers.Main.immediate) { resolveConflict(it) }
                    })
                }
                copied = true
                totals.sourceFileSha256
            } else null
            if (action == TrackAction.MOVE) {
                check(verifiedHash != null && withContext(Dispatchers.IO) { files.hash(track.uri) } == verifiedHash) {
                    "The original track changed after copying."
                }
            }
            if (action != TrackAction.COPY) {
                val removed = playback.removeTrackFile(track.uri) {
                    check(files.source(request) == original) {
                        "The source track changed. Refresh the folder before trying again."
                    }
                    files.delete(track.uri).also { removed ->
                        if (!removed) context.playerErrorLog.record(action.logOperation(), IOException())
                    }
                }
                if (!removed) {
                    notice(if (copied) "Copy saved, but the original wasn’t removed. Both copies remain."
                        else "Couldn't delete the track. Refresh the folder and try again.")
                    if (copied) changed(request.copy(action = TrackAction.COPY), target)
                    return
                }
            }
            changed(request, target)
            notice(when (action) {
                TrackAction.COPY -> "Track copied."
                TrackAction.MOVE -> "Track moved."
                TrackAction.DELETE -> "Track deleted."
            })
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (copied) {
                context.playerErrorLog.record(action.logOperation(), failure)
                notice("Copy saved, but the original couldn’t be removed. Check both folders.")
                changed(request.copy(action = TrackAction.COPY), target)
            } else throw failure
        } finally {
            playback.endTrackAction()
        }
    }

    question?.let { prompt ->
        AlertDialog(
            onDismissRequest = { prompt.answer.complete(false) },
            title = { Text(prompt.title) },
            text = { Text(prompt.message) },
            confirmButton = { TextButton(onClick = { prompt.answer.complete(true) }) { Text(prompt.accept) } },
            dismissButton = { TextButton(onClick = { prompt.answer.complete(false) }) { Text(prompt.cancel) } }
        )
    }

    return TrackActionUi(busy) { request ->
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    execute(request)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    context.playerErrorLog.record(request.action.logOperation(), failure)
                    notice(when (failure) {
                        is SecurityException -> "Folder access was denied. The original was not changed."
                        is ExpectedFileOperationException, is IOException, is IllegalStateException ->
                            failure.message ?: "Couldn’t complete this file action."
                        else -> "Couldn’t complete this file action."
                    })
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
internal fun TrackActionsMenu(
    track: AudioTrack, folder: SavedFolder, ui: TrackActionUi, locked: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = !ui.busy) {
            Icon(Icons.Default.MoreVert, contentDescription = "Actions for ${track.filename}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (locked) DropdownMenuItem(text = { Text("Pause this track to manage it") },
                onClick = {}, enabled = false)
            TrackAction.entries.forEach { action ->
                DropdownMenuItem(text = { Text(action.title) }, enabled = !locked && !ui.busy,
                    onClick = {
                        expanded = false
                        ui.start(TrackRequest(action, folder, track))
                    })
            }
        }
    }
}
