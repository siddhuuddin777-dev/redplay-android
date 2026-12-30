package com.redplay.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.redplay.player.core.model.DecoderChoice
import com.redplay.player.core.model.EqPreset
import com.redplay.player.core.model.SelectableTrack
import com.redplay.player.core.model.SpeedSteps
import com.redplay.player.core.model.StreamInfo
import com.redplay.player.core.model.SubtitleAppearance
import com.redplay.player.core.util.Formatters
import com.redplay.player.ui.theme.RedPlayColors
import com.redplay.player.ui.theme.applyFrostedBlurIfSupported

enum class ActivePlayerSheet {
    NONE,
    AUDIO,
    SUBTITLES,
    EQUALIZER,
    SPEED,
    DECODER,
    SLEEP_TIMER,
    INFO,
    OVERFLOW,
}

/** Matte dark frosted dialog panel with Android 12+ 24dp cross-window blur and zero shiny borders. */
@Composable
fun FrostedSheetDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        dialogWindow?.applyFrostedBlurIfSupported(24f)
        dialogWindow?.let { win ->
            val ctrl = androidx.core.view.WindowCompat.getInsetsController(win, win.decorView)
            ctrl.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clickable(enabled = false) {}
                .clip(RoundedCornerShape(18.dp))
                .background(RedPlayColors.FrostedSheetTint)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .heightIn(max = 360.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        color = RedPlayColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = RedPlayColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = RedPlayColors.MatteDivider, thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SelectableRow(
    label: String,
    sublabel: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) RedPlayColors.AccentRedDim else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (selected) RedPlayColors.AccentRed else RedPlayColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (!sublabel.isNullOrBlank()) {
                Text(
                    text = sublabel,
                    color = RedPlayColors.TextSecondary,
                    fontSize = 11.sp,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = RedPlayColors.AccentRed,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun AudioTracksSheet(
    tracks: List<SelectableTrack>,
    onSelect: (SelectableTrack) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Audio Track", onDismiss = onDismiss) {
        if (tracks.isEmpty()) {
            Text(
                text = "No selectable audio tracks found.",
                color = RedPlayColors.TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            tracks.forEach { track ->
                SelectableRow(
                    label = track.label,
                    sublabel = if (!track.isSupported) "FFmpeg fallback available via SW" else null,
                    selected = track.isSelected,
                    onClick = {
                        onSelect(track)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
fun SubtitlesSheet(
    tracks: List<SelectableTrack>,
    subtitlesDisabled: Boolean,
    delayMs: Long,
    appearance: SubtitleAppearance,
    onSelectTrack: (SelectableTrack?) -> Unit,
    onLoadExternal: () -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onResetDelay: () -> Unit,
    onAppearanceChange: (SubtitleAppearance) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Subtitles", onDismiss = onDismiss) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(RedPlayColors.SurfaceElevated)
                .clickable(onClick = onLoadExternal)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FileOpen,
                contentDescription = null,
                tint = RedPlayColors.AccentRed,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Load external subtitle (.srt, .ass, .ssa, .vtt, .sub)",
                color = RedPlayColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SelectableRow(
            label = "Off",
            selected = subtitlesDisabled || tracks.none { it.isSelected },
            onClick = { onSelectTrack(null) },
        )
        tracks.forEach { track ->
            SelectableRow(
                label = track.label,
                selected = !subtitlesDisabled && track.isSelected,
                onClick = { onSelectTrack(track) },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = RedPlayColors.MatteDivider, thickness = 0.5.dp)
        Spacer(modifier = Modifier.height(10.dp))

        // Timing offset
        Text(
            text = "Sync Offset",
            color = RedPlayColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallStepChip("-0.5s") { onAdjustDelay(-500L) }
                SmallStepChip("-0.1s") { onAdjustDelay(-100L) }
            }
            Text(
                text = Formatters.formatDelayMs(delayMs),
                style = TextStyle(
                    color = RedPlayColors.AccentRed,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.clickable(onClick = onResetDelay),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallStepChip("+0.1s") { onAdjustDelay(100L) }
                SmallStepChip("+0.5s") { onAdjustDelay(500L) }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Size slider
        Text(
            text = "Text Size (${(appearance.textScale * 100).toInt()}%)",
            color = RedPlayColors.TextSecondary,
            fontSize = 12.sp,
        )
        Slider(
            value = appearance.textScale,
            onValueChange = { onAppearanceChange(appearance.copy(textScale = it)) },
            valueRange = 0.6f..2.0f,
            colors = redSliderColors(),
        )

        // Color swatches
        Text(
            text = "Color",
            color = RedPlayColors.TextSecondary,
            fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.height(6.dp))
        val colors = listOf(0xFFFFFFFFL, 0xFFFFE66DL, 0xFFFF2A3CL, 0xFF7BED9FL, 0xFF70A1FFL)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            colors.forEach { argb ->
                val isSelected = appearance.colorArgb == argb
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (isSelected) 2.dp else 0.dp,
                            color = if (isSelected) RedPlayColors.AccentRed else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable { onAppearanceChange(appearance.copy(colorArgb = argb)) },
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Outline & Bold switches
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Text outline", color = RedPlayColors.TextPrimary, fontSize = 13.sp)
            Switch(
                checked = appearance.edgeOutline,
                onCheckedChange = { onAppearanceChange(appearance.copy(edgeOutline = it)) },
                colors = redSwitchColors(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Bold text", color = RedPlayColors.TextPrimary, fontSize = 13.sp)
            Switch(
                checked = appearance.bold,
                onCheckedChange = { onAppearanceChange(appearance.copy(bold = it)) },
                colors = redSwitchColors(),
            )
        }

        Text(
            text = "Background opacity (${(appearance.backgroundAlpha * 100).toInt()}%)",
            color = RedPlayColors.TextSecondary,
            fontSize = 12.sp,
        )
        Slider(
            value = appearance.backgroundAlpha,
            onValueChange = { onAppearanceChange(appearance.copy(backgroundAlpha = it)) },
            valueRange = 0f..0.85f,
            colors = redSliderColors(),
        )
    }
}

@Composable
fun EqualizerSheet(
    eqEnabled: Boolean,
    selectedPreset: EqPreset,
    bandLabels: List<String>,
    bandLevelsMb: List<Int>,
    minBandMb: Int,
    maxBandMb: Int,
    bassStrength: Int,
    boostAbove100: Int,
    maxBoostExtraPercent: Int,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassChange: (Int) -> Unit,
    onBoostChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Audio Boost & Equalizer", onDismiss = onDismiss) {
        // Software Loudness Boost (100%..200%)
        val totalPercent = 100 + boostAbove100
        Text(
            text = "Volume Boost ($totalPercent%)",
            color = RedPlayColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Slider(
            value = boostAbove100.toFloat(),
            onValueChange = { onBoostChange(it.toInt()) },
            valueRange = 0f..maxBoostExtraPercent.toFloat().coerceAtLeast(1f),
            colors = redSliderColors(),
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("5-Band Equalizer", color = RedPlayColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Switch(
                checked = eqEnabled,
                onCheckedChange = onToggleEq,
                colors = redSwitchColors(),
            )
        }

        // Preset pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EqPreset.entries.forEach { preset ->
                val isSelected = selectedPreset == preset && eqEnabled
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) RedPlayColors.AccentRed else RedPlayColors.SurfaceElevated)
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = preset.label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        bandLabels.forEachIndexed { idx, label ->
            val level = bandLevelsMb.getOrElse(idx) { 0 }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = RedPlayColors.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.width(42.dp),
                )
                Slider(
                    value = level.toFloat(),
                    onValueChange = { onBandChange(idx, it.toInt()) },
                    valueRange = minBandMb.toFloat()..maxBandMb.toFloat(),
                    colors = redSliderColors(),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${if (level >= 0) "+" else ""}${level / 100}dB",
                    style = TextStyle(
                        color = RedPlayColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    modifier = Modifier.width(42.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Bass Boost (${bassStrength / 10}%)",
            color = RedPlayColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Slider(
            value = bassStrength.toFloat(),
            onValueChange = { onBassChange(it.toInt()) },
            valueRange = 0f..1000f,
            colors = redSliderColors(),
        )
    }
}

@Composable
fun SpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Playback Speed", onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpeedSteps.ALL.forEach { step ->
                val isSelected = kotlin.math.abs(step - currentSpeed) < 0.02f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) RedPlayColors.AccentRed else RedPlayColors.SurfaceElevated)
                        .clickable {
                            onSelectSpeed(step)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = SpeedSteps.formatLower(step),
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = { onSelectSpeed((currentSpeed - 0.1f).coerceAtLeast(0.25f)) }) {
                Icon(Icons.Rounded.Remove, contentDescription = "Slower", tint = Color.White)
            }
            Text(
                text = String.format("%.2fx", currentSpeed),
                style = TextStyle(
                    color = RedPlayColors.AccentRed,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            IconButton(onClick = { onSelectSpeed((currentSpeed + 0.1f).coerceAtMost(3.0f)) }) {
                Icon(Icons.Rounded.Add, contentDescription = "Faster", tint = Color.White)
            }
        }

        Slider(
            value = currentSpeed.coerceIn(0.25f, 3.0f),
            onValueChange = onSelectSpeed,
            valueRange = 0.25f..3.0f,
            colors = redSliderColors(),
        )
    }
}

@Composable
fun DecoderSheet(
    currentChoice: DecoderChoice,
    onSelect: (DecoderChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Decoder", onDismiss = onDismiss) {
        DecoderChoice.entries.forEach { choice ->
            SelectableRow(
                label = choice.label,
                sublabel = choice.description,
                selected = choice == currentChoice,
                onClick = {
                    onSelect(choice)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
fun SleepTimerSheet(
    remainingMinutes: Int?,
    endOfVideo: Boolean,
    onSetMinutes: (Int?) -> Unit,
    onSetEndOfVideo: () -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Sleep Timer", onDismiss = onDismiss) {
        SelectableRow("Off", selected = remainingMinutes == null && !endOfVideo) {
            onSetMinutes(null)
            onDismiss()
        }
        listOf(15, 30, 45, 60, 90).forEach { mins ->
            SelectableRow(
                label = "$mins minutes",
                selected = remainingMinutes == mins,
                onClick = {
                    onSetMinutes(mins)
                    onDismiss()
                },
            )
        }
        SelectableRow("End of current video", selected = endOfVideo) {
            onSetEndOfVideo()
            onDismiss()
        }
    }
}

@Composable
fun StreamInfoSheet(
    info: StreamInfo?,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Media Info", onDismiss = onDismiss) {
        if (info == null) {
            Text("No active media.", color = RedPlayColors.TextSecondary, fontSize = 13.sp)
        } else {
            InfoRow("File", info.title)
            InfoRow("Container", info.container)
            InfoRow("Resolution", info.resolution)
            InfoRow("Video Codec", info.videoCodec)
            InfoRow("Frame Rate", info.frameRate)
            InfoRow("Audio Codec", info.audioCodec)
            InfoRow("Channels", info.audioChannels)
            InfoRow("Active Decoder", info.activeDecoderLabel)
            if (info.bitrateKbps > 0) InfoRow("Bitrate", "${info.bitrateKbps} kbps")
            InfoRow("Duration", Formatters.formatDurationFull(info.durationMs))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = RedPlayColors.TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = RedPlayColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun OverflowMenuSheet(
    onOpenSubtitles: () -> Unit,
    onOpenDecoder: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenNetworkStream: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedSheetDialog(title = "Player Options", onDismiss = onDismiss) {
        MenuActionRow(Icons.Rounded.Subtitles, "Subtitle style & sync") {
            onDismiss()
            onOpenSubtitles()
        }
        MenuActionRow(Icons.Rounded.Memory, "Decoder (HW+ / HW / SW)") {
            onDismiss()
            onOpenDecoder()
        }
        MenuActionRow(Icons.Rounded.Info, "Media Info") {
            onDismiss()
            onOpenInfo()
        }
        MenuActionRow(Icons.Rounded.Timer, "Sleep timer") {
            onDismiss()
            onOpenSleepTimer()
        }
        MenuActionRow(Icons.Rounded.Wifi, "Open network stream URL") {
            onDismiss()
            onOpenNetworkStream()
        }
        MenuActionRow(Icons.Rounded.Settings, "App Settings") {
            onDismiss()
            onOpenSettings()
        }
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = RedPlayColors.TextPrimary, modifier = Modifier.size(20.dp))
        Text(label, color = RedPlayColors.TextPrimary, fontSize = 14.sp)
    }
}

@Composable
private fun SmallStepChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RedPlayColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun redSliderColors() = SliderDefaults.colors(
    thumbColor = RedPlayColors.AccentRed,
    activeTrackColor = RedPlayColors.AccentRed,
    inactiveTrackColor = Color(0x40FFFFFF),
)

@Composable
private fun redSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = RedPlayColors.AccentRed,
    uncheckedThumbColor = RedPlayColors.TextSecondary,
    uncheckedTrackColor = RedPlayColors.SurfaceElevated,
)
