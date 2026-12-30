package com.redplay.player.ui.library

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.Formatters
import com.redplay.player.ui.theme.RedPlayColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** In-memory LRU thumbnail cache keeping scrolling buttery at 120Hz. */
object VideoThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8_192, 49_152)
    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
fun VideoThumbnailCard(
    video: VideoItem,
    progressFraction: Float,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    showBadges: Boolean = true,
) {
    val context = LocalContext.current
    var bitmap by remember(video.contentUri) { mutableStateOf(VideoThumbnailCache.get(video.contentUri)) }

    LaunchedEffect(video.contentUri) {
        if (bitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                loadThumbnailSafe(context, video)
            }
            if (loaded != null) {
                VideoThumbnailCache.put(video.contentUri, loaded)
                bitmap = loaded
            }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(RedPlayColors.SurfaceCard),
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = RedPlayColors.TextMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        if (showBadges) {
            // Top-left resolution badge (4K / 1080p / 720p)
            video.resolutionBadge?.let { badge ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (badge == "4K") RedPlayColors.AccentRed else RedPlayColors.BadgeBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                    )
                }
            }

            // Bottom-right duration badge (tabular numbers)
            if (video.durationMs > 0L) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = if (progressFraction > 0.02f) 8.dp else 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(RedPlayColors.BadgeBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = Formatters.formatDurationBadge(video.durationMs),
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }

        // Watched progress crisp Red bar
        if (progressFraction > 0.02f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(0x66000000)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(RedPlayColors.AccentRed),
                )
            }
        }
    }
}

private fun loadThumbnailSafe(context: android.content.Context, video: VideoItem): Bitmap? {
    val uri = Uri.parse(video.contentUri)
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
            context.contentResolver.loadThumbnail(uri, Size(480, 270), null)
        } else {
            val mmr = MediaMetadataRetriever()
            try {
                if (uri.scheme == "file" && uri.path != null) {
                    mmr.setDataSource(uri.path)
                } else {
                    mmr.setDataSource(context, uri)
                }
                val frameUs = if (video.durationMs > 2_000L) 2_000_000L else 0L
                mmr.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                mmr.release()
            }
        }
    }.getOrNull()
}
