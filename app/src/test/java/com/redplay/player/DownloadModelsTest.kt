package com.redplay.player

import com.redplay.player.core.model.YtDlpProgressParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadModelsTest {

    @Test
    fun parseLine_extractsPercentSpeedAndEta() {
        val line = "[download]  42.3% of ~ 125.40MiB at    4.21MiB/s ETA 00:18"
        val parsed = YtDlpProgressParser.parseLine(line)

        assertEquals(42.3f, parsed.percent ?: -1f, 0.01f)
        assertEquals("4.21MiB/s", parsed.speed)
        assertEquals("00:18", parsed.eta)
        assertFalse(parsed.merging)
    }

    @Test
    fun parseLine_usesFallbackEtaAndHandlesUnknown() {
        val line = "[download]  88.0% of  100.00MiB at 12.00MiB/s ETA Unknown"
        val parsed = YtDlpProgressParser.parseLine(line, fallbackPercent = 50f, fallbackEtaSec = 95L)

        assertEquals(88.0f, parsed.percent ?: -1f, 0.01f)
        assertEquals("12.00MiB/s", parsed.speed)
        assertEquals("01:35", parsed.eta)
    }

    @Test
    fun parseLine_detectsMergingAndAudioExtract() {
        val merge = YtDlpProgressParser.parseLine("[Merger] Merging formats into \"video.mp4\"")
        assertTrue(merge.merging)

        val audio = YtDlpProgressParser.parseLine("[ExtractAudio] Destination: song.mp3")
        assertTrue(audio.merging)

        val plain = YtDlpProgressParser.parseLine("[info] Extracting metadata")
        assertFalse(plain.merging)
        assertNull(plain.percent)
    }

    @Test
    fun formatEtaSeconds_formatsHoursWhenNeeded() {
        assertEquals("00:05", YtDlpProgressParser.formatEtaSeconds(5L))
        assertEquals("02:15", YtDlpProgressParser.formatEtaSeconds(135L))
        assertEquals("1:01:02", YtDlpProgressParser.formatEtaSeconds(3662L))
    }
}
