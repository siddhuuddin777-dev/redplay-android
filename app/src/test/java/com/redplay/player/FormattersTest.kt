package com.redplay.player

import com.redplay.player.core.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun formatDurationFull_padsHoursMinutesSeconds() {
        assertEquals("00:00:00", Formatters.formatDurationFull(0L))
        assertEquals("00:01:05", Formatters.formatDurationFull(65_000L))
        assertEquals("01:24:10", Formatters.formatDurationFull(((1 * 3600 + 24 * 60 + 10) * 1000L)))
        assertEquals("00:00:00", Formatters.formatDurationFull(-5000L))
    }

    @Test
    fun formatDurationBadge_omitsZeroHours() {
        assertEquals("08:15", Formatters.formatDurationBadge((8 * 60 + 15) * 1000L))
        assertEquals("1:42:10", Formatters.formatDurationBadge((3600 + 42 * 60 + 10) * 1000L))
    }

    @Test
    fun formatSeekDelta_includesSign() {
        assertEquals("+00:15", Formatters.formatSeekDelta(15_000L))
        assertEquals("-00:10", Formatters.formatSeekDelta(-10_000L))
        assertEquals("+1:05:00", Formatters.formatSeekDelta(3_900_000L))
    }

    @Test
    fun formatFileSize_scalesCleanly() {
        assertEquals("0 B", Formatters.formatFileSize(0L))
        assertEquals("512 B", Formatters.formatFileSize(512L))
        assertEquals("10 KB", Formatters.formatFileSize(10 * 1024L))
        assertEquals("1.5 MB", Formatters.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.25 GB", Formatters.formatFileSize((2.25 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun friendlyCodecName_mapsAudioVideoAndSubtitles() {
        assertEquals("HEVC / H.265", Formatters.friendlyCodecName("video/hevc"))
        assertEquals("AV1", Formatters.friendlyCodecName("video/av01"))
        assertEquals("AC3", Formatters.friendlyCodecName("audio/ac3"))
        assertEquals("E-AC3", Formatters.friendlyCodecName("audio/eac3"))
        assertEquals("DTS", Formatters.friendlyCodecName("audio/vnd.dts"))
        assertEquals("TrueHD", Formatters.friendlyCodecName("audio/true-hd"))
        assertEquals("ASS/SSA", Formatters.friendlyCodecName("text/x-ssa"))
    }

    @Test
    fun formatDelayMs_formatsSignedSeconds() {
        assertEquals("0.0s", Formatters.formatDelayMs(0L))
        assertEquals("+0.5s", Formatters.formatDelayMs(500L))
        assertEquals("-1.2s", Formatters.formatDelayMs(-1200L))
    }
}
