package com.gos.cademeucelular.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BgDeep = Color(0xFF070C17)
val BgCard = Color(0xFF101827)
val BgCardElevated = Color(0xFF182235)
val BorderSubtle = Color(0xFF243247)
val EmeraldPrimary = Color(0xFF10B981)
val CyanAccent = Color(0xFF22D3EE)
val CrimsonAlert = Color(0xFFEF4444)
val AmberWarn = Color(0xFFF59E0B)
val ProGold = Color(0xFFFBBF24)
val WhatsAppGreen = Color(0xFF25D366)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val CadeDarkScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF032620),
    secondary = CyanAccent,
    onSecondary = Color(0xFF062C3B),
    tertiary = AmberWarn,
    onTertiary = Color(0xFF2B1902),
    error = CrimsonAlert,
    onError = Color.White,
    background = BgDeep,
    onBackground = TextPrimary,
    surface = BgCard,
    onSurface = TextPrimary,
    surfaceVariant = BgCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    outlineVariant = Color(0xFF1D293B),
)

private val CadeTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    ),
    bodyLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = TextUnit.Unspecified,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = TextUnit.Unspecified,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

private val CadeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun CadeMeuCelularTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CadeDarkScheme,
        typography = CadeTypography,
        shapes = CadeShapes,
        content = content,
    )
}
