package com.redplay.player.ui.theme

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted matte circular quick-action button matching MX Player floating buttons.
 * Uses #B80E0E0E dark frosted tint with zero shiny specular borders or bouncy physics.
 */
@Composable
fun FrostedCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    active: Boolean = false,
    contentDescription: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val bg = if (active) RedPlayColors.AccentRed else RedPlayColors.FrostedTint
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.25f)),
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Frosted matte pill container (`HW+`, `1X`, HUD pills, bottom bars) with zero shiny borders.
 */
@Composable
fun FrostedPill(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    containerColor: Color = if (active) RedPlayColors.AccentRed else RedPlayColors.FrostedTint,
    onClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val base = modifier
        .defaultMinSize(minHeight = 32.dp)
        .clip(shape)
        .background(containerColor)
    val interactive = if (onClick != null) {
        base.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.22f)),
            onClick = onClick,
        )
    } else {
        base
    }
    Box(
        modifier = interactive.padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Enables native 24dp cross-window backdrop blur on Android 12+ (API 31+) dialog/sheet windows
 * without any liquid glass distortions or shiny borders.
 */
fun Window.applyFrostedBlurIfSupported(radiusDp: Float = 24f) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            val density = context.resources.displayMetrics.density
            val px = (radiusDp * density).toInt().coerceIn(8, 120)
            addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val attrs = attributes
            attrs.blurBehindRadius = px
            attributes = attrs
        }
    }
}
