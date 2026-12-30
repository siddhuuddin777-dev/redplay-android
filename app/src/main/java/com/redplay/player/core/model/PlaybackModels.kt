package com.redplay.player.core.model

/**
 * MX-inspired decoder pill choices backed by NextLib + Media3:
 * - HW_PLUS: Hardware MediaCodec preferred, automatic SW/FFmpeg fallback on unsupported codecs.
 * - HW: Android platform MediaCodec (HW then system SW).
 * - SW: Pure bundled FFmpeg software renderer (zero fail for HEVC 10-bit, AC3, EAC3, DTS, TrueHD, AV1).
 */
enum class DecoderChoice(val label: String, val description: String) {
    HW_PLUS("HW+", "Hardware first with auto FFmpeg fallback"),
    HW("HW", "System MediaCodec decoder"),
    SW("SW", "FFmpeg software decoder");

    fun next(): DecoderChoice = when (this) {
        HW_PLUS -> HW
        HW -> SW
        SW -> HW_PLUS
    }
}

/** Video scaling modes cycled from the bottom-right Aspect Ratio button. */
enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    STRETCH("Stretch"),
    ORIGINAL("100%");

    fun next(): AspectMode = when (this) {
        FIT -> FILL
        FILL -> STRETCH
        STRETCH -> ORIGINAL
        ORIGINAL -> FIT
    }
}

/** Pure helper computing true upright display aspect ratio honoring rotation metadata. */
object VideoGeometry {
    fun normalizedRotation(unappliedRotationDegrees: Int): Int {
        val mod = ((unappliedRotationDegrees % 360) + 360) % 360
        return if (mod % 90 == 0) mod else 0
    }

    fun displayAspectRatio(
        width: Int,
        height: Int,
        pixelWidthHeightRatio: Float = 1f,
        unappliedRotationDegrees: Int = 0,
    ): Float {
        if (width <= 0 || height <= 0) return 0f
        val safePar = if (pixelWidthHeightRatio > 0f && pixelWidthHeightRatio.isFinite()) {
            pixelWidthHeightRatio
        } else {
            1f
        }
        val rawW = width.toFloat() * safePar
        val rawH = height.toFloat()
        val rot = normalizedRotation(unappliedRotationDegrees)
        return if (rot == 90 || rot == 270) rawH / rawW else rawW / rawH
    }
}

/** Repeat modes available in the expanded quick-action row. */
enum class RepeatModeChoice(val label: String) {
    OFF("Off"),
    ONE("Loop 1"),
    ALL("Loop All");

    fun next(): RepeatModeChoice = when (this) {
        OFF -> ONE
        ONE -> ALL
        ALL -> OFF
    }
}

/** Orientation lock modes cycled from the floating Rotate quick-action button. */
enum class OrientationMode(val label: String) {
    SENSOR_LANDSCAPE("Landscape"),
    PORTRAIT("Portrait"),
    AUTO("Auto");

    fun next(): OrientationMode = when (this) {
        SENSOR_LANDSCAPE -> PORTRAIT
        PORTRAIT -> AUTO
        AUTO -> SENSOR_LANDSCAPE
    }
}

/** Long-press speed switcher behavior configurable in Settings. */
enum class LongPressSpeedBehavior(val label: String, val subtitle: String) {
    HOLD_RELEASE(
        "Hold & release",
        "Starts at hold speed; drag horizontally to step 0.5x–3.0x, release returns",
    ),
    DRAG_LOCK(
        "Drag & lock",
        "Drag horizontally to pick 0.5x–3.0x; release locks the selected speed",
    ),
}

/** Available playback speeds for the long-press switcher and speed sheet. */
object SpeedSteps {
    val ALL: List<Float> = listOf(0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f)

    fun indexForHorizontalDelta(
        startIndex: Int,
        deltaPx: Float,
        stepWidthPx: Float,
    ): Int {
        if (stepWidthPx <= 0f) return startIndex.coerceIn(0, ALL.lastIndex)
        val steps = (deltaPx / stepWidthPx).toInt()
        return (startIndex + steps).coerceIn(0, ALL.lastIndex)
    }

    fun format(speed: Float): String {
        val rounded = (speed * 10f).toInt()
        return if (rounded % 10 == 0) "${rounded / 10}X" else "${rounded / 10}.${rounded % 10}X"
    }

    fun formatLower(speed: Float): String = format(speed).lowercase()
}

/** A–B repeat marker state. */
data class AbRepeatState(
    val startMs: Long? = null,
    val endMs: Long? = null,
) {
    val isActive: Boolean get() = startMs != null && endMs != null && endMs > startMs

    fun advance(currentMs: Long): AbRepeatState = when {
        startMs == null -> AbRepeatState(startMs = currentMs)
        endMs == null && currentMs > startMs + 500L -> copy(endMs = currentMs)
        endMs == null -> AbRepeatState(startMs = currentMs)
        else -> AbRepeatState()
    }

    fun label(): String = when {
        startMs == null -> "A–B"
        endMs == null -> "A Set"
        else -> "A–B On"
    }
}

/** Selectable embedded or external track exposed to the player UI sheets. */
data class SelectableTrack(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val codec: String?,
    val channels: Int? = null,
    val isSelected: Boolean = false,
    val isSupported: Boolean = true,
)

/** Subtitle appearance settings persisted globally and editable live inside player sheet. */
data class SubtitleAppearance(
    val textScale: Float = 1.0f, // 0.6f..2.0f
    val colorArgb: Long = 0xFFFFFFFFL,
    val backgroundAlpha: Float = 0.0f, // 0f..0.85f
    val edgeOutline: Boolean = true,
    val bold: Boolean = false,
    val bottomFraction: Float = 0.08f,
)

/** Equalizer preset choices. */
enum class EqPreset(val label: String, val bandOffsetsMb: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    CINEMA("Cinema", listOf(300, 150, 0, 200, 350)),
    VOICE("Dialogue", listOf(-200, 100, 450, 350, 0)),
    BASS("Bass", listOf(600, 400, 0, -100, 100)),
    NIGHT("Night", listOf(-250, 0, 250, 100, -300)),
}

/** Snapshot of current stream technical info for the overflow Info sheet. */
data class StreamInfo(
    val title: String,
    val uri: String,
    val container: String,
    val resolution: String,
    val videoCodec: String,
    val frameRate: String,
    val audioCodec: String,
    val audioChannels: String,
    val activeDecoderLabel: String,
    val durationMs: Long,
    val bitrateKbps: Int,
)
