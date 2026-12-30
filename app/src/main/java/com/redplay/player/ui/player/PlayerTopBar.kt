package com.redplay.player.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redplay.player.ui.theme.RedPlayColors

/**
 * Classic MX Player landscape top overlay bar:
 * Left: Back arrow + single-line scrolling video filename.
 * Right: AI/Enhance (optional), Audio track (♪), Subtitles (CC), Decoder pill (HW+/HW/SW), 3-dot overflow.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerTopBar(
    title: String,
    showEnhanceButton: Boolean,
    enhanceEnabled: Boolean,
    hasActiveSubtitles: Boolean,
    decoderBadge: String,
    onBack: () -> Unit,
    onToggleEnhance: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onCycleDecoder: () -> Unit,
    onOpenOverflow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xD9000000), Color(0x66000000), Color.Transparent),
                ),
            )
            .padding(start = 8.dp, end = 12.dp, top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Text(
            text = title.ifBlank { "Video" },
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .basicMarquee(iterations = Int.MAX_VALUE),
        )

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showEnhanceButton) {
                IconButton(onClick = onToggleEnhance, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Enhance clarity",
                        tint = if (enhanceEnabled) RedPlayColors.AccentRed else Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            IconButton(onClick = onOpenAudio, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = "Audio tracks",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }

            IconButton(onClick = onOpenSubtitles, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.ClosedCaption,
                    contentDescription = "Subtitles",
                    tint = if (hasActiveSubtitles) RedPlayColors.AccentRed else Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Decoder pill: HW+ / HW / SW
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (decoderBadge == "SW") RedPlayColors.AccentRed
                        else RedPlayColors.FrostedTint,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.25f)),
                        onClick = onCycleDecoder,
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = decoderBadge,
                    color = if (decoderBadge == "SW") Color.White else RedPlayColors.AccentRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            IconButton(onClick = onOpenOverflow, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
