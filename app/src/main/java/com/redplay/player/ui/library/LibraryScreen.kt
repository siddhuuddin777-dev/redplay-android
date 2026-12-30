package com.redplay.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.VideoFolder
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.model.VideoPlaybackState
import com.redplay.player.core.util.Formatters
import com.redplay.player.downloader.YoutubeDlManager
import com.redplay.player.ui.theme.RedPlayColors

/** Pure #000000 AMOLED Library home with Recent strip, Folders list/grid, search, Ultimate Downloader, vault, and settings. */
@Composable
fun LibraryScreen(
    folders: List<VideoFolder>,
    recentVideos: List<VideoItem>,
    videoStates: Map<String, VideoPlaybackState>,
    lastPlayedUri: String?,
    youtubeDlManager: YoutubeDlManager,
    hasStoragePermission: Boolean,
    isScanning: Boolean,
    useGridForFolders: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenFolder: (VideoFolder) -> Unit,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    onPlayNetworkUrl: (String, String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showDownloaderDialog by remember { mutableStateOf(false) }

    val filteredFolders = remember(folders, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) folders
        else folders.filter { f ->
            f.name.lowercase().contains(q) || f.videos.any { it.fileName.lowercase().contains(q) }
        }
    }

    val searchMatchingVideos = remember(folders, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else folders.flatMap { it.videos }.filter { it.fileName.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RedPlayColors.PureBlack)
            .statusBarsPadding(),
    ) {
        // Minimal AMOLED Top Bar (zero OTT/social tabs, zero ads)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search videos or folders…", color = RedPlayColors.TextMuted, fontSize = 14.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedPlayColors.AccentRed,
                        unfocusedBorderColor = RedPlayColors.MatteDivider,
                        cursorColor = RedPlayColors.AccentRed,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    searchQuery = ""
                    searchOpen = false
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = Color.White)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "RedPlay",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(RedPlayColors.AccentRed),
                    )
                }

                IconButton(onClick = { showDownloaderDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Ultimate Downloader",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { searchOpen = true }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                }
                IconButton(onClick = onToggleGrid) {
                    Icon(
                        imageVector = if (useGridForFolders) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "Toggle folder layout",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onOpenVault) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Privacy folder", tint = RedPlayColors.AccentRed)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
        }

        if (!hasStoragePermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = RedPlayColors.AccentRed,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Access your local videos",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "RedPlay only requests video storage permission to list your folders offline. No ads, no tracking, no uploads.",
                        color = RedPlayColors.TextSecondary,
                        fontSize = 13.sp,
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = RedPlayColors.AccentRed),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Allow Video Access", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else if (isScanning && folders.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = RedPlayColors.AccentRed)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                // Search results mode
                if (searchQuery.isNotBlank()) {
                    item {
                        SectionHeader("Videos (${searchMatchingVideos.size})")
                    }
                    items(searchMatchingVideos, key = { it.id }) { video ->
                        val idx = searchMatchingVideos.indexOf(video)
                        val progress = videoStates[video.contentUri]?.progressFraction ?: 0f
                        VideoRowItem(
                            video = video,
                            progressFraction = progress,
                            isLastPlayed = video.contentUri == lastPlayedUri,
                            onClick = { onPlayVideo(searchMatchingVideos, idx) },
                        )
                    }
                } else {
                    // Recent Videos strip
                    if (recentVideos.isNotEmpty()) {
                        item {
                            SectionHeader("Recent Videos")
                        }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recentVideos, key = { it.id }) { video ->
                                    val idx = recentVideos.indexOf(video)
                                    val progress = videoStates[video.contentUri]?.progressFraction ?: 0f
                                    val isLastPlayed = video.contentUri == lastPlayedUri
                                    Column(
                                        modifier = Modifier
                                            .width(172.dp)
                                            .clickable { onPlayVideo(recentVideos, idx) },
                                    ) {
                                        VideoThumbnailCard(
                                            video = video,
                                            progressFraction = progress,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f),
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = video.title,
                                            color = if (isLastPlayed) RedPlayColors.AccentRed else RedPlayColors.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (isLastPlayed) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            if (isLastPlayed) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(RedPlayColors.AccentRedDim)
                                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        text = "RESUME",
                                                        color = RedPlayColors.AccentRed,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 0.3.sp,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = video.folderName,
                                                color = RedPlayColors.TextMuted,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }

                    // Folders Header
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Folders (${filteredFolders.size})",
                                color = RedPlayColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            )
                            IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Rescan",
                                    tint = RedPlayColors.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (filteredFolders.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No local videos found on this device.",
                                    color = RedPlayColors.TextSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    } else if (useGridForFolders) {
                        val rows = filteredFolders.chunked(2)
                        items(rows.size) { rowIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rows[rowIdx].forEach { folder ->
                                    FolderGridCard(
                                        folder = folder,
                                        onClick = { onOpenFolder(folder) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rows[rowIdx].size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(filteredFolders, key = { it.bucketId }) { folder ->
                            FolderListRow(
                                folder = folder,
                                onClick = { onOpenFolder(folder) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDownloaderDialog) {
        UltimateDownloaderDialog(
            manager = youtubeDlManager,
            onPlayStream = onPlayNetworkUrl,
            onDismiss = { showDownloaderDialog = false },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        color = RedPlayColors.TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun FolderListRow(
    folder: VideoFolder,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val preview = folder.previewVideo
        if (preview != null) {
            VideoThumbnailCard(
                video = preview,
                progressFraction = 0f,
                showBadges = false,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .width(78.dp)
                    .height(48.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RedPlayColors.SurfaceCard),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = RedPlayColors.AccentRed)
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                color = RedPlayColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${folder.videoCount} video${if (folder.videoCount == 1) "" else "s"} • ${Formatters.formatFileSize(folder.totalSizeBytes)}",
                color = RedPlayColors.TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun FolderGridCard(
    folder: VideoFolder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(RedPlayColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        val preview = folder.previewVideo
        if (preview != null) {
            VideoThumbnailCard(
                video = preview,
                progressFraction = 0f,
                showBadges = false,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = folder.name,
            color = RedPlayColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${folder.videoCount} • ${Formatters.formatFileSize(folder.totalSizeBytes)}",
            color = RedPlayColors.TextSecondary,
            fontSize = 11.sp,
        )
    }
}

@Composable
fun VideoRowItem(
    video: VideoItem,
    progressFraction: Float,
    onClick: () -> Unit,
    isLastPlayed: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoThumbnailCard(
            video = video,
            progressFraction = progressFraction,
            modifier = Modifier
                .width(126.dp)
                .height(72.dp),
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = if (isLastPlayed) RedPlayColors.AccentRed else RedPlayColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (isLastPlayed) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isLastPlayed) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(RedPlayColors.AccentRedDim)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = if (progressFraction > 0.02f) "RESUME" else "LAST",
                            color = RedPlayColors.AccentRed,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(RedPlayColors.SurfaceElevated)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = video.extensionBadge,
                        color = RedPlayColors.TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = Formatters.formatFileSize(video.sizeBytes),
                    color = RedPlayColors.TextSecondary,
                    fontSize = 11.sp,
                )
            }
        }

        if (trailing != null) {
            trailing()
        }
    }
}
