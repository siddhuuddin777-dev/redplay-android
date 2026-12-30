package com.redplay.player.core.util

import java.util.Locale
import kotlin.math.abs

object Formatters {

    /**
     * Formats milliseconds as HH:MM:SS (always padded for tabular `tnum` stability in the player bar).
     */
    fun formatDurationFull(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    /** Compact duration badge for library thumbnails (`01:42:10` or `08:15`). */
    fun formatDurationBadge(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /** Signed seek preview delta (`+00:15`, `-01:05`). */
    fun formatSeekDelta(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        val totalSec = abs(deltaMs) / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%s%d:%02d:%02d", sign, hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%s%02d:%02d", sign, minutes, seconds)
        }
    }

    /** Human-readable file size. */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /** Maps Media3 MIME types to crisp short codec tags. */
    fun friendlyCodecName(mimeType: String?): String = when (mimeType?.lowercase(Locale.US)) {
        null, "" -> "Unknown"
        "video/hevc", "video/h265" -> "HEVC / H.265"
        "video/avc", "video/h264" -> "H.264 / AVC"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/mpeg" -> "MPEG-2"
        "video/mp4v-es" -> "MPEG-4"
        "audio/ac3" -> "AC3"
        "audio/eac3", "audio/eac3-joc" -> "E-AC3"
        "audio/vnd.dts" -> "DTS"
        "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/true-hd" -> "TrueHD"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/alac" -> "ALAC"
        "audio/raw" -> "PCM"
        "text/x-ssa", "text/x-ass" -> "ASS/SSA"
        "application/x-subrip" -> "SRT"
        "text/vtt" -> "WebVTT"
        "application/pgs" -> "PGS"
        "application/vobsub" -> "VobSub"
        "application/dvbsubs" -> "DVB"
        else -> mimeType.substringAfter('/').uppercase(Locale.US)
    }

    fun formatChannels(channelCount: Int?): String = when (channelCount) {
        null, 0 -> ""
        1 -> "Mono"
        2 -> "2.0"
        6 -> "5.1"
        8 -> "7.1"
        else -> "${channelCount}ch"
    }

    fun formatLanguageName(langCode: String?): String {
        if (langCode.isNullOrBlank() || langCode == "und") return "Undetermined"
        return runCatching {
            val locale = Locale.forLanguageTag(langCode.replace('_', '-'))
            locale.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() } ?: langCode.uppercase(Locale.US)
        }.getOrDefault(langCode.uppercase(Locale.US))
    }

    /** Formats offset in milliseconds (`+0.5s`, `-1.2s`, `0.0s`). */
    fun formatDelayMs(delayMs: Long): String {
        val sec = delayMs / 1000.0
        return if (delayMs == 0L) "0.0s"
        else String.format(Locale.US, "%+.1fs", sec)
    }
}
