package com.redplay.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.redplay.player.core.model.DownloadFormatKind
import com.redplay.player.core.model.DownloadFormatOption
import com.redplay.player.core.model.DownloadTask
import com.redplay.player.core.model.DownloadTaskStatus
import com.redplay.player.core.model.FetchedMediaInfo
import com.redplay.player.core.util.Formatters
import com.redplay.player.downloader.DownloadService
import com.redplay.player.downloader.YoutubeDlManager
import com.redplay.player.ui.theme.RedPlayColors
import com.redplay.player.ui.theme.applyFrostedBlurIfSupported
import kotlinx.coroutines.launch

private enum class FormatTab(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    ALL("All"),
}

/**
 * Pure AMOLED / matte frosted Ultimate Downloader dialog powered by `youtubedl-android` (yt-dlp + FFmpeg).
 * Fetches all available video & audio formats with size estimates, Download button, Stream Only option,
 * and live active download progress bars.
 */
@Composable
fun UltimateDownloaderDialog(
    manager: YoutubeDlManager,
    onPlayStream: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val tasks by manager.tasks.collectAsState()

    var urlInput by remember { mutableStateOf("") }
    var isFetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var mediaInfo by remember { mutableStateOf<FetchedMediaInfo?>(null) }
    var selectedTab by remember { mutableStateOf(FormatTab.VIDEO) }
    var resolvingStreamId by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        dialogWindow?.applyFrostedBlurIfSupported(24f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(RedPlayColors.FrostedSheetTint)
                .padding(18.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Ultimate Downloader",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "yt-dlp + FFmpeg • Videos, HLS & Audio",
                            color = RedPlayColors.TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = RedPlayColors.TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // URL input + Paste/Clear
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        fetchError = null
                    },
                    placeholder = {
                        Text(
                            "Paste any video, playlist, or .m3u8 URL…",
                            color = RedPlayColors.TextMuted,
                            fontSize = 13.sp,
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (urlInput.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        urlInput = ""
                                        mediaInfo = null
                                        fetchError = null
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = RedPlayColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotEmpty()) urlInput = pasted
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = RedPlayColors.AccentRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedPlayColors.AccentRed,
                        unfocusedBorderColor = RedPlayColors.MatteDivider,
                        cursorColor = RedPlayColors.AccentRed,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Primary Fetch Formats + secondary direct Stream Only button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.isEmpty()) {
                                fetchError = "Paste a URL first"
                                return@Button
                            }
                            isFetching = true
                            fetchError = null
                            mediaInfo = null
                            scope.launch {
                                manager.fetchMediaInfo(trimmed)
                                    .onSuccess { info ->
                                        mediaInfo = info
                                        selectedTab = if (info.options.any { it.kind == DownloadFormatKind.VIDEO }) {
                                            FormatTab.VIDEO
                                        } else {
                                            FormatTab.AUDIO
                                        }
                                    }
                                    .onFailure { err ->
                                        fetchError = err.message?.take(180) ?: "Failed to fetch formats"
                                    }
                                isFetching = false
                            }
                        },
                        enabled = !isFetching,
                        colors = ButtonDefaults.buttonColors(containerColor = RedPlayColors.AccentRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Fetching…", color = Color.White, fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fetch Formats", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    TextButton(
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                                onPlayStream(trimmed, trimmed.substringAfterLast('/').substringBefore('?').ifEmpty { "Stream" })
                                onDismiss()
                            } else {
                                fetchError = "Enter a valid http/https stream URL"
                            }
                        },
                    ) {
                        Text("Stream Only", color = RedPlayColors.TextSecondary, fontSize = 12.sp)
                    }
                }

                if (fetchError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = fetchError.orEmpty(),
                        color = RedPlayColors.AccentRed,
                        fontSize = 12.sp,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable formats & active downloads area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    val info = mediaInfo
                    if (info != null) {
                        // Media summary card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(RedPlayColors.SurfaceCard)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = info.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append(info.extractor)
                                    if (info.durationSec > 0L) {
                                        append(" • ")
                                        append(Formatters.formatDurationBadge(info.durationSec * 1000L))
                                    }
                                    append(" • Saves to RedPlay folder")
                                },
                                color = RedPlayColors.TextSecondary,
                                fontSize = 11.sp,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Format filter tabs (Video / Audio / All)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FormatTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) RedPlayColors.AccentRed else RedPlayColors.SurfaceCard)
                                        .clickable { selectedTab = tab }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val shown = when (selectedTab) {
                            FormatTab.VIDEO -> info.options.filter { it.kind == DownloadFormatKind.VIDEO }
                            FormatTab.AUDIO -> info.options.filter { it.kind == DownloadFormatKind.AUDIO }
                            FormatTab.ALL -> info.options
                        }

                        shown.forEach { opt ->
                            FormatOptionRow(
                                option = opt,
                                isResolvingStream = resolvingStreamId == opt.id,
                                onDownload = {
                                    DownloadService.enqueue(context, info.sourceUrl, info.title, opt)
                                },
                                onStream = {
                                    resolvingStreamId = opt.id
                                    scope.launch {
                                        manager.resolveStreamUrl(info.sourceUrl, opt)
                                            .onSuccess { direct ->
                                                resolvingStreamId = null
                                                onPlayStream(direct, info.title)
                                                onDismiss()
                                            }
                                            .onFailure { err ->
                                                resolvingStreamId = null
                                                fetchError = err.message ?: "Stream resolution failed"
                                            }
                                    }
                                },
                            )
                        }
                    }

                    if (tasks.isNotEmpty()) {
                        if (mediaInfo != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = RedPlayColors.MatteDivider, thickness = 0.5.dp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Downloads",
                            color = RedPlayColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        tasks.forEach { task ->
                            DownloadTaskRow(
                                task = task,
                                onCancel = { DownloadService.cancel(context, task.id) },
                                onPlay = {
                                    val uri = task.savedUri
                                    if (!uri.isNullOrBlank()) {
                                        onPlayStream(uri, task.title)
                                        onDismiss()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatOptionRow(
    option: DownloadFormatOption,
    isResolvingStream: Boolean,
    onDownload: () -> Unit,
    onStream: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(RedPlayColors.SurfaceCard)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (option.kind == DownloadFormatKind.AUDIO) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
            contentDescription = null,
            tint = RedPlayColors.AccentRed,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sizeText = if (option.estimatedSizeBytes > 0L) {
                " • ~${Formatters.formatFileSize(option.estimatedSizeBytes)}"
            } else ""
            Text(
                text = option.detail + sizeText,
                color = RedPlayColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (option.kind != DownloadFormatKind.AUDIO) {
            IconButton(
                onClick = onStream,
                enabled = !isResolvingStream,
                modifier = Modifier.size(34.dp),
            ) {
                if (isResolvingStream) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Stream only", tint = RedPlayColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(RedPlayColors.AccentRed)
                .clickable(onClick = onDownload)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text("Save", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    onCancel: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(RedPlayColors.SurfaceCard)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = task.title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            when (task.status) {
                DownloadTaskStatus.QUEUED, DownloadTaskStatus.RUNNING, DownloadTaskStatus.MERGING -> {
                    Text(
                        text = "Cancel",
                        color = RedPlayColors.AccentRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onCancel),
                    )
                }
                DownloadTaskStatus.COMPLETED -> {
                    Text(
                        text = "Play",
                        color = RedPlayColors.AccentRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onPlay),
                    )
                }
                DownloadTaskStatus.FAILED -> {
                    Text("Failed", color = RedPlayColors.AccentRed, fontSize = 11.sp)
                }
                DownloadTaskStatus.CANCELED -> {
                    Text("Canceled", color = RedPlayColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        if (task.status == DownloadTaskStatus.RUNNING || task.status == DownloadTaskStatus.MERGING) {
            LinearProgressIndicator(
                progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                color = RedPlayColors.AccentRed,
                trackColor = Color(0x33FFFFFF),
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        val statusText = when (task.status) {
            DownloadTaskStatus.QUEUED -> "Queued • ${task.option.label}"
            DownloadTaskStatus.RUNNING -> buildString {
                append("${task.progressPercent.toInt()}%")
                if (task.speedLabel.isNotBlank()) append(" • ${task.speedLabel}")
                if (task.etaLabel.isNotBlank()) append(" • ETA ${task.etaLabel}")
            }
            DownloadTaskStatus.MERGING -> "Merging with FFmpeg…"
            DownloadTaskStatus.COMPLETED -> "Saved: ${task.savedDisplayPath ?: "RedPlay"}"
            DownloadTaskStatus.FAILED -> task.errorMessage ?: "Download failed"
            DownloadTaskStatus.CANCELED -> "Canceled"
        }
        Text(
            text = statusText,
            style = TextStyle(
                color = RedPlayColors.TextSecondary,
                fontSize = 10.sp,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
