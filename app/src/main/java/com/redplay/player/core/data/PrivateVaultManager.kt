package com.redplay.player.core.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.redplay.player.core.model.VideoItem
import com.redplay.player.core.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Manages the optional Privacy / Lock Folder:
 * - Stores only a salted SHA-256 hash of the user's PIN (never plaintext).
 * - Copies/moves selected videos into app-internal `filesDir/private_vault/` so gallery apps cannot see them.
 * - Allows restoring vaulted videos back to Movies/RedPlay at any time.
 */
class PrivateVaultManager(private val context: Context) {
    private val vaultDir = File(context.filesDir, "private_vault").apply {
        mkdirs()
        ensureNoMedia(this)
    }
    private val indexFile = File(vaultDir, "index.json")
    private val pinPrefs = context.getSharedPreferences("redplay_vault", Context.MODE_PRIVATE)

    private fun ensureNoMedia(dir: File = vaultDir) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val noMedia = File(dir, ".nomedia")
            if (!noMedia.exists()) noMedia.createNewFile()
        }
    }

    fun hasPin(): Boolean = !pinPrefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(pin: String) {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) { "PIN must be 4–8 digits" }
        pinPrefs.edit().putString(KEY_PIN_HASH, SecurityUtils.hashPin(pin)).apply()
    }

    fun verifyPin(pin: String): Boolean =
        SecurityUtils.verifyPin(pin, pinPrefs.getString(KEY_PIN_HASH, null))

    fun clearPin() {
        pinPrefs.edit().remove(KEY_PIN_HASH).apply()
    }

    /** Returns source URIs of videos moved to the vault so they stay hidden from public lists & search. */
    suspend fun getHiddenSourceUris(): Set<String> = withContext(Dispatchers.IO) {
        val entries = readIndexArray()
        buildSet {
            for (i in 0 until entries.length()) {
                val obj = entries.optJSONObject(i) ?: continue
                val src = obj.optString("sourceUri")
                if (src.isNotBlank()) add(src)
            }
        }
    }

    suspend fun listVaultVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureNoMedia()
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val array = JSONArray(indexFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val fileName = obj.getString("vaultFile")
                    val target = File(vaultDir, fileName)
                    if (!target.exists()) continue
                    val origName = obj.optString("origName", fileName)
                    add(
                        VideoItem(
                            id = Uri.fromFile(target).toString(),
                            contentUri = Uri.fromFile(target).toString(),
                            title = origName.substringBeforeLast('.'),
                            fileName = origName,
                            folderName = "Private Vault",
                            bucketId = "private_vault",
                            folderPath = "Private Vault",
                            durationMs = obj.optLong("durationMs", 0L),
                            sizeBytes = target.length(),
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0),
                            mimeType = obj.optString("mime", "video/mp4"),
                            dateAddedSec = obj.optLong("addedSec", target.lastModified() / 1000L),
                            dateModifiedSec = target.lastModified() / 1000L,
                            isVaulted = true,
                        ),
                    )
                }
            }.sortedByDescending { it.dateAddedSec }
        }.getOrDefault(emptyList())
    }

    data class ImportResult(
        val vaultedItem: VideoItem,
        val originalSourceUri: Uri,
        val originalDeleted: Boolean,
    )

    /**
     * Copies a MediaStore video into private internal storage (`filesDir/private_vault/` with `.nomedia`),
     * records its `sourceUri` so it stays excluded from public Folders/Recents/Search immediately,
     * and reports whether the public MediaStore copy still needs `createDeleteRequest`.
     */
    suspend fun importVideo(item: VideoItem): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureNoMedia()
            val sourceUri = Uri.parse(item.contentUri)
            val ext = item.fileName.substringAfterLast('.', "mp4")
            val storedName = "v_${System.currentTimeMillis()}_${item.fileName.hashCode().toUInt()}.$ext"
            val dest = File(vaultDir, storedName)

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
            } ?: error("Could not read source video")

            if (dest.length() == 0L) {
                dest.delete()
                error("Copied video is empty")
            }

            // Try extracting metadata if missing
            var duration = item.durationMs
            var width = item.width
            var height = item.height
            if (duration <= 0L || width <= 0) {
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(dest.absolutePath)
                    duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: duration
                    width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: width
                    height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: height
                    mmr.release()
                }
            }

            // Record index entry including original sourceUri for immediate hiding
            val entries = readIndexArray()
            entries.put(
                JSONObject().apply {
                    put("vaultFile", storedName)
                    put("origName", item.fileName)
                    put("sourceUri", item.contentUri)
                    put("mime", item.mimeType)
                    put("durationMs", duration)
                    put("width", width)
                    put("height", height)
                    put("addedSec", System.currentTimeMillis() / 1000L)
                },
            )
            indexFile.writeText(entries.toString(), Charsets.UTF_8)

            // Best-effort direct delete for app-owned files; Android 11+ may require MediaStore.createDeleteRequest
            val deleted = runCatching {
                context.contentResolver.delete(sourceUri, null, null) > 0
            }.getOrDefault(false)

            val vaulted = item.copy(
                id = Uri.fromFile(dest).toString(),
                contentUri = Uri.fromFile(dest).toString(),
                folderName = "Private Vault",
                bucketId = "private_vault",
                folderPath = "Private Vault",
                durationMs = duration,
                sizeBytes = dest.length(),
                width = width,
                height = height,
                isVaulted = true,
            )
            ImportResult(
                vaultedItem = vaulted,
                originalSourceUri = sourceUri,
                originalDeleted = deleted,
            )
        }
    }

    /** Restores a vaulted video back into public `Movies/RedPlay` storage and removes the internal copy. */
    suspend fun restoreVideo(item: VideoItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(Uri.parse(item.contentUri).path ?: error("Invalid vault path"))
            require(file.exists()) { "Vault file missing" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, item.fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, item.mimeType)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RedPlay")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create MediaStore destination")
                FileInputStream(file).use { input ->
                    resolver.openOutputStream(destUri)?.use { output -> input.copyTo(output, 64 * 1024) }
                        ?: error("Could not write restored video")
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "RedPlay",
                ).apply { mkdirs() }
                file.copyTo(File(dir, item.fileName), overwrite = true)
            }

            removeFromIndex(file.name)
            file.delete()
            Unit
        }
    }

    suspend fun deleteVaultVideo(item: VideoItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(Uri.parse(item.contentUri).path ?: error("Invalid vault path"))
            removeFromIndex(file.name)
            if (file.exists()) file.delete()
            Unit
        }
    }

    private fun readIndexArray(): JSONArray {
        if (!indexFile.exists()) return JSONArray()
        return runCatching { JSONArray(indexFile.readText(Charsets.UTF_8)) }.getOrDefault(JSONArray())
    }

    private fun removeFromIndex(vaultFileName: String) {
        val current = readIndexArray()
        val updated = JSONArray()
        for (i in 0 until current.length()) {
            val obj = current.getJSONObject(i)
            if (obj.optString("vaultFile") != vaultFileName) updated.put(obj)
        }
        indexFile.writeText(updated.toString(), Charsets.UTF_8)
    }

    companion object {
        private const val KEY_PIN_HASH = "pin_hash"
    }
}
