package com.example.pocketfolderplayer

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.example.pocketfolderplayer.fileops.CopyOperations
import com.example.pocketfolderplayer.fileops.rejectExistingName
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class TrackAction(val title: String) {
    COPY("Copy to…"), MOVE("Move to…"), DELETE("Delete from device…")
}
internal data class TrackRequest(val action: TrackAction, val folder: SavedFolder, val track: AudioTrack)

internal fun documentIdentity(uri: Uri): String =
    runCatching { "${uri.authority}:${DocumentsContract.getDocumentId(uri)}" }.getOrDefault(uri.toString())

/** Player-only SAF adapter. It does not use raw paths, global storage access or replacement. */
internal class TrackFiles(private val context: Context) : CopyOperations<Uri> {
    private val resolver: ContentResolver get() = context.contentResolver
    internal data class Stamp(val name: String, val mime: String, val size: Long, val modified: Long, val flags: Int)

    internal fun folder(tree: Uri): Uri {
        require(tree.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(tree))
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    }

    internal fun stamp(item: Uri): Stamp {
        val cols = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS)
        return resolver.query(item, cols, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) throw IOException("The file is no longer available.")
            Stamp(cursor.getString(0) ?: throw IOException("The file has no name."),
                cursor.getString(1) ?: "application/octet-stream",
                if (cursor.isNull(2)) -1 else cursor.getLong(2),
                if (cursor.isNull(3)) 0 else cursor.getLong(3), cursor.getInt(4))
        } ?: throw IOException("The selected storage provider is unavailable.")
    }

    internal fun source(request: TrackRequest): Stamp {
        val uri = request.track.uri
        val sourceTree = Uri.parse(request.folder.uri)
        check(uri.authority == sourceTree.authority &&
            DocumentsContract.getTreeDocumentId(uri) == DocumentsContract.getTreeDocumentId(sourceTree)) {
            "This track no longer belongs to the selected folder."
        }
        val file = stamp(uri)
        check(file.mime != Document.MIME_TYPE_DIR && file.name == request.track.filename &&
            file.name.substringAfterLast('.').lowercase() in setOf("mp3", "mp4")) {
            "The track changed. Refresh the folder and try again."
        }
        return file
    }

    internal fun hasSourceWrite(folder: SavedFolder): Boolean = resolver.persistedUriPermissions.any {
        it.uri == Uri.parse(folder.uri) && it.isWritePermission
    }

    internal fun requireDeletable(file: Stamp) {
        check(file.flags and Document.FLAG_SUPPORTS_DELETE != 0) {
            "This storage provider does not allow deleting that track."
        }
    }

    internal suspend fun hash(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        read(uri).use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    internal fun delete(uri: Uri): Boolean = DocumentsContract.deleteDocument(resolver, uri)

    override fun name(item: Uri) = stamp(item).name
    override fun isDirectory(item: Uri) = stamp(item).mime == Document.MIME_TYPE_DIR
    override fun mime(item: Uri) = stamp(item).mime
    override fun size(item: Uri) = stamp(item).size
    override fun modified(item: Uri) = stamp(item).modified
    override fun identity(item: Uri) = documentIdentity(item)

    private fun entries(folder: Uri): List<Pair<Uri, String>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            folder, DocumentsContract.getDocumentId(folder))
        return resolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME),
            null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: throw IOException("Invalid destination file.")
                    val name = cursor.getString(1) ?: throw IOException("Invalid destination name.")
                    add(DocumentsContract.buildDocumentUriUsingTree(folder, id) to name)
                }
            }
        } ?: throw IOException("Could not list the destination folder.")
    }

    override fun children(folder: Uri) = entries(folder).map { it.first }
    override fun contains(folder: Uri, childName: String) =
        entries(folder).any { it.second.equals(childName, ignoreCase = true) }
    override fun createFolder(parent: Uri, name: String): Uri = error("Folder copies aren't supported.")

    override fun createFile(parent: Uri, name: String, mime: String?): Uri {
        val current = entries(parent)
        rejectExistingName(current.any { it.second.equals(name, ignoreCase = true) })
        val result = DocumentsContract.createDocument(resolver, parent, mime ?: "application/octet-stream", name)
            ?: throw IOException("Could not create the destination file.")
        if (current.any { identity(it.first) == identity(result) }) {
            throw IOException("The provider returned an existing file. It was not modified.")
        }
        try {
            check(this.name(result) == name) { "The storage provider changed the filename. Copy stopped." }
        } catch (failure: Exception) {
            if (runCatching { delete(result) }.getOrDefault(false)) throw failure
            throw IOException("An empty file may remain in the destination.", failure)
        }
        return result
    }

    override fun read(file: Uri) = resolver.openInputStream(file) ?: throw IOException("Could not open the track.")
    override fun write(file: Uri) =
        resolver.openOutputStream(file, "wt") ?: throw IOException("Could not write the destination.")
    override fun removeCreated(item: Uri) = delete(item)
}

internal fun trackFolderPicker(initial: Uri? = null) = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
    if (initial != null) putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial)
}
