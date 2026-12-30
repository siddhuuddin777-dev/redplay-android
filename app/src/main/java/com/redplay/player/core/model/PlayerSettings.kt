package com.redplay.player.core.model

/** Global user settings stored via Jetpack DataStore (zero bloat). */
data class PlayerSettings(
    val defaultDecoder: DecoderChoice = DecoderChoice.HW_PLUS,
    val longPressBehavior: LongPressSpeedBehavior = LongPressSpeedBehavior.HOLD_RELEASE,
    val longPressDefaultSpeed: Float = 2.0f,
    val doubleTapSeekSeconds: Int = 10,
    val maxVolumeBoostPercent: Int = 200,
    val autoPlayNext: Boolean = true,
    val rememberPosition: Boolean = true,
    val rememberAudioTrack: Boolean = true,
    val showEnhanceButton: Boolean = true,
    val defaultOrientation: OrientationMode = OrientationMode.SENSOR_LANDSCAPE,
    val useGridForFolders: Boolean = false,
    val vaultEnabled: Boolean = true,
    val biometricEnabled: Boolean = true,
    val hideVaultFromRecents: Boolean = true,
    val subtitleAppearance: SubtitleAppearance = SubtitleAppearance(),
)
