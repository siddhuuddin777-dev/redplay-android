package com.redplay.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.VideoFolder
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.model.VideoPlaybackState
import com.redplay.player.ui.theme.RedPlayColors

private enum class VideoSortMode(val label: String) {
    RECENT("Newest"),
    NAME("Name"),
    SIZE("Size"),
}

@Composable
fun FolderDetailScreen(
    folder: VideoFolder,
    videoStates: Map<String, VideoPlaybackState>,
    lastPlayedUri: String?,
    onBack: () -> Unit,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    onMoveToVault: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
) {
    var sortMode by remember { mutableStateOf(VideoSortMode.RECENT) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val sortedVideos = remember(folder.videos, sortMode) {
        when (sortMode) {
            VideoSortMode.RECENT -> folder.videos.sortedByDescending { it.dateModifiedSec }
            VideoSortMode.NAME -> folder.videos.sortedBy { it.title.lowercase() }
            VideoSortMode.SIZE -> folder.videos.sortedByDescending { it.sizeBytes }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RedPlayColors.PureBlack)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${sortedVideos.size} videos • ${sortMode.label}",
                    color = RedPlayColors.TextSecondary,
                    fontSize = 11.sp,
                )
            }
            IconButton(onClick = { sortMenuOpen = true }) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = Color.White)
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                    modifier = Modifier.background(RedPlayColors.SurfaceElevated),
                ) {
                    VideoSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = mode.label,
                                    color = if (mode == sortMode) RedPlayColors.AccentRed else Color.White,
                                )
                            },
                            onClick = {
                                sortMode = mode
                                sortMenuOpen = false
                            },
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            itemsIndexed(sortedVideos, key = { _, item -> item.id }) { idx, video ->
                val progress = videoStates[video.contentUri]?.progressFraction ?: 0f
                var menuOpen by remember { mutableStateOf(false) }

                VideoRowItem(
                    video = video,
                    progressFraction = progress,
                    isLastPlayed = video.contentUri == lastPlayedUri,
                    onClick = { onPlayVideo(sortedVideos, idx) },
                    trailing = {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = "Options",
                                tint = RedPlayColors.TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                modifier = Modifier.background(RedPlayColors.SurfaceElevated),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        onPlayVideo(sortedVideos, idx)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Move to Privacy Folder", color = Color.White) },
                                    onClick = {
                                        menuOpen = false
                                        onMoveToVault(video)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = RedPlayColors.AccentRed) },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteVideo(video)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}
