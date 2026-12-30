package com.redplay.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object RedPlayColors {
    val PureBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF0A0A0A)
    val SurfaceCard = Color(0xFF111111)
    val SurfaceElevated = Color(0xFF181818)
    val FrostedTint = Color(0xB80E0E0E)       // Subtle matte dark frosted tint
    val FrostedSheetTint = Color(0xE00C0C0C)  // Slightly denser tint for readable sheets
    val FrostedPillHover = Color(0xCC1B1B1B)
    val MatteDivider = Color(0x1FFFFFFF)      // Neutral hairline, zero shiny specular glow
    val SubtleOutline = Color(0x18FFFFFF)
    val AccentRed = Color(0xFFFF2A3C)         // Crisp Red accent replacing MX blue
    val AccentRedDim = Color(0x38FF2A3C)
    val AccentRedTrack = Color(0x55FFFFFF)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFFA0A0A0)
    val TextMuted = Color(0xFF6B6B6B)
    val BadgeBg = Color(0xCC000000)
    val SuccessGreen = Color(0xFF2ED573)
}

private val RedPlayDarkScheme = darkColorScheme(
    primary = RedPlayColors.AccentRed,
    onPrimary = Color.White,
    primaryContainer = RedPlayColors.AccentRedDim,
    onPrimaryContainer = RedPlayColors.AccentRed,
    secondary = RedPlayColors.AccentRed,
    onSecondary = Color.White,
    background = RedPlayColors.PureBlack,
    onBackground = RedPlayColors.TextPrimary,
    surface = RedPlayColors.PureBlack,
    onSurface = RedPlayColors.TextPrimary,
    surfaceVariant = RedPlayColors.SurfaceCard,
    onSurfaceVariant = RedPlayColors.TextSecondary,
    outline = RedPlayColors.MatteDivider,
    outlineVariant = RedPlayColors.SubtleOutline,
    error = Color(0xFFFF4757),
    onError = Color.White,
)

private val RedPlayTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = RedPlayColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        color = RedPlayColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        color = RedPlayColors.TextPrimary,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        color = RedPlayColors.TextSecondary,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = RedPlayColors.TextPrimary,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        color = RedPlayColors.TextSecondary,
    ),
)

@Composable
fun RedPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RedPlayDarkScheme,
        typography = RedPlayTypography,
        content = content,
    )
}
