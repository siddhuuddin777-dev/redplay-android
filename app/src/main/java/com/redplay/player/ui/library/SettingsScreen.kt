package com.redplay.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.BuildConfig
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.LongPressSpeedBehavior
import com.redplay.player.core.model.OrientationMode
import com.redplay.player.core.model.PlayerSettings
import com.redplay.player.core.model.SpeedSteps
import com.redplay.player.ui.theme.RedPlayColors

/** Clean, zero-bloat AMOLED Settings screen. */
@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    hasVaultPin: Boolean,
    ytDlpVersion: String,
    isUpdatingYtDlp: Boolean,
    ytDlpStatus: String?,
    onUpdateYtDlp: () -> Unit,
    onUpdateSettings: ((PlayerSettings) -> PlayerSettings) -> Unit,
    onToggleVaultEnabled: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleHideFromRecents: (Boolean) -> Unit,
    onChangeVaultPin: () -> Unit,
    onResetVaultPin: () -> Unit,
    onBack: () -> Unit,
) {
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
            Text("Settings", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            SettingsCategory("Playback & Decoder")

            SettingChipSelector(
                title = "Default Decoder",
                subtitle = settings.defaultDecoder.description,
                options = DecoderChoice.entries.map { it.label },
                selectedIndex = DecoderChoice.entries.indexOf(settings.defaultDecoder),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(defaultDecoder = DecoderChoice.entries[idx]) }
                },
            )

            SettingChipSelector(
                title = "Default Orientation",
                subtitle = settings.defaultOrientation.label,
                options = OrientationMode.entries.map { it.label },
                selectedIndex = OrientationMode.entries.indexOf(settings.defaultOrientation),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(defaultOrientation = OrientationMode.entries[idx]) }
                },
            )

            SettingToggle(
                title = "Auto-play next video",
                subtitle = "Gapless playback through the current folder",
                checked = settings.autoPlayNext,
                onChange = { v -> onUpdateSettings { it.copy(autoPlayNext = v) } },
            )
            SettingToggle(
                title = "Remember playback position",
                subtitle = "Auto-resume videos where you left off",
                checked = settings.rememberPosition,
                onChange = { v -> onUpdateSettings { it.copy(rememberPosition = v) } },
            )
            SettingToggle(
                title = "Remember audio track per video",
                subtitle = "Keep Hindi / Korean / English track memory",
                checked = settings.rememberAudioTrack,
                onChange = { v -> onUpdateSettings { it.copy(rememberAudioTrack = v) } },
            )
            SettingToggle(
                title = "Show AI/Enhance icon in top bar",
                subtitle = "Quick clarity & saturation boost toggle",
                checked = settings.showEnhanceButton,
                onChange = { v -> onUpdateSettings { it.copy(showEnhanceButton = v) } },
            )

            SectionDivider()
            SettingsCategory("Gestures & Long-Press Speed")

            SettingChipSelector(
                title = "Long-press speed behavior",
                subtitle = settings.longPressBehavior.subtitle,
                options = LongPressSpeedBehavior.entries.map { it.label },
                selectedIndex = LongPressSpeedBehavior.entries.indexOf(settings.longPressBehavior),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(longPressBehavior = LongPressSpeedBehavior.entries[idx]) }
                },
            )

            val holdSpeedOptions = listOf(1.5f, 2.0f, 2.5f, 3.0f)
            SettingChipSelector(
                title = "Default long-press speed",
                subtitle = "Starting speed when holding anywhere on the video",
                options = holdSpeedOptions.map { SpeedSteps.formatLower(it) },
                selectedIndex = holdSpeedOptions.indexOf(settings.longPressDefaultSpeed).coerceAtLeast(1),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(longPressDefaultSpeed = holdSpeedOptions[idx]) }
                },
            )

            val seekOptions = listOf(5, 10, 15, 30)
            SettingChipSelector(
                title = "Double-tap seek step",
                subtitle = "Skip backwards/forwards on left/right double-tap",
                options = seekOptions.map { "${it}s" },
                selectedIndex = seekOptions.indexOf(settings.doubleTapSeekSeconds).coerceAtLeast(1),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(doubleTapSeekSeconds = seekOptions[idx]) }
                },
            )

            SectionDivider()
            SettingsCategory("Audio & Volume Boost")

            val boostOptions = listOf(100, 150, 200)
            SettingChipSelector(
                title = "Maximum volume boost",
                subtitle = "Uses LoudnessEnhancer above 100% safely",
                options = boostOptions.map { "$it%" },
                selectedIndex = boostOptions.indexOf(settings.maxVolumeBoostPercent).coerceAtLeast(2),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(maxVolumeBoostPercent = boostOptions[idx]) }
                },
            )

            SectionDivider()
            SettingsCategory("Privacy Folder")
            Text(
                text = "Biometric-first lock (BIOMETRIC_STRONG). Any change below requires fingerprint verification first.",
                color = RedPlayColors.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )

            SettingToggle(
                title = "Enable Private Folder",
                subtitle = "Disabling or hiding Private Folder requires fingerprint verification",
                checked = settings.vaultEnabled,
                onChange = onToggleVaultEnabled,
            )
            SettingToggle(
                title = "Fingerprint lock (BIOMETRIC_STRONG)",
                subtitle = "Strict Class 3 fingerprint required to open or manage private videos",
                checked = settings.biometricEnabled,
                onChange = onToggleBiometric,
            )
            SettingToggle(
                title = "Block Recents preview across app",
                subtitle = "FLAG_SECURE is always on inside Private Folder & private playback; enable to protect Library too",
                checked = settings.hideVaultFromRecents,
                onChange = onToggleHideFromRecents,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onChangeVaultPin)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = if (hasVaultPin) "Change Privacy PIN" else "Set Backup PIN",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Requires fingerprint verification before opening PIN setup",
                        color = RedPlayColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            if (hasVaultPin) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onResetVaultPin)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Reset Privacy PIN",
                            color = RedPlayColors.AccentRed,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Verified via fingerprint before clearing the saved PIN",
                            color = RedPlayColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            SectionDivider()
            SettingsCategory("Downloader Engine (yt-dlp)")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isUpdatingYtDlp, onClick = onUpdateYtDlp)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update yt-dlp extractors",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = ytDlpStatus ?: "Current version: $ytDlpVersion • Keeps 1000+ site extractors up to date",
                        color = RedPlayColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isUpdatingYtDlp) RedPlayColors.SurfaceElevated else RedPlayColors.AccentRed)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = if (isUpdatingYtDlp) "Updating…" else "Update",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            SectionDivider()
            SettingsCategory("About")

            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text("RedPlay v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Engine: Media3 ExoPlayer 1.11.1 + NextLib FFmpeg + youtubedl-android 0.18.1 (yt-dlp + FFmpeg).\nPure AMOLED • Zero ads • Zero tracking.",
                    color = RedPlayColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingsCategory(title: String) {
    Text(
        text = title.uppercase(),
        color = RedPlayColors.AccentRed,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = RedPlayColors.MatteDivider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = RedPlayColors.TextSecondary, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = RedPlayColors.AccentRed,
                uncheckedThumbColor = RedPlayColors.TextSecondary,
                uncheckedTrackColor = RedPlayColors.SurfaceElevated,
            ),
        )
    }
}

@Composable
private fun SettingChipSelector(
    title: String,
    subtitle: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = RedPlayColors.TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) RedPlayColors.AccentRed else RedPlayColors.SurfaceCard)
                        .clickable { onSelect(idx) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
