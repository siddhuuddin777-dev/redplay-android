package com.redplay.player.core.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.redplay.player.core.model.VideoFolder
import com.redplay.player.core.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fast local MediaStore video scanner grouping media by parent folder. */
class MediaLibraryScanner(private val context: Context) {

    suspend fun scanVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val displayNameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val widthIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateAddedIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val dateModIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketIdIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val pathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val size = cursor.getLong(sizeIdx)
                    if (size <= 0L) continue
                    val fileName = cursor.getString(displayNameIdx) ?: "Video_$id"
                    val title = cursor.getString(titleIdx)?.takeIf { it.isNotBlank() }
                        ?: fileName.substringBeforeLast('.')
                    val bucketId = cursor.getString(bucketIdIdx) ?: "root"
                    val folderName = cursor.getString(bucketNameIdx)?.takeIf { it.isNotBlank() } ?: "Internal"
                    val rawPath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
                    val folderPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath.trimEnd('/')
                    } else {
                        rawPath.substringBeforeLast('/', folderName)
                    }
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()

                    videos.add(
                        VideoItem(
                            id = contentUri,
                            contentUri = contentUri,
                            title = title,
                            fileName = fileName,
                            folderName = folderName,
                            bucketId = bucketId,
                            folderPath = folderPath.ifEmpty { folderName },
                            durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L),
                            sizeBytes = size,
                            width = cursor.getInt(widthIdx).coerceAtLeast(0),
                            height = cursor.getInt(heightIdx).coerceAtLeast(0),
                            mimeType = cursor.getString(mimeIdx) ?: "video/*",
                            dateAddedSec = cursor.getLong(dateAddedIdx),
                            dateModifiedSec = cursor.getLong(dateModIdx),
                        ),
                    )
                }
            }
        }
        videos
    }

    fun groupByFolder(videos: List<VideoItem>): List<VideoFolder> {
        return videos
            .groupBy { it.bucketId }
            .values
            .map { folderVideos ->
                val first = folderVideos.first()
                VideoFolder(
                    bucketId = first.bucketId,
                    name = first.folderName,
                    path = first.folderPath,
                    videos = folderVideos.sortedByDescending { it.dateModifiedSec },
                )
            }
            .sortedBy { it.name.lowercase() }
    }
}
