package com.redplay.player.downloader

import android.content.Context
import android.net.Uri
import com.redplay.player.core.model.DownloadFormatKind
import com.redplay.player.core.model.DownloadFormatOption
import com.redplay.player.core.model.DownloadTask
import com.redplay.player.core.model.FetchedMediaInfo
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Lazy-initialized wrapper around `youtubedl-android` (yt-dlp + FFmpeg bundled for arm64-v8a).
 * Supports 1000+ web sites (without artificial domain restrictions), direct MP4/MKV/M3U8 links,
 * audio extraction (MP3/M4A/Opus), stream-only URL resolution, and in-app yt-dlp updates.
 */
class YoutubeDlManager(private val context: Context) {

    private val initMutex = Mutex()

    @Volatile
    private var initialized = false

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _libraryRefreshEvent = MutableStateFlow(0)
    val libraryRefreshEvent: StateFlow<Int> = _libraryRefreshEvent.asStateFlow()

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (initialized) return@withContext
        initMutex.withLock {
            if (initialized) return@withLock
            YoutubeDL.getInstance().init(context.applicationContext)
            runCatching { FFmpeg.getInstance().init(context.applicationContext) }
            initialized = true
        }
    }

    fun getInstalledVersion(): String = runCatching {
        YoutubeDL.getInstance().versionName(context)
            ?: YoutubeDL.getInstance().version(context)
            ?: "0.18.1 bundled"
    }.getOrDefault("Not initialized yet")

    suspend fun updateYtDlp(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val status = YoutubeDL.getInstance()
                .updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
            val version = getInstalledVersion()
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Updated yt-dlp to $version"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is up to date ($version)"
                null -> "yt-dlp version: $version"
            }
        }
    }

    suspend fun fetchMediaInfo(rawUrl: String): Result<FetchedMediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = rawUrl.trim()
            require(url.startsWith("http://", true) || url.startsWith("https://", true)) {
                "Enter a valid http:// or https:// URL"
            }

            // Fast-path if the user pasted an obvious direct media link (.mp4/.mkv/.webm/.m3u8)
            val directInfo = tryDirectLinkFallback(url)
            if (directInfo != null && isDirectMediaExtension(url)) {
                return@runCatching directInfo
            }

            ensureInitialized()
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--no-check-certificates")
            }
            val info: VideoInfo = YoutubeDL.getInstance().getInfo(request)
            val options = buildFormatOptions(info, url)
            FetchedMediaInfo(
                sourceUrl = url,
                title = info.title?.takeIf { it.isNotBlank() }
                    ?: info.fulltitle?.takeIf { it.isNotBlank() }
                    ?: Uri.parse(url).lastPathSegment?.substringBefore('?')
                    ?: "Video",
                extractor = info.extractorKey ?: info.extractor ?: "Web",
                durationSec = info.duration.toLong().coerceAtLeast(0L),
                thumbnailUrl = info.thumbnail,
                options = options,
            )
        }.recoverCatching { err ->
            // Fallback for direct media URLs without standard extension (e.g., CDN download endpoints)
            val fallback = tryDirectLinkFallback(rawUrl.trim())
            fallback ?: throw err
        }
    }

    suspend fun resolveStreamUrl(url: String, option: DownloadFormatOption): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!option.directStreamUrl.isNullOrBlank()) return@runCatching option.directStreamUrl
            if (option.isDirectMediaLink) return@runCatching url
            ensureInitialized()
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("-g")
                addOption("-f", if (option.isAudioExtract) "bestaudio/best" else "best[ext=mp4]/best")
            }
            val response = YoutubeDL.getInstance().execute(request)
            val firstLine = response.out.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            firstLine ?: error("Could not resolve direct stream link")
        }
    }

    fun upsertTask(task: DownloadTask) {
        val current = _tasks.value.toMutableList()
        val idx = current.indexOfFirst { it.id == task.id }
        if (idx >= 0) current[idx] = task else current.add(0, task)
        _tasks.value = current.take(25)
    }

    fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        val current = _tasks.value.toMutableList()
        val idx = current.indexOfFirst { it.id == taskId }
        if (idx >= 0) {
            current[idx] = transform(current[idx])
            _tasks.value = current
        }
    }

    fun getTask(taskId: String): DownloadTask? = _tasks.value.firstOrNull { it.id == taskId }

    fun notifyLibraryRefresh() {
        _libraryRefreshEvent.value++
    }

    fun cancelProcess(taskId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(taskId) }
    }

    private fun buildFormatOptions(info: VideoInfo, url: String): List<DownloadFormatOption> {
        val rawFormats = info.formats.orEmpty()
        val results = mutableListOf<DownloadFormatOption>()

        val bestAudio = rawFormats
            .filter { hasAudio(it) && !hasVideo(it) }
            .maxByOrNull { maxOf(it.abr, it.tbr) }
        val bestAudioSize = estimateFormatBytes(bestAudio, info.duration.toLong())

        // Always include Best Quality smart merge option first
        val bestVideo = rawFormats.filter { hasVideo(it) }.maxByOrNull { it.height * 10_000 + it.tbr }
        val bestVideoSize = estimateFormatBytes(bestVideo, info.duration.toLong())
        val bestCombinedSize = when {
            bestVideo != null && hasAudio(bestVideo) -> bestVideoSize
            bestVideoSize > 0L -> bestVideoSize + bestAudioSize
            else -> 0L
        }
        val bestHeight = bestVideo?.height ?: info.height
        results.add(
            DownloadFormatOption(
                id = "best_video",
                formatSelector = "bestvideo+bestaudio/best",
                label = if (bestHeight > 0) "Best Quality (${resolutionLabel(bestHeight)})" else "Best Quality",
                detail = "Auto-merged video + audio (MP4)",
                ext = "mp4",
                height = bestHeight,
                estimatedSizeBytes = bestCombinedSize,
                kind = DownloadFormatKind.VIDEO,
                directStreamUrl = info.url ?: bestVideo?.takeIf { hasAudio(it) }?.url,
            ),
        )

        // Deduplicated video resolutions (4K, 2K, 1080p, 720p, 480p, 360p, ...)
        val videoByHeight = rawFormats
            .filter { hasVideo(it) && it.height >= 144 }
            .groupBy { it.height }
            .entries
            .sortedByDescending { it.key }

        for ((height, candidates) in videoByHeight) {
            // Prefer MP4/H.264 or combined streams with known file size
            val pick = candidates.maxWithOrNull(
                compareBy<VideoFormat>(
                    { hasAudio(it) },
                    { it.ext.equals("mp4", true) },
                    { it.tbr },
                    { estimateFormatBytes(it, info.duration.toLong()) },
                ),
            ) ?: continue

            val fId = pick.formatId ?: continue
            val isMuxed = hasAudio(pick)
            val pickSize = estimateFormatBytes(pick, info.duration.toLong())
            val estSize = when {
                isMuxed -> pickSize
                pickSize > 0L -> pickSize + bestAudioSize
                else -> 0L
            }
            val fpsText = if (pick.fps >= 45) " ${pick.fps}fps" else ""
            val vcodec = pick.vcodec?.substringBefore('.')?.uppercase(Locale.US)?.takeIf { it != "NONE" } ?: "VIDEO"
            val detail = buildString {
                append(pick.ext?.uppercase(Locale.US) ?: "MP4")
                append(fpsText)
                append(" • ")
                append(vcodec)
                if (!isMuxed) append(" + Audio")
            }

            results.add(
                DownloadFormatOption(
                    id = "v_${height}_$fId",
                    formatSelector = if (isMuxed) "$fId/best[height<=$height]" else "$fId+bestaudio/best[height<=$height]",
                    label = resolutionLabel(height),
                    detail = detail,
                    ext = "mp4",
                    height = height,
                    estimatedSizeBytes = estSize,
                    kind = DownloadFormatKind.VIDEO,
                    directStreamUrl = if (isMuxed) pick.url else null,
                ),
            )
        }

        // Audio-only extracted presets (MP3, M4A, Opus)
        results.add(
            DownloadFormatOption(
                id = "audio_mp3",
                formatSelector = "bestaudio/best",
                label = "MP3 Audio",
                detail = "FFmpeg extracted • Best quality",
                ext = "mp3",
                estimatedSizeBytes = bestAudioSize,
                kind = DownloadFormatKind.AUDIO,
                isAudioExtract = true,
                audioExtractFormat = "mp3",
                directStreamUrl = bestAudio?.url,
            ),
        )
        results.add(
            DownloadFormatOption(
                id = "audio_m4a",
                formatSelector = "bestaudio[ext=m4a]/bestaudio/best",
                label = "M4A Audio",
                detail = "AAC • Crisp & compact",
                ext = "m4a",
                estimatedSizeBytes = bestAudioSize,
                kind = DownloadFormatKind.AUDIO,
                isAudioExtract = true,
                audioExtractFormat = "m4a",
                directStreamUrl = bestAudio?.url,
            ),
        )
        results.add(
            DownloadFormatOption(
                id = "audio_opus",
                formatSelector = "bestaudio[acodec*=opus]/bestaudio/best",
                label = "Opus Audio",
                detail = "High-efficiency WebM/Opus",
                ext = "opus",
                estimatedSizeBytes = bestAudioSize,
                kind = DownloadFormatKind.AUDIO,
                isAudioExtract = true,
                audioExtractFormat = "opus",
                directStreamUrl = bestAudio?.url,
            ),
        )

        // Include raw individual formats under RAW tab (all streams returned by yt-dlp)
        rawFormats
            .filter { !it.formatId.isNullOrBlank() }
            .sortedByDescending { it.height * 10_000 + it.tbr }
            .take(30)
            .forEach { f ->
                val fId = f.formatId ?: return@forEach
                val size = estimateFormatBytes(f, info.duration.toLong())
                val vLabel = when {
                    hasVideo(f) && hasAudio(f) -> "${f.height}p A/V"
                    hasVideo(f) -> "${f.height}p Video"
                    hasAudio(f) -> "Audio ${if (f.abr > 0) "${f.abr}k" else ""}".trim()
                    else -> f.formatNote ?: fId
                }
                results.add(
                    DownloadFormatOption(
                        id = "raw_$fId",
                        formatSelector = fId,
                        label = "$vLabel (#$fId)",
                        detail = "${f.ext?.uppercase(Locale.US) ?: "?"} • v:${f.vcodec ?: "none"} a:${f.acodec ?: "none"}",
                        ext = f.ext ?: "mp4",
                        height = f.height,
                        estimatedSizeBytes = size,
                        kind = DownloadFormatKind.RAW,
                        directStreamUrl = f.url,
                    ),
                )
            }

        return results
    }

    private fun tryDirectLinkFallback(url: String): FetchedMediaInfo? {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null
        val pathName = Uri.parse(url).lastPathSegment?.substringBefore('?') ?: "Media"
        val ext = pathName.substringAfterLast('.', "").lowercase(Locale.US)
        val isAudio = ext in setOf("mp3", "m4a", "aac", "flac", "opus", "ogg", "wav")
        val isVideoOrHls = ext in setOf("mp4", "mkv", "avi", "mov", "webm", "m3u8", "ts", "flv", "m4v")

        if (!isVideoOrHls && !isAudio) return null
        val contentLength = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
            }
            conn.contentLengthLong.also { conn.disconnect() }
        }.getOrDefault(0L).coerceAtLeast(0L)

        val opt = DownloadFormatOption(
            id = "direct_$ext",
            formatSelector = "best",
            label = if (ext == "m3u8") "HLS Stream → MP4" else "Direct ${ext.uppercase(Locale.US)}",
            detail = "Direct media URL",
            ext = if (ext == "m3u8") "mp4" else ext.ifEmpty { "mp4" },
            estimatedSizeBytes = contentLength,
            kind = if (isAudio) DownloadFormatKind.AUDIO else DownloadFormatKind.VIDEO,
            directStreamUrl = url,
            isDirectMediaLink = true,
        )
        return FetchedMediaInfo(
            sourceUrl = url,
            title = pathName.substringBeforeLast('.').ifEmpty { "Stream" },
            extractor = "Direct",
            durationSec = 0L,
            thumbnailUrl = null,
            options = listOf(opt),
        )
    }

    private fun isDirectMediaExtension(url: String): Boolean {
        val ext = Uri.parse(url).lastPathSegment?.substringBefore('?')?.substringAfterLast('.', "")?.lowercase(Locale.US)
        return ext in setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "mp3", "m4a", "flac", "opus")
    }

    private fun hasVideo(f: VideoFormat): Boolean = !f.vcodec.isNullOrBlank() && f.vcodec != "none"
    private fun hasAudio(f: VideoFormat): Boolean = !f.acodec.isNullOrBlank() && f.acodec != "none"

    private fun estimateFormatBytes(f: VideoFormat?, durationSec: Long): Long {
        if (f == null) return 0L
        if (f.fileSize > 0L) return f.fileSize
        if (f.fileSizeApproximate > 0L) return f.fileSizeApproximate
        if (f.tbr > 0 && durationSec > 0L) {
            return ((f.tbr.toLong() * 1000L) / 8L) * durationSec
        }
        if (f.abr > 0 && durationSec > 0L) {
            return ((f.abr.toLong() * 1000L) / 8L) * durationSec
        }
        return 0L
    }

    private fun resolutionLabel(height: Int): String = when {
        height >= 2160 -> "4K (2160p)"
        height >= 1440 -> "2K (1440p)"
        height >= 1080 -> "1080p HD"
        height >= 720 -> "720p HD"
        height >= 480 -> "480p SD"
        height >= 360 -> "360p"
        height > 0 -> "${height}p"
        else -> "Best"
    }
}
