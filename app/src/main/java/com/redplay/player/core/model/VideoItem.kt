package com.redplay.player.core.model

/** Immutable representation of a local or vaulted video item. */
data class VideoItem(
    val id: String,
    val contentUri: String,
    val title: String,
    val fileName: String,
    val folderName: String,
    val bucketId: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val isVaulted: Boolean = false,
) {
    val resolutionBadge: String?
        get() {
            val maxDim = maxOf(width, height)
            val minDim = minOf(width, height)
            return when {
                maxDim >= 3800 || minDim >= 2100 -> "4K"
                maxDim >= 2500 || minDim >= 1400 -> "2K"
                maxDim >= 1900 || minDim >= 1000 -> "1080p"
                maxDim >= 1200 || minDim >= 700 -> "720p"
                minDim >= 480 -> "480p"
                else -> null
            }
        }

    val extensionBadge: String
        get() = fileName.substringAfterLast('.', "").uppercase().take(5).ifEmpty { "VID" }
}

/** Folder grouping shown on the Library home screen. */
data class VideoFolder(
    val bucketId: String,
    val name: String,
    val path: String,
    val videos: List<VideoItem>,
) {
    val videoCount: Int get() = videos.size
    val totalSizeBytes: Long get() = videos.sumOf { it.sizeBytes }
    val previewVideo: VideoItem? get() = videos.firstOrNull()
}

/** Persisted per-video playback state and track selections. */
data class VideoPlaybackState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val audioTrackId: String? = null,
    val audioLanguage: String? = null,
    val subtitleTrackId: String? = null,
    val subtitleLanguage: String? = null,
    val subtitleDelayMs: Long = 0L,
    val externalSubtitleUri: String? = null,
    val playbackSpeed: Float = 1.0f,
    val decoderChoice: DecoderChoice? = null,
    val completed: Boolean = false,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
