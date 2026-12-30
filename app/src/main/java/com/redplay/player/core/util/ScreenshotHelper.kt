package com.redplay.player.core.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/** Captures the active video frame from SurfaceView (PixelCopy) or TextureView and saves to Pictures/RedPlay. */
object ScreenshotHelper {

    suspend fun captureAndSave(
        context: Context,
        surfaceView: SurfaceView,
        title: String,
    ): Result<String> = runCatching {
        val width = surfaceView.width
        val height = surfaceView.height
        require(width > 0 && height > 0) { "Video surface is not ready" }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val copyResult = suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            PixelCopy.request(
                surfaceView,
                bitmap,
                { result -> cont.resume(result) },
                handler,
            )
        }
        if (copyResult != PixelCopy.SUCCESS) {
            bitmap.recycle()
            error("Unable to capture frame (code $copyResult)")
        }
        saveBitmap(context, bitmap, title)
    }

    suspend fun captureAndSaveTexture(
        context: Context,
        textureView: TextureView,
        title: String,
    ): Result<String> = runCatching {
        val bitmap = textureView.bitmap ?: error("Video frame is not ready")
        saveBitmap(context, bitmap, title)
    }

    private suspend fun saveBitmap(
        context: Context,
        bitmap: Bitmap,
        title: String,
    ): String {
        val safeTitle = title
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_')
            .take(40)
            .ifEmpty { "video" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "RedPlay_${safeTitle}_$stamp.png"

        return withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RedPlay")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create MediaStore entry")
                    resolver.openOutputStream(uri)?.use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    } ?: error("Could not open screenshot output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "RedPlay",
                    ).apply { mkdirs() }
                    val target = File(dir, fileName)
                    FileOutputStream(target).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                "Pictures/RedPlay/$fileName"
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }
}
