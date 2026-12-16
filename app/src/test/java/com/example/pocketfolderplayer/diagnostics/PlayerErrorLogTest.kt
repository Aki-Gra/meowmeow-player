package com.example.pocketfolderplayer.diagnostics

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class PlayerErrorLogTest {
    @Test fun exportedLogNeverContainsExceptionDetails() {
        val error = IOException("Track /storage/music/Private track.mp3 with content://private/123")
        val kind = toPlayerErrorKind(PlayerOperation.MOVE, error)
        val entry = PlayerErrorEntry(1L, PlayerOperation.MOVE, kind)
        val report = formatPlayerLog(listOf(entry))
        assertEquals(PlayerErrorKind.IO, kind)
        assertEquals("MMP-MOVE-02", entry.code)
        assertTrue(report.contains("Move track"))
        assertFalse(report.contains("Private track"))
        assertFalse(report.contains("/storage/music"))
        assertFalse(report.contains("content://"))
        assertFalse(report.contains("IOException"))
    }

    @Test fun testAndCrashHaveDistinctCodesAndMarkers() {
        val crash = PlayerErrorEntry(1L, PlayerOperation.CRASH, PlayerErrorKind.OTHER)
        val test = PlayerErrorEntry(2L, PlayerOperation.TEST, PlayerErrorKind.TEST)
        val report = formatPlayerLog(listOf(crash, test))
        assertTrue(report.contains("CRASH | MMP-APP-CRASH-99"))
        assertTrue(report.contains("TEST | MMP-LOG-TEST-00"))
        assertTrue(report.indexOf(test.code) < report.indexOf(crash.code))
    }

    @Test fun retainsLatestHundredOnly() {
        val entries = (1L..102L).fold(emptyList<PlayerErrorEntry>()) { list, time ->
            boundedLog(list, PlayerErrorEntry(time, PlayerOperation.PLAY_TRACK, PlayerErrorKind.PLAYBACK))
        }
        assertEquals(100, entries.size)
        assertEquals(3L, entries.first().time)
        assertEquals(102L, entries.last().time)
    }
}
