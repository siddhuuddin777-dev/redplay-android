package com.redplay.player.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.LongPressSpeedBehavior
import com.redplay.player.core.model.OrientationMode
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.SubtitleAppearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "redplay_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_DECODER = stringPreferencesKey("default_decoder")
        val LONG_PRESS_BEHAVIOR = stringPreferencesKey("long_press_behavior")
        val LONG_PRESS_DEFAULT_SPEED = floatPreferencesKey("long_press_default_speed")
        val DOUBLE_TAP_SEEK_SEC = intPreferencesKey("double_tap_seek_sec")
        val MAX_VOLUME_BOOST = intPreferencesKey("max_volume_boost")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val REMEMBER_POSITION = booleanPreferencesKey("remember_position")
        val REMEMBER_AUDIO_TRACK = booleanPreferencesKey("remember_audio_track")
        val SHOW_ENHANCE_BUTTON = booleanPreferencesKey("show_enhance_button")
        val DEFAULT_ORIENTATION = stringPreferencesKey("default_orientation")
        val USE_GRID_FOLDERS = booleanPreferencesKey("use_grid_folders")
        val VAULT_ENABLED = booleanPreferencesKey("vault_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val HIDE_VAULT_RECENTS = booleanPreferencesKey("hide_vault_recents")
        val SUB_SCALE = floatPreferencesKey("sub_scale")
        val SUB_COLOR = longPreferencesKey("sub_color")
        val SUB_BG_ALPHA = floatPreferencesKey("sub_bg_alpha")
        val SUB_OUTLINE = booleanPreferencesKey("sub_outline")
        val SUB_BOLD = booleanPreferencesKey("sub_bold")
        val SUB_BOTTOM_FRACTION = floatPreferencesKey("sub_bottom_fraction")
    }

    val settingsFlow: Flow<PlayerSettings> = context.settingsDataStore.data.map { prefs ->
        PlayerSettings(
            defaultDecoder = prefs[Keys.DEFAULT_DECODER]
                ?.let { runCatching { DecoderChoice.valueOf(it) }.getOrNull() }
                ?: DecoderChoice.HW_PLUS,
            longPressBehavior = prefs[Keys.LONG_PRESS_BEHAVIOR]
                ?.let { runCatching { LongPressSpeedBehavior.valueOf(it) }.getOrNull() }
                ?: LongPressSpeedBehavior.HOLD_RELEASE,
            longPressDefaultSpeed = prefs[Keys.LONG_PRESS_DEFAULT_SPEED] ?: 2.0f,
            doubleTapSeekSeconds = prefs[Keys.DOUBLE_TAP_SEEK_SEC] ?: 10,
            maxVolumeBoostPercent = prefs[Keys.MAX_VOLUME_BOOST] ?: 200,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            rememberPosition = prefs[Keys.REMEMBER_POSITION] ?: true,
            rememberAudioTrack = prefs[Keys.REMEMBER_AUDIO_TRACK] ?: true,
            showEnhanceButton = prefs[Keys.SHOW_ENHANCE_BUTTON] ?: true,
            defaultOrientation = prefs[Keys.DEFAULT_ORIENTATION]
                ?.let { runCatching { OrientationMode.valueOf(it) }.getOrNull() }
                ?: OrientationMode.SENSOR_LANDSCAPE,
            useGridForFolders = prefs[Keys.USE_GRID_FOLDERS] ?: false,
            vaultEnabled = prefs[Keys.VAULT_ENABLED] ?: true,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
            hideVaultFromRecents = prefs[Keys.HIDE_VAULT_RECENTS] ?: true,
            subtitleAppearance = SubtitleAppearance(
                textScale = prefs[Keys.SUB_SCALE] ?: 1.0f,
                colorArgb = prefs[Keys.SUB_COLOR] ?: 0xFFFFFFFFL,
                backgroundAlpha = prefs[Keys.SUB_BG_ALPHA] ?: 0.0f,
                edgeOutline = prefs[Keys.SUB_OUTLINE] ?: true,
                bold = prefs[Keys.SUB_BOLD] ?: false,
                bottomFraction = prefs[Keys.SUB_BOTTOM_FRACTION] ?: 0.08f,
            ),
        )
    }

    suspend fun update(transform: (PlayerSettings) -> PlayerSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = PlayerSettings(
                defaultDecoder = prefs[Keys.DEFAULT_DECODER]
                    ?.let { runCatching { DecoderChoice.valueOf(it) }.getOrNull() }
                    ?: DecoderChoice.HW_PLUS,
                longPressBehavior = prefs[Keys.LONG_PRESS_BEHAVIOR]
                    ?.let { runCatching { LongPressSpeedBehavior.valueOf(it) }.getOrNull() }
                    ?: LongPressSpeedBehavior.HOLD_RELEASE,
                longPressDefaultSpeed = prefs[Keys.LONG_PRESS_DEFAULT_SPEED] ?: 2.0f,
                doubleTapSeekSeconds = prefs[Keys.DOUBLE_TAP_SEEK_SEC] ?: 10,
                maxVolumeBoostPercent = prefs[Keys.MAX_VOLUME_BOOST] ?: 200,
                autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
                rememberPosition = prefs[Keys.REMEMBER_POSITION] ?: true,
                rememberAudioTrack = prefs[Keys.REMEMBER_AUDIO_TRACK] ?: true,
                showEnhanceButton = prefs[Keys.SHOW_ENHANCE_BUTTON] ?: true,
                defaultOrientation = prefs[Keys.DEFAULT_ORIENTATION]
                    ?.let { runCatching { OrientationMode.valueOf(it) }.getOrNull() }
                    ?: OrientationMode.SENSOR_LANDSCAPE,
                useGridForFolders = prefs[Keys.USE_GRID_FOLDERS] ?: false,
                vaultEnabled = prefs[Keys.VAULT_ENABLED] ?: true,
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
                hideVaultFromRecents = prefs[Keys.HIDE_VAULT_RECENTS] ?: true,
                subtitleAppearance = SubtitleAppearance(
                    textScale = prefs[Keys.SUB_SCALE] ?: 1.0f,
                    colorArgb = prefs[Keys.SUB_COLOR] ?: 0xFFFFFFFFL,
                    backgroundAlpha = prefs[Keys.SUB_BG_ALPHA] ?: 0.0f,
                    edgeOutline = prefs[Keys.SUB_OUTLINE] ?: true,
                    bold = prefs[Keys.SUB_BOLD] ?: false,
                    bottomFraction = prefs[Keys.SUB_BOTTOM_FRACTION] ?: 0.08f,
                ),
            )
            val next = transform(current)
            prefs[Keys.DEFAULT_DECODER] = next.defaultDecoder.name
            prefs[Keys.LONG_PRESS_BEHAVIOR] = next.longPressBehavior.name
            prefs[Keys.LONG_PRESS_DEFAULT_SPEED] = next.longPressDefaultSpeed
            prefs[Keys.DOUBLE_TAP_SEEK_SEC] = next.doubleTapSeekSeconds
            prefs[Keys.MAX_VOLUME_BOOST] = next.maxVolumeBoostPercent
            prefs[Keys.AUTO_PLAY_NEXT] = next.autoPlayNext
            prefs[Keys.REMEMBER_POSITION] = next.rememberPosition
            prefs[Keys.REMEMBER_AUDIO_TRACK] = next.rememberAudioTrack
            prefs[Keys.SHOW_ENHANCE_BUTTON] = next.showEnhanceButton
            prefs[Keys.DEFAULT_ORIENTATION] = next.defaultOrientation.name
            prefs[Keys.USE_GRID_FOLDERS] = next.useGridForFolders
            prefs[Keys.VAULT_ENABLED] = next.vaultEnabled
            prefs[Keys.BIOMETRIC_ENABLED] = next.biometricEnabled
            prefs[Keys.HIDE_VAULT_RECENTS] = next.hideVaultFromRecents
            prefs[Keys.SUB_SCALE] = next.subtitleAppearance.textScale
            prefs[Keys.SUB_COLOR] = next.subtitleAppearance.colorArgb
            prefs[Keys.SUB_BG_ALPHA] = next.subtitleAppearance.backgroundAlpha
            prefs[Keys.SUB_OUTLINE] = next.subtitleAppearance.edgeOutline
            prefs[Keys.SUB_BOLD] = next.subtitleAppearance.bold
            prefs[Keys.SUB_BOTTOM_FRACTION] = next.subtitleAppearance.bottomFraction
        }
    }
}
