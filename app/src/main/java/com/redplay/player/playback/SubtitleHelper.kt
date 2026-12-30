package com.redplay.player.playback

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.redplay.player.core.model.SubtitleAppearance

object SubtitleHelper {

    /** Resolves MIME type from filename or content URI for external `.srt`, `.ass`, `.ssa`, `.vtt`, `.sub`, `.ttml`. */
    fun resolveMimeType(context: Context, uri: Uri): String {
        val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment.orEmpty()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "vtt" -> MimeTypes.TEXT_VTT
            "ttml", "xml" -> MimeTypes.APPLICATION_TTML
            "sub", "idx" -> MimeTypes.APPLICATION_SUBRIP
            "sup" -> MimeTypes.APPLICATION_PGS
            else -> context.contentResolver.getType(uri)?.takeIf {
                it.startsWith("text/") || it.contains("sub") || it.contains("ssa")
            } ?: MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun buildExternalSubtitleConfig(context: Context, uri: Uri): MediaItem.SubtitleConfiguration {
        val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "External Subtitle"
        val mime = resolveMimeType(context, uri)
        return MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLabel(name.substringBeforeLast('.'))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) return cursor.getString(0)
                    }
            }
        }
        return uri.lastPathSegment
    }

    /** Applies user subtitle styling directly onto Media3 SubtitleView without affecting embedded ASS libass styling. */
    @OptIn(UnstableApi::class)
    fun applyAppearance(view: SubtitleView, appearance: SubtitleAppearance) {
        val bgAlpha = (appearance.backgroundAlpha.coerceIn(0f, 0.85f) * 255).toInt()
        val bgColor = Color.argb(bgAlpha, 0, 0, 0)
        val fgColor = appearance.colorArgb.toInt()
        val edgeType = if (appearance.edgeOutline) {
            CaptionStyleCompat.EDGE_TYPE_OUTLINE
        } else {
            CaptionStyleCompat.EDGE_TYPE_NONE
        }
        val typeface = if (appearance.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val style = CaptionStyleCompat(
            fgColor,
            bgColor,
            Color.TRANSPARENT,
            edgeType,
            Color.BLACK,
            typeface,
        )
        view.setStyle(style)
        view.setApplyEmbeddedStyles(true)
        view.setApplyEmbeddedFontSizes(true)
        val baseSp = 20f * appearance.textScale.coerceIn(0.6f, 2.0f)
        view.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp)
        view.setBottomPaddingFraction(appearance.bottomFraction.coerceIn(0.02f, 0.35f))
    }
}
