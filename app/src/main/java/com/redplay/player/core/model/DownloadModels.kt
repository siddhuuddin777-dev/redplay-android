package com.redplay.player.core.model

import java.util.Locale

enum class DownloadFormatKind {
    VIDEO,
    AUDIO,
    RAW,
}

data class DownloadFormatOption(
    val id: String,
    val formatSelector: String,
    val label: String,
    val detail: String,
    val ext: String,
    val height: Int = 0,
    val estimatedSizeBytes: Long = 0L,
    val kind: DownloadFormatKind = DownloadFormatKind.VIDEO,
    val isAudioExtract: Boolean = false,
    val audioExtractFormat: String? = null,
    val directStreamUrl: String? = null,
    val isDirectMediaLink: Boolean = false,
)

data class FetchedMediaInfo(
    val sourceUrl: String,
    val title: String,
    val extractor: String,
    val durationSec: Long,
    val thumbnailUrl: String?,
    val options: List<DownloadFormatOption>,
)

enum class DownloadTaskStatus {
    QUEUED,
    RUNNING,
    MERGING,
    COMPLETED,
    FAILED,
    CANCELED,
}

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val option: DownloadFormatOption,
    val status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    val progressPercent: Float = 0f,
    val speedLabel: String = "",
    val etaLabel: String = "",
    val savedUri: String? = null,
    val savedDisplayPath: String? = null,
    val errorMessage: String? = null,
)

/** Parsed metrics from a single yt-dlp progress output line. */
data class ParsedDownloadProgress(
    val percent: Float? = null,
    val speed: String? = null,
    val eta: String? = null,
    val merging: Boolean = false,
)

object YtDlpProgressParser {
    private val percentRegex = Regex("""(\d+(?:\.\d+)?)%""")
    private val speedRegex = Regex("""at\s+([~]?\s*\d+(?:\.\d+)?\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
    private val etaRegex = Regex("""ETA\s+(\d{1,2}:\d{2}(?::\d{2})?|Unknown)""", RegexOption.IGNORE_CASE)

    fun parseLine(line: String, fallbackPercent: Float = -1f, fallbackEtaSec: Long = -1L): ParsedDownloadProgress {
        val lower = line.lowercase(Locale.US)
        val merging = lower.contains("[merger]") || lower.contains("merging formats") ||
            lower.contains("[extractaudio]") || lower.contains("destination:") && lower.contains(".mp3")

        val pct = percentRegex.find(line)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?: fallbackPercent.takeIf { it >= 0f }
        val speed = speedRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
        val eta = etaRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { !it.equals("Unknown", ignoreCase = true) }
            ?: fallbackEtaSec.takeIf { it > 0L }?.let { formatEtaSeconds(it) }

        return ParsedDownloadProgress(
            percent = pct?.coerceIn(0f, 100f),
            speed = speed,
            eta = eta,
            merging = merging,
        )
    }

    fun formatEtaSeconds(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%02d:%02d", m, sec)
    }
}
