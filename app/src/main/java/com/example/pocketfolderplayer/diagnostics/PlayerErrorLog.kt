package com.example.pocketfolderplayer.diagnostics

import android.content.Context
import com.example.pocketfolderplayer.fileops.shouldRecordOperationError
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal const val ERROR_LOG_LIMIT = 100

/** Only these fixed values, never a throwable, message, filename or URI, are stored. */
internal enum class PlayerOperation(val code: String, val title: String) {
    PICK_FOLDER("FOLDER-PICK", "Choose folder"),
    READ_FOLDER("FOLDER-READ", "Read music folder"),
    CONNECT("PLAYER-CONNECT", "Connect to playback"),
    PLAY_TRACK("PLAY", "Play track"),
    RECOVER_PLAYBACK("PLAY-RECOVER", "Recover playback"),
    COPY("COPY", "Copy track"),
    MOVE("MOVE", "Move track"),
    DELETE("DELETE", "Delete track"),
    EXPORT("LOG-EXPORT", "Export error log"),
    CRASH("APP-CRASH", "Unhandled app crash"),
    TEST("LOG-TEST", "Test entry")
}

internal enum class PlayerErrorKind(val code: String, val title: String) {
    PERMISSION("01", "Permission denied"),
    IO("02", "Storage I/O error"),
    INVALID("03", "Invalid operation"),
    UNAVAILABLE("04", "Operation unavailable"),
    PLAYBACK("05", "Playback error"),
    TEST("00", "Test only"),
    OTHER("99", "Unexpected failure")
}

internal data class PlayerErrorEntry(val time: Long, val operation: PlayerOperation, val kind: PlayerErrorKind) {
    val code: String get() = "MMP-${operation.code}-${kind.code}"
}

internal fun toPlayerErrorKind(operation: PlayerOperation, failure: Throwable): PlayerErrorKind =
    when (failure) {
        is SecurityException -> PlayerErrorKind.PERMISSION
        is IOException -> PlayerErrorKind.IO
        is IllegalArgumentException -> PlayerErrorKind.INVALID
        is IllegalStateException -> PlayerErrorKind.UNAVAILABLE
        else -> if (operation == PlayerOperation.PLAY_TRACK) PlayerErrorKind.PLAYBACK else PlayerErrorKind.OTHER
    }

internal fun PlayerErrorEntry.displayTime(): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(time))

internal fun formatPlayerLog(events: List<PlayerErrorEntry>): String = buildString {
    appendLine("MeowMeow Music Player local error log")
    appendLine("No filenames, paths, messages or stack traces are collected.")
    if (events.isEmpty()) appendLine("No errors recorded.")
    events.asReversed().forEach {
        val marker = when (it.operation) {
            PlayerOperation.CRASH -> "CRASH"
            PlayerOperation.TEST -> "TEST"
            else -> "ERROR"
        }
        appendLine("${it.displayTime()} | $marker | ${it.code} | ${it.operation.title} | ${it.kind.title}")
    }
}

internal fun boundedLog(previous: List<PlayerErrorEntry>, entry: PlayerErrorEntry): List<PlayerErrorEntry> =
    (previous + entry).takeLast(ERROR_LOG_LIMIT)

internal class PlayerErrorLog(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("local_error_log", Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(prefs.getBoolean("enabled", true))
    val enabled: StateFlow<Boolean> = _enabled
    private val _entries = MutableStateFlow(readEntries())
    val entries: StateFlow<List<PlayerErrorEntry>> = _entries

    @Synchronized fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean("enabled", value).apply()
        _enabled.value = value
    }

    @Synchronized fun record(operation: PlayerOperation, failure: Throwable) {
        if (!_enabled.value || !shouldRecordOperationError(failure)) return
        append(PlayerErrorEntry(System.currentTimeMillis(), operation, toPlayerErrorKind(operation, failure)))
    }

    @Synchronized fun recordTest() {
        if (_enabled.value) append(PlayerErrorEntry(System.currentTimeMillis(), PlayerOperation.TEST, PlayerErrorKind.TEST))
    }

    private fun append(entry: PlayerErrorEntry) {
        val next = boundedLog(_entries.value, entry)
        _entries.value = next
        val json = JSONArray()
        next.forEach {
            json.put(JSONObject()
                .put("t", it.time)
                .put("op", it.operation.name)
                .put("kind", it.kind.name))
        }
        val edit = prefs.edit().putString("entries", json.toString())
        if (entry.operation == PlayerOperation.CRASH) edit.commit() else edit.apply()
    }

    @Synchronized fun clear() {
        prefs.edit().remove("entries").apply()
        _entries.value = emptyList()
    }

    private fun readEntries(): List<PlayerErrorEntry> = try {
        val json = JSONArray(prefs.getString("entries", "[]") ?: "[]")
        buildList {
            for (i in maxOf(0, json.length() - ERROR_LOG_LIMIT) until json.length()) {
                val record = json.optJSONObject(i) ?: continue
                val operation = PlayerOperation.entries.firstOrNull { it.name == record.optString("op") } ?: continue
                val kind = PlayerErrorKind.entries.firstOrNull { it.name == record.optString("kind") } ?: continue
                val time = record.optLong("t", 0L)
                if (time > 0) add(PlayerErrorEntry(time, operation, kind))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
